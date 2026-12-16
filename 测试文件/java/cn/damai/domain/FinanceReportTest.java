package cn.damai.domain;

import static cn.damai.domain.Rules.object;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.List;

/** 从明细到首页的金额口径，避免把已在批次或信用卡中扣过的费用扣两次。 */
class FinanceReportTest {
    @Test
    void archivedProductAndHistoricalPayments() {
        var product =
                object().put("kind", "product").put("id", "p").put("sku", "A").put("off", true);
        var line =
                object().put("kind", "stock")
                        .put("id", "s")
                        .put("sku", "a")
                        .put("qty", 3)
                        .put("paid", 10)
                        .put("freight", 1);
        var fee =
                object().put("kind", "charge")
                        .put("productId", "p")
                        .put("count", "已计入信用卡")
                        .put("amount", 2);
        var card = object().put("kind", "card").put("amount", 2);
        var included = object().put("kind", "card").put("amount", 8).put("count", "已含在成本");
        var payout = object().put("kind", "payout").put("amount", 30);
        var report =
                FinanceReport.build(
                        "测试店", List.of(product, line, fee, card, included, payout), List.of());
        assertEquals(17, report.get("net").asInt());
        assertEquals(1, report.get("products").size());
        assertEquals(13, report.at("/products/0/total").asInt());
        assertEquals("3.6667", report.at("/products/0/each").asText());
    }

    @Test
    void weightedUnitPriceAndUnknownFreight() {
        var cost = object();
        var details = cost.putArray("detail");
        details.addObject().put("id", "1").put("qty", 2).put("paid", 8).put("amount", 8);
        details.addObject().put("id", "2").put("qty", 1).put("paid", 7).put("amount", 7);
        var a = object().put("id", "1").put("sku", "A").put("kind", "stock");
        var b = object().put("id", "2").put("sku", "A").put("kind", "stock");
        var row = FinanceReport.batchProducts(cost, List.of(a, b)).getFirst();
        assertEquals(5, row.get("unit").asInt());
        assertTrue(row.get("freight").isNull());
        cost.put("settled", true);
        assertEquals(
                0,
                FinanceReport.batchProducts(cost, List.of(a, b)).getFirst().get("freight").asInt());
    }
}
