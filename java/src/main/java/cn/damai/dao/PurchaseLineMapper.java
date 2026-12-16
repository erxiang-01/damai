package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.PurchaseLine;

import org.apache.ibatis.annotations.Mapper;

/** 进货明细，价格为采购当时的快照。所有读写均附带店铺编号。 */
@Mapper
public interface PurchaseLineMapper extends LedgerRowMapper<PurchaseLine> {
    @Override
    default Class<PurchaseLine> entityType() {
        return PurchaseLine.class;
    }
}
