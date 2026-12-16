package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 货代结算行 */
@Getter
@Setter
@TableName(value = "freight_bill", autoResultMap = true)
public class FreightBill extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 货代运单号 */
    @TableField(value = "`way`", updateStrategy = FieldStrategy.ALWAYS)
    private String way;

    /** 亚马逊物流货件编号（FBA） */
    @TableField(value = "`fba`", updateStrategy = FieldStrategy.ALWAYS)
    private String fba;

    /** 货代结算明细日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 入库日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`arrival`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate arrival;

    /** 货代结算单所列品名 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 目的仓 */
    @TableField(value = "`warehouse`", updateStrategy = FieldStrategy.ALWAYS)
    private String warehouse;

    /** 渠道 */
    @TableField(value = "`channel`", updateStrategy = FieldStrategy.ALWAYS)
    private String channel;

    /** 箱数 */
    @TableField(value = "`boxes`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxes;

    /** 货代结算计费重量，单位为千克 */
    @TableField(value = "`weight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal weight;

    /** 体积 */
    @TableField(value = "`volume`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal volume;

    /** 货代结算单价 */
    @TableField(value = "`rate`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal rate;

    /** 货代结算应收金额，单位为人民币元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 计费项目 */
    @TableField(value = "`fee`", updateStrategy = FieldStrategy.ALWAYS)
    private String fee;

    /** 原币币别 */
    @TableField(value = "`currency`", updateStrategy = FieldStrategy.ALWAYS)
    private String currency;

    /** 结算汇率 */
    @TableField(value = "`exchange`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal exchange;

    /** 原币金额 */
    @TableField(value = "`base`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal base;

    /** 货代公司名称 */
    @TableField(value = "`provider`", updateStrategy = FieldStrategy.ALWAYS)
    private String provider;

    /** 结算单号 */
    @TableField(value = "`settlement`", updateStrategy = FieldStrategy.ALWAYS)
    private String settlement;
}
