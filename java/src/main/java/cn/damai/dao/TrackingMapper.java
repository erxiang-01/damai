package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.Tracking;

import org.apache.ibatis.annotations.Mapper;

/** 物流跟踪。所有读写均附带店铺编号。 */
@Mapper
public interface TrackingMapper extends LedgerRowMapper<Tracking> {
    @Override
    default Class<Tracking> entityType() {
        return Tracking.class;
    }
}
