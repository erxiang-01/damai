package cn.damai.domain;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.*;
import java.util.*;

/** 金额按人民币元传输，记账时四舍五入到分。缺价与零元必须分开。 */
public final class Rules {
    private Rules() {}

    public static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }

    public static void allow(boolean ok) {
        if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "没有对应的店铺或页面权限");
    }

    public static String text(JsonNode r, String field) {
        return r.path(field).asText("").strip();
    }

    public static boolean yes(JsonNode r, String field) {
        return r.path(field).asBoolean(false);
    }

    public static boolean active(JsonNode r) {
        return !yes(r, "off") && !yes(r, "hold");
    }

    public static String id() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** 统一解析数值并限制大小和精度。留空返回空值，只有允许缺省为零的调用方才使用 number。 */
    public static BigDecimal value(JsonNode n, String key) {
        String v = text(n, key);
        if (v.isEmpty()) return null;
        try {
            BigDecimal d = new BigDecimal(v);
            require(
                    d.abs().compareTo(new BigDecimal("1000000000000")) < 0
                            && Math.abs((long) d.scale()) <= 8,
                    "数字过大或小数位超过 8 位");
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("数字格式错误，请检查 " + key);
        }
    }

    public static BigDecimal money(BigDecimal n) {
        return n == null ? null : n.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal number(JsonNode n, String key) {
        return Objects.requireNonNullElse(value(n, key), BigDecimal.ZERO);
    }

    public static String kind(JsonNode n) {
        return text(n, "kind");
    }

    public static String key(JsonNode n) {
        return text(n, "id");
    }

    /** 将记录类型映射到页面权限，新增类型必须先在这里声明，未知类型一律拒绝。 */
    public static String module(String kind) {
        return switch (kind) {
            case "product", "pack" -> "product";
            case "payout", "card", "charge" -> "cash";
            case "stock", "route", "shipment", "tracking", "bill", "expense", "payment" -> "cost";
            case "invoice" -> "invoice";
            case "control" -> "home";
            default -> throw new IllegalArgumentException("不支持的类型");
        };
    }

    public static ObjectNode object() {
        return JsonNodeFactory.instance.objectNode();
    }

    public static ObjectNode only(ObjectNode node, String fields) {
        return node.deepCopy().retain(fields.split(" "));
    }
}
