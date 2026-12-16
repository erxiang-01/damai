package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.Product;

import org.apache.ibatis.annotations.Mapper;

/** 产品档案。所有读写均附带店铺编号。 */
@Mapper
public interface ProductMapper extends LedgerRowMapper<Product> {
    @Override
    default Class<Product> entityType() {
        return Product.class;
    }
}
