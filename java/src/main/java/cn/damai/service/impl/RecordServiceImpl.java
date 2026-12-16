package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.domain.Bundles;
import cn.damai.security.Actor;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.node.*;

import org.springframework.stereotype.Service;

import java.math.*;
import java.util.*;

/** 按类型挑选可编辑字段，防止客户端指定归档标识、原件地址、实付金额或历史计入方式。 */
@Service
public class RecordServiceImpl implements RecordService {
    private final DocumentService files;

    public RecordServiceImpl(DocumentService files) {
        this.files = files;
    }

    /** 从已有记录复制历史字段，仅接收当前类型可修改的属性。金额、商品归属和附件校验完成后才替换记录。 */
    @Override
    public void save(Actor user, ObjectNode payload, Map<String, ObjectNode> rows) {
        require(payload.path("record").isObject(), "请填写明细");
        var input = (ObjectNode) payload.get("record");
        String type = kind(input), uid = key(input);
        user.check(type);
        ObjectNode prior = uid.isEmpty() ? null : rows.get(uid);
        allow(uid.isBlank() || prior != null && kind(prior).equals(type) && !yes(prior, "off"));
        var n = prior == null ? object().put("kind", type).put("id", id()) : prior.deepCopy();
        require(prior == null || !yes(prior, "bundle"), "请从批次编辑混装商品");
        String keys =
                switch (type) {
                    case "product" ->
                            "name sku unit category asin fnsku spec supplier units boxWeight"
                                    + " carton";
                    case "stock" ->
                            "batch date sku name qty unit fba track warehouse boxes weight mode"
                                    + " rate sourceLine";
                    case "shipment" ->
                            "batch date fba track warehouse name sku qty boxes weight channel"
                                    + " carton";
                    case "expense" -> "batch date sku name amount";
                    case "payment" -> "batch date name amount category track";
                    case "tracking" -> "fba track";
                    case "invoice" -> "date link name code amount alloc";
                    case "charge" -> "date productId category amount";
                    case "payout", "card" -> "date name amount";
                    case "pack" -> "name size carton weight units";
                    default -> throw new IllegalArgumentException("该类型不支持直接编辑");
                };
        n.setAll(only(input, keys + " note"));
        for (String k : (keys + " note").split(" "))
            if (input.has(k))
                require(input.get(k).isValueNode() && text(input, k).length() <= 10000, "字段格式不正确");
        if (Set.of("payment", "stock", "expense", "shipment").contains(type)
                && !yes(n, "historical")
                && !(prior != null
                        && text(prior, "batch").isEmpty()
                        && (type.equals("expense") || type.equals("shipment"))))
            require(!text(n, "batch").isBlank() && text(n, "batch").length() <= 150, "请填写批次");
        for (String field :
                List.of(
                        "unit",
                        "qty",
                        "amount",
                        "boxes",
                        "weight",
                        "boxWeight",
                        "rate",
                        "alloc",
                        "units")) {
            if (!n.has(field) || type.equals("pack") && field.equals("weight")) continue;
            BigDecimal v = value(n, field);
            if (v == null) {
                n.remove(field);
                continue;
            }
            boolean integer = Set.of("qty", "boxes", "units").contains(field);
            require(
                    v.signum() >= 0
                            && (!integer
                                    || v.stripTrailingZeros().scale() <= 0
                                            && v.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE))
                                                    <= 0),
                    "无效的金额、重量或件数");
            if (integer) n.put(field, v.intValueExact());
            else n.put(field, Set.of("amount", "alloc").contains(field) ? money(v) : v);
        }
        String date = text(n, "date");
        if (!date.isEmpty()) {
            java.time.LocalDate.parse(date);
            n.put("year", date.substring(0, 4));
        }
        if (Set.of("charge", "card", "payout", "invoice", "payment", "expense").contains(type))
            require(number(n, "amount").signum() > 0, "金额必须大于零");
        if (Set.of("charge", "card", "payout").contains(type)) require(!date.isEmpty(), "请填写日期");
        if (type.equals("product")) {
            String sku = text(n, "sku");
            require(!sku.isEmpty() || yes(n, "pendingSku"), "请填写 SKU");
            require(!text(n, "name").isBlank(), "请填写商品名称");
            if (!sku.isBlank())
                require(
                        rows.values().stream()
                                .noneMatch(
                                        r ->
                                                kind(r).equals(type)
                                                        && !key(r).equals(key(n))
                                                        && sku.equalsIgnoreCase(text(r, "sku"))),
                        "此 SKU 已存在，请检查已删除商品");
            if (prior != null && !text(prior, "sku").isBlank() && !text(prior, "sku").equals(sku))
                require(
                        rows.values().stream()
                                .noneMatch(
                                        r ->
                                                kind(r).equals("stock")
                                                        && text(r, "sku")
                                                                .equalsIgnoreCase(
                                                                        text(prior, "sku"))),
                        "该 SKU 已有进货记录");
            n.put("sku", sku).put("pendingSku", sku.isBlank());
            if (yes(payload, "clear")) n.remove(List.of("photo", "mime"));
            if (yes(payload, "removeLabel")) n.remove(List.of("labelToken", "labelName"));
            if (payload.hasNonNull("data") || payload.hasNonNull("label"))
                n.setAll(files.storeProduct(payload));
        }
        if (type.equals("charge")) {
            var p = rows.get(text(n, "productId"));
            require(
                    p != null
                            && kind(p).equals("product")
                            && (active(p)
                                    || prior != null && text(prior, "productId").equals(key(p))),
                    "请选择本店商品");
            require(
                    !text(n, "category").isEmpty() && text(n, "category").length() <= 80,
                    "请填写费用类别");
            for (String k : List.of("sku", "asin", "fnsku", "name")) n.put(k, text(p, k));
        }
        if (type.equals("charge") || type.equals("card"))
            if (!n.hasNonNull("count")) n.put("count", "单独计入盈亏");
        if (type.equals("stock")) {
            require(
                    number(n, "qty").signum() > 0
                            && (!text(n, "sku").isEmpty() || !text(n, "name").isEmpty()),
                    "请填写商品和数量");
            if (!text(n, "sourceLine").isEmpty())
                require(
                        rows.values().stream()
                                .noneMatch(
                                        r ->
                                                active(r)
                                                        && !key(r).equals(key(n))
                                                        && text(n, "sourceLine")
                                                                .equals(text(r, "sourceLine"))),
                        "该下单行已转补货");
            if (!yes(n, "historical")
                    || !Objects.equals(normalizedUnit(prior), normalizedUnit(n))
                    || number(prior, "qty").compareTo(number(n, "qty")) != 0)
                n.put(
                        "paid",
                        n.hasNonNull("unit")
                                ? money(number(n, "qty").multiply(number(n, "unit")))
                                : null);
            n.put(
                    "freight",
                    yes(n, "historical")
                            ? money(
                                    input.has("freight")
                                            ? nonNegativeFreight(input)
                                            : value(prior, "freight"))
                            : Bundles.pricing(n, text(n, "mode")));
        }
        if (type.equals("invoice")) {
            require(
                    !text(n, "link").isEmpty()
                            && number(n, "alloc").compareTo(number(n, "amount")) <= 0,
                    "请填写关联对象并核对核销金额");
            if (yes(input, "applyFreight") || yes(n, "applyFreight")) allow(user.has("cost"));
            if (input.has("applyFreight")) n.put("applyFreight", yes(input, "applyFreight"));
            if (yes(n, "applyFreight"))
                require(
                        rows.values().stream()
                                .anyMatch(
                                        r ->
                                                active(r)
                                                        && !text(r, "batch").isEmpty()
                                                        && text(n, "link")
                                                                .equals("批次 " + text(r, "batch"))),
                        "请关联有效批次");
            if (payload.hasNonNull("data")) n.setAll(files.storeInvoice(payload));
            require(n.hasNonNull("hash"), "请上传发票原件");
        }
        rows.put(key(n), n);
    }

    // 历史实付可能含折扣，20.00 和 20 是相同单价，不能因小数位变化重算。
    private BigDecimal normalizedUnit(ObjectNode n) {
        var unit = value(n, "unit");
        return unit == null ? null : unit.stripTrailingZeros();
    }

    private BigDecimal nonNegativeFreight(ObjectNode n) {
        var freight = value(n, "freight");
        require(freight == null || freight.signum() >= 0, "请核对运费");
        return freight;
    }
}
