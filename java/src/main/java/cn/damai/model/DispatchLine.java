package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 货代下单原始行 */
@Getter
@Setter
@TableName(value = "dispatch_line", autoResultMap = true)
public class DispatchLine extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 亚马逊物流货件编号（FBA） */
    @TableField(value = "`fba`", updateStrategy = FieldStrategy.ALWAYS)
    private String fba;

    /** 物流跟踪单号 */
    @TableField(value = "`track`", updateStrategy = FieldStrategy.ALWAYS)
    private String track;

    /** 店铺内的卖家商品编码（SKU） */
    @TableField(value = "`sku`", updateStrategy = FieldStrategy.ALWAYS)
    private String sku;

    /** 货代下单品名 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 货代下单日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 目的仓 */
    @TableField(value = "`warehouse`", updateStrategy = FieldStrategy.ALWAYS)
    private String warehouse;

    /** 渠道 */
    @TableField(value = "`channel`", updateStrategy = FieldStrategy.ALWAYS)
    private String channel;

    /** 箱数 */
    @TableField(value = "`boxes`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxes;

    /** 下单发货件数 */
    @TableField(value = "`qty`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer qty;

    /** 下单重量，单位为千克 */
    @TableField(value = "`weight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal weight;

    /** 体积 */
    @TableField(value = "`volume`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal volume;

    /** 外箱尺寸 */
    @TableField(value = "`carton`", updateStrategy = FieldStrategy.ALWAYS)
    private String carton;
}
