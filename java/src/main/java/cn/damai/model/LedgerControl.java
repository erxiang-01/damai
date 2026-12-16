package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 历史账本对账数 */
@Getter
@Setter
@TableName(value = "ledger_control", autoResultMap = true)
public class LedgerControl extends LedgerRow {
    /** 原账本对账支出合计，单位为元 */
    @TableField(value = "`spent`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal spent;

    /** 原账本对账收入合计，单位为元 */
    @TableField(value = "`income`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal income;
}
