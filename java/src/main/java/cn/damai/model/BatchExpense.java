package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 批次杂费及独立支出 */
@Getter
@Setter
@TableName(value = "batch_expense", autoResultMap = true)
public class BatchExpense extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 费用发生日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 费用归属的卖家商品编码，未指定时按整批分摊 */
    @TableField(value = "`sku`", updateStrategy = FieldStrategy.ALWAYS)
    private String sku;

    /** 费用项目名称 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 本次费用金额，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;
}
