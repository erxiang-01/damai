package cn.damai.dao;

import cn.damai.model.dto.FileInfo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 原件下载只读取已授权店铺中单条记录的摘要和文件名。 */
@Mapper
public interface DocumentMapper {
    FileInfo findInvoice(@Param("shop") String shop, @Param("id") String id);

    FileInfo findLabel(@Param("shop") String shop, @Param("id") String id);

    FileInfo findPicture(@Param("shop") String shop, @Param("id") String id);
}
