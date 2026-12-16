package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 进货明细，价格为采购当时的快照 */
@Getter
@Setter
@TableName(value = "purchase_line", autoResultMap = true)
public class PurchaseLine extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 店铺内的卖家商品编码（SKU） */
    @TableField(value = "`sku`", updateStrategy = FieldStrategy.ALWAYS)
    private String sku;

    /** 补货商品名称快照 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 亚马逊商品标准识别码（ASIN） */
    @TableField(value = "`asin`", updateStrategy = FieldStrategy.ALWAYS)
    private String asin;

    /** 补货日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 本次补货件数 */
    @TableField(value = "`qty`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer qty;

    /** 本次补货的采购单价，单位为元 */
    @TableField(value = "`unit`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal unit;

    /** 本行采购货款，单位为元，保留历史总账的实记金额 */
    @TableField(value = "`paid`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal paid;

    /** 明细预估运费，元 */
    @TableField(value = "`freight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal freight;

    /** 整批手填运费，单位为元，同批多行仅汇总一次 */
    @TableField(value = "`batchFreight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal batchFreight;

    /** 本款每箱件数 */
    @TableField(value = "`perBox`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer perBox;

    /** 亚马逊物流货件编号（FBA） */
    @TableField(value = "`fba`", updateStrategy = FieldStrategy.ALWAYS)
    private String fba;

    /** 物流跟踪单号 */
    @TableField(value = "`track`", updateStrategy = FieldStrategy.ALWAYS)
    private String track;

    /** 目的仓 */
    @TableField(value = "`warehouse`", updateStrategy = FieldStrategy.ALWAYS)
    private String warehouse;

    /** 箱数 */
    @TableField(value = "`boxes`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxes;

    /** 本行计费重量，单位为千克 */
    @TableField(value = "`weight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal weight;

    /** 运费计价方式 */
    @TableField(value = "`mode`", updateStrategy = FieldStrategy.ALWAYS)
    private String mode;

    /** 本行物流单价，按所选计费方式计算运费 */
    @TableField(value = "`rate`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal rate;

    /** 原下单行编号 */
    @TableField(value = "`sourceLine`", updateStrategy = FieldStrategy.ALWAYS)
    private String sourceLine;

    /** 批量补货标识 */
    @TableField(value = "`bundle`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean bundle;
}
