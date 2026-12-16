package cn.damai.domain;

import static cn.damai.domain.Rules.*;

import com.fasterxml.jackson.databind.node.ObjectNode;

import java.math.*;
import java.util.*;
import java.util.function.Predicate;

/** 按权限裁剪后的数据生成店铺和产品报表。以元为单位，每笔先入分再汇总。 */
public final class FinanceReport {
    private FinanceReport() {}

    private static BigDecimal sum(Collection<ObjectNode> rows, String field) {
        return rows.stream()
                .map(r -> money(number(r, field)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal unit(BigDecimal value, BigDecimal qty) {
        return qty.signum() > 0 ? value.divide(qty, 4, RoundingMode.HALF_UP) : null;
    }

    private static String sku(ObjectNode r) {
        return text(r, "sku").toLowerCase(Locale.ROOT);
    }

    private static List<ObjectNode> select(
            List<ObjectNode> rows, String type, Predicate<ObjectNode> filter) {
        return rows.stream().filter(r -> kind(r).equals(type) && filter.test(r)).toList();
    }

    /** 批次中的同款商品可以有多条进货明细。先合计分摊金额，再按总件数计算加权单价。 */
    public static List<ObjectNode> batchProducts(ObjectNode cost, Collection<ObjectNode> records) {
        var rows = new HashMap<String, ObjectNode>();
        for (var r : records) if (kind(r).equals("stock")) rows.put(key(r), r);
        Map<String, List<ObjectNode>> groups = new LinkedHashMap<>();
        for (var line : cost.path("detail")) {
            var row = rows.get(key(line));
            if (row == null) continue;
            groups.computeIfAbsent(sku(row), k -> new ArrayList<>()).add((ObjectNode) line);
        }
        List<ObjectNode> results = new ArrayList<>();
        for (var lines : groups.values()) {
            var row = rows.get(key(lines.getFirst()));
            BigDecimal qty = sum(lines, "qty"),
                    freight = sum(lines, "freight"),
                    amount = sum(lines, "amount");
            boolean known = lines.stream().allMatch(r -> r.hasNonNull("paid"));
            results.add(
                    only(row, "name sku")
                            .put("qty", qty)
                            .put("unit", known ? unit(sum(lines, "paid"), qty) : null)
                            .put(
                                    "freight",
                                    yes(cost, "settled") || freight.signum() != 0
                                            ? unit(freight, qty)
                                            : null)
                            .put("extra", unit(sum(lines, "extra"), qty))
                            .put("each", known ? unit(amount, qty) : null)
                            .put("total", amount));
        }
        return results;
    }

    /** 已归档商品仍关联历史费用。只在资料缺失时按进货快照建立报表行。 */
    public static ObjectNode build(String store, List<ObjectNode> visible, List<ObjectNode> costs) {
        List<ObjectNode> rows = visible.stream().filter(Rules::active).toList();
        var loose = select(rows, "stock", r -> text(r, "batch").isEmpty());
        BigDecimal total = sum(costs, "total").add(sum(loose, "paid")).add(sum(loose, "freight"));
        BigDecimal payout = sum(select(rows, "payout", r -> true), "amount");
        BigDecimal card =
                sum(select(rows, "card", r -> !text(r, "count").equals("已含在成本")), "amount");
        BigDecimal other = sum(select(rows, "expense", r -> text(r, "batch").isEmpty()), "amount");
        BigDecimal operating =
                sum(select(rows, "charge", r -> text(r, "count").equals("单独计入盈亏")), "amount");
        ObjectNode report =
                object().put("store", store)
                        .put("total", total)
                        .put("payout", payout)
                        .put("card", card)
                        .put("other", other)
                        .put("operating", operating)
                        .put(
                                "net",
                                payout.subtract(card)
                                        .subtract(total)
                                        .subtract(other)
                                        .subtract(operating))
                        .put("unassigned", sum(costs, "unassigned"))
                        .put(
                                "pending",
                                costs.stream().filter(c -> !c.path("notes").isEmpty()).count());
        var products = report.putArray("products");
        var bySku = new LinkedHashMap<String, ObjectNode>();
        var byId = new LinkedHashMap<String, ObjectNode>();
        var inventory = new ArrayList<ObjectNode>();
        for (var p : visible)
            if (kind(p).equals("product")) {
                inventory.add(p);
                byId.put(key(p), p);
                if (!sku(p).isEmpty()) bySku.put(sku(p), p);
            }
        Map<String, ObjectNode> details = new HashMap<>();
        for (var cost : costs)
            for (var detail : cost.path("detail")) {
                ObjectNode line = detail.deepCopy();
                StringJoiner notes = new StringJoiner(" · ");
                cost.path("notes").forEach(n -> notes.add(n.asText()));
                line.put("batch", text(cost, "batch")).put("status", notes.toString());
                details.put(key(line), line);
            }
        var purchases = new HashMap<String, List<ObjectNode>>();
        var charges = new HashMap<String, List<ObjectNode>>();
        for (var r : rows) {
            if (kind(r).equals("stock") && !sku(r).isEmpty()) {
                if (!bySku.containsKey(sku(r))) {
                    var p = only(r, "name sku");
                    inventory.add(p);
                    bySku.put(sku(r), p);
                }
                ObjectNode line = details.getOrDefault(key(r), r).deepCopy();
                line.put("date", text(r, "date"));
                if (text(line, "status").isEmpty())
                    line.put(
                            "status",
                            line.hasNonNull("paid") && line.hasNonNull("freight") ? "已核算" : "待核实");
                purchases.computeIfAbsent(sku(r), k -> new ArrayList<>()).add(line);
            } else if (kind(r).equals("charge")) {
                String id = text(r, "productId");
                if (!byId.containsKey(id)) {
                    var p = bySku.get(sku(r));
                    if (p == null || !key(p).isEmpty()) {
                        p = only(r, "name sku");
                        inventory.add(p);
                        if (!sku(p).isEmpty()) bySku.putIfAbsent(sku(p), p);
                    }
                    p.put("id", id);
                    byId.put(id, p);
                }
                charges.computeIfAbsent(id, k -> new ArrayList<>()).add(r);
            }
        }
        for (var p : inventory) {
            var lines =
                    purchases.getOrDefault(sku(p), List.of()).stream()
                            .sorted(
                                    Comparator.comparing((ObjectNode n) -> text(n, "date"))
                                            .reversed())
                            .toList();
            var fees = charges.getOrDefault(key(p), List.of());
            var paid = sum(lines, "paid");
            var freight = sum(lines, "freight");
            var batchExtra = sum(lines, "extra");
            var extra =
                    sum(
                            fees.stream()
                                    .filter(
                                            r ->
                                                    Set.of("单独计入盈亏", "已计入信用卡")
                                                            .contains(text(r, "count")))
                                    .toList(),
                            "amount");
            var qty = sum(lines, "qty");
            var amount = paid.add(freight).add(batchExtra);
            var figures =
                    only(p, "name sku id")
                            .put("store", store)
                            .put("qty", qty)
                            .put("paid", paid)
                            .put("freight", freight)
                            .put("batchExtra", batchExtra)
                            .put("other", extra)
                            .put("extra", batchExtra.add(extra))
                            .put("amount", amount)
                            .put("total", amount.add(extra))
                            .put("each", unit(amount, qty))
                            .put(
                                    "pending",
                                    lines.stream().anyMatch(l -> !text(l, "status").equals("已核算")));
            figures.putArray("purchases").addAll(lines);
            figures.putArray("charges").addAll(fees);
            if (active(p) || !lines.isEmpty() || !fees.isEmpty()) products.add(figures);
        }
        return report;
    }
}
