package cn.damai.service.impl;

import static cn.damai.domain.Rules.*;

import cn.damai.dao.*;
import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.LedgerRow;
import cn.damai.model.dto.Allocation;
import cn.damai.service.LedgerDataService;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** 仅按内置实体选择 Mapper。客户端不能传入表名、字段名或任意查询条件。 */
@Service
public class LedgerDataServiceImpl implements LedgerDataService {
    private record Table(String table, List<String> fields) {}

    private final Map<String, Table> tables;
    private final Map<String, LedgerRowMapper<?>> handlers = new HashMap<>();
    private final ShopMapper shops;
    private final BatchMapper batches;
    private final AuditMapper audits;
    private final ObjectMapper json;

    public LedgerDataServiceImpl(
            ShopMapper shops,
            BatchMapper batches,
            AuditMapper audits,
            ObjectMapper json,
            List<LedgerRowMapper<?>> handlers)
            throws IOException {
        this.shops = shops;
        this.batches = batches;
        this.audits = audits;
        this.json = json;
        try (var in = getClass().getResourceAsStream("/tables.json")) {
            tables =
                    json.readValue(
                            in,
                            new com.fasterxml.jackson.core.type.TypeReference<
                                    LinkedHashMap<String, Table>>() {});
        }
        for (var handler : handlers) {
            String table = handler.entityType().getAnnotation(TableName.class).value();
            if (this.handlers.put(table, handler) != null)
                throw new IllegalStateException("重复的明细映射 " + table);
        }
        for (Table table : tables.values())
            if (!this.handlers.containsKey(table.table()))
                throw new IllegalStateException("缺少明细映射 " + table.table());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkVersion(String shop, JsonNode v) {
        Long version = shops.lockRevision(shop);
        require(version != null, "店铺不存在");
        if (!v.isIntegralNumber() || version.longValue() != v.asLong())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "数据已更新，请刷新后重新核对");
    }

