package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.PackingHistory;

import org.apache.ibatis.annotations.Mapper;

/** 旧账本的独立箱规。所有读写均附带店铺编号。 */
@Mapper
public interface PackingHistoryMapper extends LedgerRowMapper<PackingHistory> {
    @Override
    default Class<PackingHistory> entityType() {
        return PackingHistory.class;
    }
}
