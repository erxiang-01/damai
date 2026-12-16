package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.FreightBill;

import org.apache.ibatis.annotations.Mapper;

/** 货代结算行。所有读写均附带店铺编号。 */
@Mapper
public interface FreightBillMapper extends LedgerRowMapper<FreightBill> {
    @Override
    default Class<FreightBill> entityType() {
        return FreightBill.class;
    }
}