    /** 将强类型明细还原为前端和导入器的字段，额外历史属性不能覆盖在用业务字段。 */
    private ObjectNode unpack(LedgerRow row, String kind, Table table) {
        ObjectNode n;
        try {
            n = (ObjectNode) json.readTree(row.getExtras());
        } catch (IOException e) {
            throw new IllegalStateException("附加字段格式错误", e);
        }
        n.put("kind", kind).put("id", row.getRecordId());
        if (Boolean.TRUE.equals(row.getArchived())) n.put("off", true);
        if (Boolean.TRUE.equals(row.getHeld())) n.put("hold", true);
        if (Boolean.TRUE.equals(row.getDeletedBatch())) n.put("deletedBatch", true);
        if (row.getSourceFile() != null) n.put("file", row.getSourceFile());
        if (row.getSourceRef() != null) n.put("source", row.getSourceRef());
        if (row.getNote() != null) n.put("note", row.getNote());
        ObjectNode values = json.valueToTree(row);
        n.remove(table.fields());
        for (String field : table.fields())
            if (values.hasNonNull(field)) n.set(field, values.get(field));
        if (kind.equals("route")) n.putObject("distribution");
        return n;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, ObjectNode> load(String shop) {
        var ordered = new TreeMap<Long, ObjectNode>();
        tables.forEach(
                (kind, t) -> {
                    for (var row : handlers.get(t.table()).listByShop(shop)) {
                        if (ordered.put(row.getSeqNo(), unpack(row, kind, t)) != null)
                            throw new IllegalStateException("重复的账本序号");
                    }
                });
        Map<String, ObjectNode> rows = new LinkedHashMap<>();
        for (var row : ordered.values())
            if (rows.put(key(row), row) != null) throw new IllegalStateException("记录编号冲突");
        for (var a : batches.allocations(shop))
            rows.get(a.routeId()).withObject("/distribution").put(a.lineId(), a.units());
        return rows;
    }

    /** 所有可清空字段都有显式更新策略，清空报价后不会保留原值。 */
    private <T extends LedgerRow> void persist(
            LedgerRowMapper<T> handler,
            Table table,
            String shop,
            ObjectNode n,
            long seq,
            boolean exists) {
        var extra = n.deepCopy();
        extra.remove(
                List.of(
                        "kind",
                        "id",
                        "distribution",
                        "off",
                        "hold",
                        "deletedBatch",
                        "note",
                        "file",
                        "source"));
        var fields = object();
        for (String field : table.fields()) {
            var v = extra.remove(field);
            if (v == null || v.isNull()) continue;
            if (v.isTextual()
                    && v.asText().isEmpty()
                    && Set.of(
                                    "date",
                                    "arrival",
                                    "batch",
                                    "unit",
                                    "units",
                                    "boxWeight",
                                    "weight",
                                    "rate",
                                    "qty",
                                    "perBox",
                                    "boxes",
                                    "alloc",
                                    "amount")
                            .contains(field)) continue;
            fields.set(field, v);
        }
        T entity = json.convertValue(fields, handler.entityType());
        entity.setShopId(shop);
        entity.setRecordId(key(n));
        entity.setSeqNo(seq);
        entity.setArchived(yes(n, "off"));
        entity.setHeld(yes(n, "hold"));
        entity.setDeletedBatch(yes(n, "deletedBatch"));
        entity.setNote(n.path("note").asText(null));
        entity.setSourceFile(n.path("file").asText(null));
        entity.setSourceRef(n.path("source").asText(null));
        entity.setExtras(extra.toString());
        int written = exists ? handler.updateInShop(entity) : handler.insert(entity);
        require(written == 1, "明细写入失败，请刷新后重试");
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void audit(
            String actor, String shop, String action, String resource, Long rev, JsonNode content) {
        String hash = null;
        if (content != null)
            try {
                hash =
                        HexFormat.of()
                                .formatHex(
                                        MessageDigest.getInstance("SHA-256")
                                                .digest(
                                                        content.toString()
                                                                .getBytes(StandardCharsets.UTF_8)));
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }

        audits.append(actor, shop, action, resource, rev, hash);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(
            String actor,
            String shop,
            String action,
            long rev,
            Map<String, ObjectNode> old,
            Map<String, ObjectNode> rows) {
        var dirty =
                rows.values().stream()
                        .filter(n -> !n.equals(old.get(key(n))))
                        .sorted(
                                Comparator.comparingInt(
                                        n ->
                                                yes(n, "off")
                                                        ? 0
                                                        : kind(n).equals("product")
                                                                ? 1
                                                                : kind(n).equals("route") ? 3 : 2))
                        .toList();
        if (dirty.isEmpty()) return;

        require(shops.incrementRevision(shop, rev) == 1, "记录已更新");
        Map<String, Integer> seq = new HashMap<>();
        rows.keySet().forEach(k -> seq.put(k, seq.size()));
        // 同批交换货件号时，先解除旧分配和唯一键占用，写入新值后再建立关系。
        for (var n : dirty)
            if (kind(n).equals("route")) {
                batches.removeRoute(shop, key(n));
                batches.reserveRoute(shop, key(n));
            }
        for (var n : dirty) {
            String batch = text(n, "batch");
            if (!batch.isBlank()) batches.ensureBatch(shop, batch);
            Table t = tables.get(kind(n));
            require(t != null, "无效记录");
            persist(handlers.get(t.table()), t, shop, n, seq.get(key(n)), old.containsKey(key(n)));
            audit(actor, shop, action, kind(n) + "/" + key(n), rev + 1, n);
        }
        for (var n : dirty)
            if (kind(n).equals("route"))
                n.path("distribution")
                        .properties()
                        .forEach(
                                e ->
                                        batches.allocate(
                                                shop,
                                                text(n, "batch"),
                                                new Allocation(
                                                        key(n), e.getKey(), e.getValue().asInt())));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void rename(String shop, String oldName, String newName) {
        if (oldName.equals(newName)) return;
        batches.clearBatch(shop, oldName);
        require(batches.rename(shop, oldName, newName) == 1, "找不到批次");
    }
}
