package cn.damai.dao.base;

import cn.damai.model.LedgerRow;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import java.util.List;

/** 店铺账本使用复合主键。约束写入范围，避免同编号的其他店铺记录被覆盖。 */
public interface LedgerRowMapper<T extends LedgerRow> extends BaseMapper<T> {
    /** 返回编译期绑定的实体类型，表名和字段只来自实体映射。 */
    Class<T> entityType();

    default List<T> listByShop(String shopId) {
        return selectList(Wrappers.<T>query().eq("shop_id", shopId));
    }

    default int updateInShop(T row) {
        return update(
                row,
                Wrappers.<T>update().eq("shop_id", row.getShopId()).eq("id", row.getRecordId()));
    }
}
