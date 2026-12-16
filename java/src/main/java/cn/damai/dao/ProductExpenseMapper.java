package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.ProductExpense;

import org.apache.ibatis.annotations.Mapper;

/** 归属产品的支出。所有读写均附带店铺编号。 */
@Mapper
public interface ProductExpenseMapper extends LedgerRowMapper<ProductExpense> {
    @Override
    default Class<ProductExpense> entityType() {
        return ProductExpense.class;
    }
}
