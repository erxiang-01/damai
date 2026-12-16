package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 信用卡扣款 */
@Getter
@Setter
@TableName(value = "card_charge", autoResultMap = true)
public class CardCharge extends LedgerRow {
    /** 信用卡扣款日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 信用卡扣款项目 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 信用卡扣款金额，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 历史扣款计入方式，已包含在成本中的扣款不再扣减盈亏 */
    @TableField(value = "`count`", updateStrategy = FieldStrategy.ALWAYS)
    private String count;
}
