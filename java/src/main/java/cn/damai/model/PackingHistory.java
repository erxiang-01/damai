package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

/** 旧账本的独立箱规 */
@Getter
@Setter
@TableName(value = "packing_history", autoResultMap = true)
public class PackingHistory extends LedgerRow {
    /** 原账本箱规对应的商品名称 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 历史规格 */
    @TableField(value = "`size`", updateStrategy = FieldStrategy.ALWAYS)
    private String size;

    /** 外箱尺寸 */
    @TableField(value = "`carton`", updateStrategy = FieldStrategy.ALWAYS)
    private String carton;

    /** 每箱件数 */
    @TableField(value = "`units`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer units;

    /** 原账本的单箱重量文本，保留原有单位 */
    @TableField(value = "`weight`", updateStrategy = FieldStrategy.ALWAYS)
    private String weight;
}
