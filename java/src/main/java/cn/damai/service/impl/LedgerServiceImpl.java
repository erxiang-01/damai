package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.domain.Bundles;
import cn.damai.security.Actor;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** 应用服务负责权限、版本和事务边界。业务规则在账本副本上执行，通过校验后只写变化行。 */
@Service
public class LedgerServiceImpl implements LedgerService {
    private final LedgerDataService store;
    private final DocumentService files;
    private final RecordService records;

    public LedgerServiceImpl(
            LedgerDataService store, DocumentService files, RecordService records) {
        this.store = store;
        this.files = files;
        this.records = records;
    }

    private Map<String, ObjectNode> copy(Map<String, ObjectNode> original) {
        Map<String, ObjectNode> rows = new LinkedHashMap<>();
        original.forEach((k, v) -> rows.put(k, v.deepCopy()));
        return rows;
    }

    /** 批量归档、恢复、改名和导入均按单店事务执行。预览只返回解析结果，正式导入重新解析并校验权限。 */
    @Override
    @Transactional
    public Object apply(Actor a, String action, ObjectNode d) {
        String sid = text(d, "shop");
        a.shop(sid);
        store.checkVersion(sid, d.path("rev"));
        var old = store.load(sid);
        var rows = copy(old);
        var deleted = new HashSet<String>();
        for (var r : old.values()) if (yes(r, "deletedBatch")) deleted.add(text(r, "batch"));
        String b = text(d, "batch");
        switch (action) {
            case "bundle" -> {
                allow(a.has("cost"));
                Bundles.edit(d, rows);
            }
            case "save" -> records.save(a, d, rows);
            case "archive", "restore" -> {
                var r = rows.get(key(d));
                require(r != null, "找不到记录");
                a.check(kind(r));
                if (yes(r, "applyFreight")) allow(a.has("cost"));
                require(
                        !yes(r, "deletedBatch")
                                && !yes(r, "bundle")
                                && !Set.of("bill", "control", "route").contains(kind(r)),
                        "请按批次处理");
                r.put("off", action.equals("archive"));
            }
            case "batchStatus" -> {
                allow(a.has("cost"));
                boolean restore = yes(d, "restore");
                require(!b.isEmpty() && deleted.contains(b) == restore, "批次状态已改变");
                boolean found = false;
                for (var r : rows.values())
                    if (b.equals(text(r, "batch"))) {
                        if (restore) require(yes(r, "off"), "已有同名批次");
                        if (restore ? yes(r, "deletedBatch") : !yes(r, "off")) {
                            r.put("off", !restore).put("deletedBatch", !restore);
                            found = true;
                        }
                    }
                require(found, "未找到批次");
            }
            case "batch" -> {
                allow(a.has("cost"));
                String name = text(d, "new");
                require(
                        !b.isBlank()
                                && !name.isBlank()
                                && !deleted.contains(b)
                                && !deleted.contains(name)
                                && name.length() <= 150,
                        "请核对批次名");
                store.rename(sid, b, name);
                for (var n : rows.values()) {
                    if (b.equals(text(n, "batch"))) n.put("batch", name);
                    if (kind(n).equals("invoice") && text(n, "link").equals("批次 " + b))
                        n.put("link", "批次 " + name);
                }
            }
            case "preview", "import" -> {
                allow(a.has("cost") || a.has("product"));
                var parsed = files.parse("parse", d, rows);
                for (var item : parsed.path("items")) {
                    var n = (ObjectNode) item;
                    String type = kind(n);
                    a.check(type);
                    var prior = old.get(key(n));
                    if (prior != null) allow(kind(prior).equals(type));
                    if (prior == null
                            && !yes(n, "historical")
                            && Set.of("bill", "stock", "shipment").contains(type)
                            && !b.isBlank()) n.put("batch", b);
                    if (action.equals("import")
                            && !yes(n, "historical")
                            && Set.of("stock", "shipment", "bill").contains(type))
                        require(!text(n, "batch").isEmpty(), "请指定批次");
                    rows.put(key(n), n);
                }
                if (action.equals("preview")) return parsed;
            }
            default -> throw new IllegalArgumentException("不支持的业务操作");
        }
        if (!action.equals("batchStatus"))
            for (var n : rows.values())
                if (!n.equals(old.get(key(n))))
                    require(
                            !deleted.contains(text(n, "batch"))
                                    && (old.get(key(n)) == null
                                            || !yes(old.get(key(n)), "deletedBatch")),
                            "请先恢复原批次");
        store.save(a.id(), sid, action, d.path("rev").asLong(), old, rows);
        return Map.of("ok", true);
    }
}
