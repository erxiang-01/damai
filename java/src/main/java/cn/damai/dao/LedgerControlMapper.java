package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.LedgerControl;

import org.apache.ibatis.annotations.Mapper;

/** 历史账本对账数。所有读写均附带店铺编号。 */
@Mapper
public interface LedgerControlMapper extends LedgerRowMapper<LedgerControl> {
    @Override
    default Class<LedgerControl> entityType() {
        return LedgerControl.class;
    }
}
