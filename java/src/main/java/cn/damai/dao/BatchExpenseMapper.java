package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.BatchExpense;

import org.apache.ibatis.annotations.Mapper;

/** 批次杂费及独立支出。所有读写均附带店铺编号。 */
@Mapper
public interface BatchExpenseMapper extends LedgerRowMapper<BatchExpense> {
    @Override
    default Class<BatchExpense> entityType() {
        return BatchExpense.class;
    }
}
