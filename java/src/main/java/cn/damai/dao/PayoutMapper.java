package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.Payout;

import org.apache.ibatis.annotations.Mapper;

/** 店铺实际回款。所有读写均附带店铺编号。 */
@Mapper
public interface PayoutMapper extends LedgerRowMapper<Payout> {
    @Override
    default Class<Payout> entityType() {
        return Payout.class;
    }
}
