package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 付款只抵扣应付余额 */
@Getter
@Setter
@TableName(value = "batch_payment", autoResultMap = true)
public class BatchPayment extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 实际付款日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 付款类别 */
    @TableField(value = "`category`", updateStrategy = FieldStrategy.ALWAYS)
    private String category;

    /** 收款人或收款单位 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 实际付款金额，单位为元，仅冲减批次应付余额 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 支付交易流水号 */
    @TableField(value = "`track`", updateStrategy = FieldStrategy.ALWAYS)
    private String track;
}
