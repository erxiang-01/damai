package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.BatchPayment;

import org.apache.ibatis.annotations.Mapper;

/** 付款只抵扣应付余额。所有读写均附带店铺编号。 */
@Mapper
public interface BatchPaymentMapper extends LedgerRowMapper<BatchPayment> {
    @Override
    default Class<BatchPayment> entityType() {
        return BatchPayment.class;
    }
}
