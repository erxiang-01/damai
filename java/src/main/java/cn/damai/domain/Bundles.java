package cn.damai.domain;

import static cn.damai.domain.Rules.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.*;

/** 批次编辑在内存副本上完成。分仓件数、编号和费用全部通过后由服务层一次提交。 */
public final class Bundles {
    private Bundles() {}

    static BigDecimal nonnegative(JsonNode x, String k, boolean integral) {
        var n = value(x, k);
        if (n != null)
            require(
                    n.signum() >= 0
                            && (!integral
                                    || n.stripTrailingZeros().scale() <= 0
                                            && n.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE))
                                                    <= 0),
                    "数量或单价有误");
        return n;
    }

    /** 编辑时只接受原批次中的同类明细，每个编号在本次提交中只能出现一次。 */
    static String identify(
            JsonNode n, String k, Map<String, ObjectNode> existing, Set<String> used) {
        String uid = key(n);
        if (uid.isBlank()) uid = id();
        else require(existing.containsKey(uid) && kind(existing.get(uid)).equals(k), "明细不属于本批次");
        require(used.add(uid), "重复的明细编号");
        return uid;
    }

    /** 按报价方式选择计费基数。空报价保留待结算状态，零报价表示已知免费。 */
    public static BigDecimal pricing(JsonNode n, String mode) {
        var rate = nonnegative(n, "rate", false);
        if (rate == null) return null;
        var m =
                switch (mode) {
                    case "按件" -> number(n, "qty");
                    case "按箱" -> number(n, "boxes");
                    case "按公斤" -> number(n, "weight");
                    case "整票", "" -> BigDecimal.ONE;
                    default -> throw new IllegalArgumentException("计费方式错误");
                };
        require(m.signum() > 0, "请补充箱数、件数或计费重");
        return money(rate.multiply(m));
    }

    /** 先生成进货行，再将各仓件数关联到进货行编号，最后核对每款产品分仓前后的总量。 */
    public static void edit(ObjectNode d, Map<String, ObjectNode> rows) {
        String b = text(d, "batch"),
                date = text(d, "date"),
                mode = d.path("packing").asText("ratio");
        require(!b.isBlank() && b.length() <= 150, "请填写有效批次名");
        if (!date.isBlank()) java.time.LocalDate.parse(date);
        var existing = new HashMap<String, ObjectNode>();
        var fbas = new HashSet<String>();
        for (var r : rows.values())
            if (!yes(r, "off")) {
                if (b.equals(text(r, "batch"))) existing.put(key(r), r);
                else if (kind(r).equals("route") && !text(r, "fba").isBlank())
                    fbas.add(text(r, "fba"));
            }
        require(yes(d, "editing") == !existing.isEmpty(), "批次名已存在或原批次已变动");
        var used = new HashSet<String>();
        var lines = new ArrayList<ObjectNode>();
        require(d.path("lines").isArray() && !d.path("lines").isEmpty(), "请选择产品");
        for (var x : d.path("lines")) {
            String uid = identify(x, "stock", existing, used);
            var old = existing.get(uid);
            require(old == null || !yes(old, "historical"), "历史总账请在补货清单单独核对，不能覆盖为新批次");
            var prod = rows.get(text(x, "product"));
            if ((prod == null || yes(prod, "off")) && old != null) prod = old;
            require(
                    prod != null
                            && (prod == old || kind(prod).equals("product") && active(prod))
                            && !text(prod, "sku").isEmpty(),
                    "请选择本店有效产品");
            var qty = nonnegative(x, "qty", true);
            require(qty != null && qty.signum() > 0, "补货件数必须为正整数");
            var unit = nonnegative(x, "unit", false);
            var n = old == null ? object() : old.deepCopy();
            n.put("id", uid)
                    .put("kind", "stock")
                    .put("batch", b)
                    .put("date", date)
                    .put("year", date.isBlank() ? "待定" : date.substring(0, 4))
                    .put("sku", text(prod, "sku"))
                    .put("asin", text(prod, "asin"))
                    .put("name", text(prod, "name"))
                    .put("qty", qty.intValueExact())
                    .put("unit", unit)
                    .put("paid", unit == null ? null : money(unit.multiply(qty)))
                    .put("bundle", true)
                    .put("perBox", nonnegative(x, "perBox", true))
                    .put("issue", unit == null ? "待补单价" : "");
            if (d.has("batchFreight"))
                n.put("batchFreight", money(nonnegative(d, "batchFreight", false)));
            rows.put(uid, n);
            lines.add(n);
        }
        require(Set.of("uniform", "ratio", "custom").contains(mode), "装箱方式无效");
        long[] packed = new long[lines.size()];
        for (var x : d.path("routes")) {
            String uid = identify(x, "route", existing, used),
                    fba = text(x, "fba").toUpperCase(Locale.ROOT);
            require(fba.isBlank() || fbas.add(fba), "货件编号已使用 " + fba);
            var boxes = nonnegative(x, "boxes", true);
            String method = x.path("method").asText("整票");
            var n =
                    object().put("id", uid)
                            .put("kind", "route")
                            .put("batch", b)
                            .put("fba", fba)
                            .put("packing", mode)
                            .put("boxes", boxes)
                            .put("rate", nonnegative(x, "rate", false))
                            .put("weight", nonnegative(x, "weight", false))
                            .put("method", method)
                            .put("amount", pricing(x, method));
            for (String k : List.of("address", "warehouse", "filename", "track"))
                n.put(k, text(x, k));
            for (String k : List.of("contents", "unknown", "declared"))
                if (x.has(k)) n.set(k, x.get(k));
            ObjectNode allocation = n.putObject("distribution");
            if (!mode.equals("ratio")) {
                boolean uniform = mode.equals("uniform");
                if (uniform) require(boxes != null && boxes.signum() > 0, "请填写各仓箱数");
                for (int j = 0; j < lines.size(); j++) {
                    var line = lines.get(j);
                    var count =
                            uniform
                                    ? number(line, "perBox").multiply(boxes)
                                    : nonnegative(x.path("split"), String.valueOf(j), true);
                    if (count != null && count.signum() > 0) {
                        int countInt = count.intValueExact();
                        packed[j] += countInt;
                        allocation.put(key(line), countInt);
                    }
                }
                require(!allocation.isEmpty(), "请填写各仓商品件数");
            }
            rows.put(uid, n);
        }
        if (!d.path("routes").isEmpty() && !mode.equals("ratio"))
            for (int j = 0; j < lines.size(); j++)
                require(
                        packed[j] == lines.get(j).path("qty").asInt(),
                        "第 " + (j + 1) + " 款分仓总量不等于补货数量");
        for (var old : existing.values())
            if (Set.of("stock", "route").contains(kind(old)) && !used.contains(key(old))) {
                require(!yes(old, "historical"), "原总账不能移除");
                old.put("off", true);
            }
    }
}
