package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.domain.*;
import cn.damai.security.*;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.node.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.util.*;

/** 服务端按当前账号裁剪数据。首页仅获核算所需的最小字段，不下发发票、供应商或用户原始资料。 */
@Service
public class WorkspaceServiceImpl implements WorkspaceService {
    private final AccountService accounts;
    private final ShopService shopService;
    private final LedgerDataService ledger;

    public WorkspaceServiceImpl(
            AccountService accounts, LedgerDataService ledger, ShopService shopService) {
        this.shopService = shopService;
        this.accounts = accounts;
        this.ledger = ledger;
    }

    /** 在一致的只读事务内按店铺核算，并分别裁剪首页、补货和费用模块需要的字段。 */
    @Override
    @Transactional(readOnly = true)
    public Object read(Actor user) {
        List<Object> views = new ArrayList<>();
        for (var shop : shopService.shops()) {
            String id = shop.get("id").toString();
            if (!user.admin() && !user.shops().contains(id)) continue;
            var records = ledger.load(id).values();
            var costs = Costing.compute(records);
            List<ObjectNode> visible = new ArrayList<>();
            Set<String> links = new LinkedHashSet<>();
            int count = 0;
            for (var r : records) {
                String type = kind(r);
                if (active(r) && type.equals("product")) count++;
                if (user.has("invoice") && !yes(r, "off"))
                    for (var pair : Map.of("batch", "批次 ", "way", "运单 ", "fba", "货件 ").entrySet())
                        if (!text(r, pair.getKey()).isBlank())
                            links.add(pair.getValue() + text(r, pair.getKey()));
                if (user.admin() || !type.equals("control") && user.has(module(type)))
                    visible.add(r);
                else if (type.equals("product") && user.has("cost"))
                    visible.add(only(r, "kind id sku name asin unit units photo off boxWeight"));
                else if (type.equals("product") && (user.has("cash") || user.has("home")))
                    visible.add(only(r, "kind id sku name asin fnsku off"));
                else if (user.has("home")
                        && active(r)
                        && Set.of("stock", "charge", "expense", "card", "payout").contains(type))
                    visible.add(
                            only(
                                    r,
                                    "id kind qty paid freight batch sku name amount count"
                                            + " productId"));
            }
            if (!user.has("shop")) {
                shop.remove("site");
                shop.remove("note");
            }
            if (user.has("product") || user.has("home")) shop.put("products", count);
            if (user.has("cost") || user.has("home")) {
                shop.put("batches", costs.size());
                shop.put("pending", costs.stream().filter(c -> !c.path("notes").isEmpty()).count());
                for (var k : List.of("total", "paid"))
                    shop.put(
                            k,
                            costs.stream()
                                    .map(c -> number(c, k))
                                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            // 财务汇总使用已裁剪的行，不能通过报表补回受限模块的原始数据。
            if (user.has("cost"))
                for (var c : costs)
                    c.putArray("productCosts").addAll(FinanceReport.batchProducts(c, visible));
            var report =
                    FinanceReport.build(
                            shop.get("name").toString(),
                            visible,
                            user.has("home") || user.has("cost") ? costs : List.of());
            views.add(
                    Map.of(
                            "shop",
                            id,
                            "info",
                            shop,
                            "rev",
                            shop.get("rev"),
                            "records",
                            visible,
                            "report",
                            report,
                            "links",
                            links,
                            "costs",
                            user.has("cost")
                                    ? costs
                                    : user.has("home")
                                            ? costs.stream()
                                                    .map(
                                                            c ->
                                                                    only(
                                                                            c,
                                                                            "batch total unassigned"
                                                                                + " notes detail"))
                                                    .toList()
                                            : List.of()));
        }
        return Map.of(
                "me",
                user,
                "people",
                user.admin() ? accounts.listActors() : List.of(),
                "views",
                views);
    }
}
