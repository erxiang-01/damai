package cn.damai.dao;

import cn.damai.model.Shop;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 店铺写操作先锁定当前版本，事务结束后才会释放。 */
@Mapper
public interface ShopMapper extends BaseMapper<Shop> {
    Long lockRevision(@Param("shop") String shop);

    int incrementRevision(@Param("shop") String shop, @Param("version") long version);
}
