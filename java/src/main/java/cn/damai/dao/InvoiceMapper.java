package cn.damai.dao;

import cn.damai.dao.base.LedgerRowMapper;
import cn.damai.model.Invoice;

import org.apache.ibatis.annotations.Mapper;

/** 发票原件和核销。所有读写均附带店铺编号。 */
@Mapper
public interface InvoiceMapper extends LedgerRowMapper<Invoice> {
    @Override
    default Class<Invoice> entityType() {
        return Invoice.class;
    }
}
