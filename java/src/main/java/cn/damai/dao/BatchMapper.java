package cn.damai.dao;

import cn.damai.model.dto.Allocation;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 补货批次、货件与装箱关联。调用前必须在同一事务取得店铺锁。 */
@Mapper
public interface BatchMapper {
    List<Allocation> allocations(@Param("shop") String shop);

    void removeRoute(@Param("shop") String shop, @Param("route") String route);

    void reserveRoute(@Param("shop") String shop, @Param("route") String route);

    void ensureBatch(@Param("shop") String shop, @Param("batch") String batch);

    void allocate(
            @Param("shop") String shop,
            @Param("batch") String batch,
            @Param("item") Allocation item);

    void clearBatch(@Param("shop") String shop, @Param("batch") String batch);

    int rename(
            @Param("shop") String shop, @Param("batch") String batch, @Param("name") String name);
}
