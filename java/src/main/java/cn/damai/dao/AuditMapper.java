package cn.damai.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 只记录业务摘要，禁止将口令和上传原件写入审计表。 */
@Mapper
public interface AuditMapper {
    void append(
            @Param("actor") String actor,
            @Param("shop") String shop,
            @Param("action") String action,
            @Param("resource") String resource,
            @Param("revision") Long revision,
            @Param("hash") String hash);
}
