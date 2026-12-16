package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.CardCharge;

import org.apache.ibatis.annotations.Mapper;

/** 信用卡扣款。所有读写均附带店铺编号。 */
@Mapper
public interface CardChargeMapper extends LedgerRowMapper<CardCharge> {
    @Override
    default Class<CardCharge> entityType() {
        return CardCharge.class;
    }
}
