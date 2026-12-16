package cn.damai.domain;

import static cn.damai.domain.Rules.*;

import com.fasterxml.jackson.databind.node.*;

import java.math.*;
import java.util.*;
import java.util.stream.*;

/** 纯计算，不访问数据库。每一笔费用保留来源、分摊依据和各进货行金额。 */
public final class Costing {
    private Costing() {}

    static BigDecimal amount(ObjectNode r, String k) {
        return money(number(r, k));
    }

    static BigDecimal sum(List<ObjectNode> rows, String k) {
        return rows.stream().map(r -> amount(r, k)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static List<ObjectNode> of(List<ObjectNode> rows, String type) {
        return rows.stream().filter(r -> kind(r).equals(type)).toList();
    }

    /** 调用方传入单家店铺的全部记录。排除归档与暂缓行后，按批次汇总成本和应付余额。 */
    public static List<ObjectNode> compute(Collection<ObjectNode> records) {
        var rows = records.stream().filter(Rules::active).toList();
        var groups =
                rows.stream()
                        .filter(r -> !text(r, "batch").isEmpty())
                        .collect(
                                Collectors.groupingBy(
                                        r -> text(r, "batch"),
                                        LinkedHashMap::new,
                                        Collectors.toList()));
        List<ObjectNode> result = new ArrayList<>();
        groups.forEach((name, items) -> result.add(new Batch(name, items, rows).compute()));
        return result;
    }

    /** 最大余数法。先分整数分，剩下的分按余数从大到小补，余数相同按行编号保证复算稳定。 */
    static Map<String, BigDecimal> split(BigDecimal gross, Map<String, BigDecimal> weights) {
        var answer = new LinkedHashMap<String, BigDecimal>();
        if (weights.isEmpty()) return answer;
        BigDecimal total = weights.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        require(total.signum() > 0, "分摊权重须大于零");
        var cents = money(gross).abs().movePointRight(2);
        var left = cents;
        var tails = new TreeMap<String, BigDecimal>();
        for (var e : weights.entrySet()) {
            var div = cents.multiply(e.getValue()).divideAndRemainder(total);
            answer.put(e.getKey(), div[0]);
            left = left.subtract(div[0]);
            tails.put(e.getKey(), div[1]);
        }
        tails.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .limit(left.intValueExact())
                .forEach(e -> answer.merge(e.getKey(), BigDecimal.ONE, BigDecimal::add));
        answer.replaceAll(
                (k, v) -> money(v.movePointLeft(2).multiply(BigDecimal.valueOf(gross.signum()))));
        return answer;
    }

    private static final class Batch {
        final ObjectNode result = object();
        final ArrayNode notes = result.putArray("notes"),
                assignments = result.putArray("assignments"),
                detail = result.putArray("detail");
        final List<ObjectNode> items, stock, bills, invoices, expenses;
        List<ObjectNode> routes;
        BigDecimal unmatched = BigDecimal.ZERO, freight = BigDecimal.ZERO;
        final Map<String, BigDecimal> fees = new HashMap<>(), extra = new HashMap<>();

        Batch(String name, List<ObjectNode> items, List<ObjectNode> all) {
            result.put("batch", name);
            this.items = items;
            stock = of(items, "stock").stream().filter(r -> number(r, "qty").signum() > 0).toList();
            bills = of(items, "bill");
            expenses = of(items, "expense");
            routes = of(items, "route");
            invoices =
                    of(all, "invoice").stream()
                            .filter(
                                    r ->
                                            yes(r, "applyFreight")
                                                    && text(r, "link").equals("批次 " + name))
                            .toList();
        }

        /** 优先采用明确装箱数，其次按允许的重量或数量分摊。未找到目标时单列未分摊金额。 */
        void allocate(
                ObjectNode source,
                BigDecimal cost,
                List<ObjectNode> lines,
                ObjectNode route,
                boolean useWeight,
                boolean operating) {
            var weights = new LinkedHashMap<String, BigDecimal>();
            boolean weighed =
                    useWeight && lines.stream().allMatch(r -> number(r, "weight").signum() > 0);
            boolean packed = route != null && !route.path("distribution").isEmpty();
            for (var r : lines) {
                BigDecimal w =
                        packed
                                ? route.path("distribution").path(key(r)).decimalValue()
                                : number(r, weighed ? "weight" : "qty");
                if (w.signum() > 0) weights.put(key(r), w);
            }
            var parts = split(cost, weights);
            if (parts.isEmpty()) unmatched = unmatched.add(cost);
            if (!operating) freight = freight.add(cost);
            var item =
                    assignments
                            .addObject()
                            .put("id", key(source))
                            .put("amount", cost)
                            .put(
                                    "rule",
                                    packed
                                            ? "按分仓件数"
                                            : parts.isEmpty()
                                                    ? "未分摊"
                                                    : parts.size() == 1
                                                            ? "直接归属"
                                                            : weighed ? "按重量" : "按数量");
            var out = item.putObject("parts");
            parts.forEach(
                    (id, n) -> {
                        out.put(id, n);
                        (operating ? extra : fees).merge(id, n, BigDecimal::add);
                    });
        }

        boolean same(ObjectNode a, String x, ObjectNode b, String y) {
            return !text(a, x).isEmpty() && text(a, x).equals(text(b, y));
        }

        boolean matches(ObjectNode line, ObjectNode b) {
            return !text(b, "way").isEmpty()
                    && Arrays.asList(text(line, "track").split(" / ")).contains(text(b, "way"));
        }

        ObjectNode compute() {
            // 物流结算优先，手填或发票只在无结算时整批替代报价。付款仅冲减应付，不增加成本。
            var manual =
                    stock.stream()
                            .filter(r -> r.hasNonNull("batchFreight"))
                            .findFirst()
                            .orElse(null);
            boolean override = bills.isEmpty() && (manual != null || !invoices.isEmpty()),
                    partial = false;
            result.put(
                    "freightSource",
                    !bills.isEmpty()
                            ? "结算单"
                            : manual != null
                                    ? "整批手填"
                                    : !invoices.isEmpty()
                                            ? "发票"
                                            : !routes.isEmpty() ? "分仓" : "明细预估");
            if (override) {
                routes = List.of();
                for (var r : manual == null ? invoices : List.of(manual))
                    allocate(
                            r,
                            amount(r, manual == null ? "amount" : "batchFreight"),
                            stock,
                            null,
                            false,
                            false);
            }
            var covered = new HashSet<String>();
            boolean anyFba = stock.stream().anyMatch(r -> !text(r, "fba").isBlank());
            for (var bill : bills) {
                var route =
                        routes.stream()
                                .filter(
                                        r ->
                                                same(r, "fba", bill, "fba")
                                                        || same(r, "track", bill, "way"))
                                .findFirst()
                                .orElse(null);
                var target = stock;
                if (route != null) covered.add(key(route));
                else if (!routes.isEmpty()) target = List.of();
                else {
                    var exact = stock.stream().filter(s -> matches(s, bill)).toList();
                    var fba = stock.stream().filter(s -> same(s, "fba", bill, "fba")).toList();
                    if (!exact.isEmpty()) target = exact;
                    else if (!fba.isEmpty() || anyFba && !text(bill, "fba").isBlank()) target = fba;
                }
                allocate(bill, amount(bill, "amount"), target, route, route == null, false);
            }
            boolean unallocated = hasUnallocated();
            BigDecimal quotes = BigDecimal.ZERO;
            for (var r : routes) {
                if (covered.contains(key(r))) continue;
                if (!r.hasNonNull("amount") || !bills.isEmpty() && unallocated) {
                    partial = true;
                    continue;
                }
                var value = amount(r, "amount");
                allocate(r, value, stock, r, false, false);
                quotes = quotes.add(value);
            }
            if (!override && routes.isEmpty() && bills.isEmpty())
                for (var r : stock)
                    allocate(r, amount(r, "freight"), List.of(r), null, false, false);
            for (var r : expenses)
                allocate(
                        r,
                        amount(r, "amount"),
                        stock.stream()
                                .filter(s -> text(r, "sku").isEmpty() || same(s, "sku", r, "sku"))
                                .toList(),
                        null,
                        true,
                        true);
            if (stock.isEmpty()) notes.add("待补货品明细");
            if (stock.stream().anyMatch(r -> !r.hasNonNull("paid"))) notes.add("缺采购价");
            if (stock.size() != of(items, "stock").size()) notes.add("有货品缺数量");
            if (hasUnallocated()) notes.add("有费用未分摊");
            if (!bills.isEmpty() && routes.isEmpty() && anyFba) {
                if (stock.stream()
                        .anyMatch(
                                s ->
                                        !text(s, "fba").isEmpty()
                                                && bills.stream()
                                                        .noneMatch(
                                                                b ->
                                                                        same(s, "fba", b, "fba")
                                                                                || matches(s, b))))
                    notes.add("部分货件未匹配");
                if (stock.stream().anyMatch(s -> text(s, "fba").isBlank())) notes.add("部分行缺货件号");
            }
            if (partial) notes.add(!covered.isEmpty() || quotes.signum() != 0 ? "部分运费待补" : "待补运费");
            if (!partial && covered.size() < routes.size()) notes.add("含手填运费");
            if (!override && bills.isEmpty() && routes.isEmpty())
                notes.add(
                        !stock.isEmpty() && stock.stream().allMatch(r -> r.hasNonNull("freight"))
                                ? "运费预估"
                                : "待结算");
            var goods = sum(of(items, "stock"), "paid");
            var misc = sum(expenses, "amount");
            var paid = sum(of(items, "payment"), "amount");
            var total = goods.add(freight).add(misc);
            for (var r : stock) {
                var f = fees.getOrDefault(key(r), BigDecimal.ZERO);
                var e = extra.getOrDefault(key(r), BigDecimal.ZERO);
                var amt = amount(r, "paid").add(f).add(e);
                var line =
                        detail.addObject()
                                .put("id", key(r))
                                .put("qty", r.path("qty").asInt())
                                .put("freight", f)
                                .put("extra", e)
                                .put("amount", amt);
                if (r.hasNonNull("paid"))
                    line.put("paid", amount(r, "paid"))
                            .put("each", amt.divide(number(r, "qty"), 8, RoundingMode.HALF_UP));
            }
            return result.put("qty", stock.stream().mapToLong(r -> r.path("qty").asLong()).sum())
                    .put("goods", goods)
                    .put("freight", freight)
                    .put("extra", misc)
                    .put("total", total)
                    .put("paid", paid)
                    .put("due", total.subtract(paid))
                    .put("unassigned", unmatched)
                    .put("partial", partial)
                    .put(
                            "settled",
                            override || !bills.isEmpty() && covered.size() == routes.size());
        }

        boolean hasUnallocated() {
            for (var a : assignments) if (a.path("parts").isEmpty()) return true;
            return false;
        }
    }
}
