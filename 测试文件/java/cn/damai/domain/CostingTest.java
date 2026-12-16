package cn.damai.domain;

import static cn.damai.domain.Rules.*;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

/** 覆盖尾差、退款、费用来源、未匹配运单与待报价状态。 */
class CostingTest {
    private ObjectNode row(String id, String kind) {
        return object().put("id", id).put("kind", kind).put("batch", "测试");
    }

    @Test
    void splitReconcilesEveryCentEvenForRefunds() {
        var weights = Map.of("A", BigDecimal.ONE, "B", BigDecimal.ONE, "C", BigDecimal.TEN);
        for (int n = -500; n <= 500; n++) {
            var charge = BigDecimal.valueOf(n, 2);
            var parts = Costing.split(charge, weights);
            assertEquals(charge, parts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        assertEquals(
                new BigDecimal("0.01"),
                Costing.split(
                                new BigDecimal("0.01"),
                                Map.of("B", BigDecimal.ONE, "A", BigDecimal.ONE))
                        .get("A"));
    }

    @Test
    void freightHasOneSourceAndPaymentOnlyReducesBalance() {
        var goods = row("l", "stock").put("paid", 50).put("qty", 5).put("batchFreight", 10);
        var invoice =
                row("i", "invoice")
                        .put("link", "批次 测试")
                        .put("amount", 20)
                        .put("applyFreight", true);
        invoice.remove("batch");
        var bill = row("b", "bill").put("amount", 30);
        var payment = row("p", "payment").put("amount", 15);
        var rows = List.of(goods, invoice, bill, payment);
        var result = Costing.compute(rows).getFirst();
        assertEquals(80, result.get("total").intValue());
        assertEquals(65, result.get("due").intValue());
        bill.put("off", true);
        assertEquals(60, Costing.compute(rows).getFirst().get("total").intValue());
        goods.remove("batchFreight");
        assertEquals(70, Costing.compute(rows).getFirst().get("total").intValue());
    }

    @Test
    void unmatchedWaybillNeverSilentlyChangesUnitCost() {
        var stock = row("a", "stock").put("qty", 3).put("paid", 15);
        var route = row("r", "route").put("fba", "FBA1").put("amount", 8);
        var bill = row("b", "bill").put("fba", "FBA2").put("amount", 11);
        var c = Costing.compute(List.of(stock, route, bill)).getFirst();
        assertEquals(11, c.get("unassigned").intValue());
        assertEquals(15, c.at("/detail/0/amount").intValue());
        assertTrue(c.path("partial").asBoolean());
    }

    @Test
    void missingQuoteAndZeroQuoteAreDifferent() {
        assertNull(Bundles.pricing(object(), "整票"));
        assertEquals(new BigDecimal("0.00"), Bundles.pricing(object().put("rate", 0), "整票"));
        assertThrows(
                IllegalArgumentException.class,
                () -> Bundles.pricing(object().put("rate", 2), "按公斤"));
    }
}
