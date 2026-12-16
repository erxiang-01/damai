package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.security.Actor;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** 按店铺顺序执行批量变更，旧批次采购单价保持原有快照。 */
@Service
@lombok.RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {
    private final LedgerDataService store;

    /** 统一按店号排序取锁。任一店铺的版本失效，都要回滚整次跨店改价。 */
    @Override
    @Transactional
    public Object bulk(Actor a, ObjectNode d) {
        allow(a.has("product"));
        require(
                d.path("groups").isObject()
                        && !d.path("groups").isEmpty()
                        && d.path("changes").isObject()
                        && !d.path("changes").isEmpty(),
                "请选择商品和修改项");
        ObjectNode patch = (ObjectNode) d.get("changes");
        patch.fieldNames()
                .forEachRemaining(
                        k -> {
                            require(
                                    RecordService.BULK.contains(k)
                                            && !text(patch, k).isEmpty()
                                            && text(patch, k).length() <= 300,
                                    "批量修改字段无效");
                            if (Set.of("unit", "units", "boxWeight").contains(k)) {
                                var n = value(patch, k);
                                require(
                                        n.signum() >= 0
                                                && (k.equals("unit") || n.signum() > 0)
                                                && (!k.equals("units")
                                                        || n.stripTrailingZeros().scale() <= 0),
                                        "请核对单价、箱规和重量");
                                patch.put(k, n);
                            }
                        });
        var shops = new TreeSet<String>();
        d.get("groups").fieldNames().forEachRemaining(shops::add);
        int count = 0;
        for (String sid : shops) {
            a.shop(sid);
            var group = d.path("groups").get(sid);
            store.checkVersion(sid, group.path("rev"));
            var old = store.load(sid);
            Map<String, ObjectNode> next = new LinkedHashMap<>();
            old.forEach((k, v) -> next.put(k, v.deepCopy()));
            require(group.path("ids").isArray() && !group.path("ids").isEmpty(), "请选择产品");
            for (var uid : group.path("ids")) {
                var n = next.get(uid.asText());
                require(n != null && kind(n).equals("product") && active(n), "商品已删除");
                n.setAll(patch);
                count++;
            }
            store.save(a.id(), sid, "bulk", group.path("rev").asLong(), old, next);
        }
        return Map.of("changed", count);
    }
}
