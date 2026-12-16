package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 归属产品的支出 */
@Getter
@Setter
@TableName(value = "product_expense", autoResultMap = true)
public class ProductExpense extends LedgerRow {
    /** 产品费用发生日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 同店产品编号 */
    @TableField(value = "`productId`", updateStrategy = FieldStrategy.ALWAYS)
    private String productId;

    /** 手工填写的产品费用类别 */
    @TableField(value = "`category`", updateStrategy = FieldStrategy.ALWAYS)
    private String category;

    /** 本笔产品费用，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 历史产品费用计入方式，防止与信用卡或批次成本重复计算 */
    @TableField(value = "`count`", updateStrategy = FieldStrategy.ALWAYS)
    private String count;

    /** 店铺内的卖家商品编码（SKU） */
    @TableField(value = "`sku`", updateStrategy = FieldStrategy.ALWAYS)
    private String sku;

    /** 费用所属商品的名称快照 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 亚马逊商品标准识别码（ASIN） */
    @TableField(value = "`asin`", updateStrategy = FieldStrategy.ALWAYS)
    private String asin;

    /** 亚马逊物流库存识别码（FNSKU） */
    @TableField(value = "`fnsku`", updateStrategy = FieldStrategy.ALWAYS)
    private String fnsku;
}
