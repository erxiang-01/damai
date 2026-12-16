package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 店铺实际回款 */
@Getter
@Setter
@TableName(value = "payout", autoResultMap = true)
public class Payout extends LedgerRow {
    /** 回款日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 回款渠道或来源 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 实际到账金额，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;
}
