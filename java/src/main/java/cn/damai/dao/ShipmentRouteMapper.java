package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.ShipmentRoute;

import org.apache.ibatis.annotations.Mapper;

/** 目的仓与计费报价。所有读写均附带店铺编号。 */
@Mapper
public interface ShipmentRouteMapper extends LedgerRowMapper<ShipmentRoute> {
    @Override
    default Class<ShipmentRoute> entityType() {
        return ShipmentRoute.class;
    }
}
