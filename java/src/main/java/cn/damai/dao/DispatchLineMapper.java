package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.DispatchLine;

import org.apache.ibatis.annotations.Mapper;

/** 货代下单原始行。所有读写均附带店铺编号。 */
@Mapper
public interface DispatchLineMapper extends LedgerRowMapper<DispatchLine> {
    @Override
    default Class<DispatchLine> entityType() {
        return DispatchLine.class;
    }
}
