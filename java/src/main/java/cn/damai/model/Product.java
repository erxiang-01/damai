package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 产品档案 */
@Getter
@Setter
@TableName(value = "product", autoResultMap = true)
public class Product extends LedgerRow {
    /** 店铺内的卖家商品编码（SKU） */
    @TableField(value = "`sku`", updateStrategy = FieldStrategy.ALWAYS)
    private String sku;

    /** 商品名称 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 亚马逊商品标准识别码（ASIN） */
    @TableField(value = "`asin`", updateStrategy = FieldStrategy.ALWAYS)
    private String asin;

    /** 亚马逊物流库存识别码（FNSKU） */
    @TableField(value = "`fnsku`", updateStrategy = FieldStrategy.ALWAYS)
    private String fnsku;

    /** 商品类目 */
    @TableField(value = "`category`", updateStrategy = FieldStrategy.ALWAYS)
    private String category;

    /** 当前固定采购单价，单位为元，调整后只影响后续补货 */
    @TableField(value = "`unit`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal unit;

    /** 供应商 */
    @TableField(value = "`supplier`", updateStrategy = FieldStrategy.ALWAYS)
    private String supplier;

    /** 款式规格 */
    @TableField(value = "`spec`", updateStrategy = FieldStrategy.ALWAYS)
    private String spec;

    /** 每箱件数 */
    @TableField(value = "`units`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer units;

    /** 单箱重量，单位为千克 */
    @TableField(value = "`boxWeight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal boxWeight;

    /** 外箱尺寸 */
    @TableField(value = "`carton`", updateStrategy = FieldStrategy.ALWAYS)
    private String carton;

    /** 主图原件的 SHA-256 摘要，用作存储文件名 */
    @TableField(value = "`photo`", updateStrategy = FieldStrategy.ALWAYS)
    private String photo;

    /** 原图类型 */
    @TableField(value = "`mime`", updateStrategy = FieldStrategy.ALWAYS)
    private String mime;

    /** 产品小标签原件的 SHA-256 摘要 */
    @TableField(value = "`labelToken`", updateStrategy = FieldStrategy.ALWAYS)
    private String labelToken;

    /** 标签原文件名 */
    @TableField(value = "`labelName`", updateStrategy = FieldStrategy.ALWAYS)
    private String labelName;

    /** 是否尚未补齐卖家商品编码 */
    @TableField(value = "`pendingSku`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean pendingSku;
}
