package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 发票原件和核销 */
@Getter
@Setter
@TableName(value = "invoice", autoResultMap = true)
public class Invoice extends LedgerRow {
    /** 关联对象快照 */
    @TableField(value = "`link`", updateStrategy = FieldStrategy.ALWAYS)
    private String link;

    /** 发票号码 */
    @TableField(value = "`code`", updateStrategy = FieldStrategy.ALWAYS)
    private String code;

    /** 发票开具方名称 */
    @TableField(value = "`name`", updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    /** 开票日期 */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd")
    @TableField(value = "`date`", updateStrategy = FieldStrategy.ALWAYS)
    private java.time.LocalDate date;

    /** 票面价税合计，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 核销金额，元 */
    @TableField(value = "`alloc`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal alloc;

    /** 发票原件文件名 */
    @TableField(value = "`filename`", updateStrategy = FieldStrategy.ALWAYS)
    private String filename;

    /** 发票原件的 SHA-256 摘要 */
    @TableField(value = "`hash`", updateStrategy = FieldStrategy.ALWAYS)
    private String hash;

    /** 是否使用该发票金额核算关联批次的运费 */
    @TableField(value = "`applyFreight`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean applyFreight;
}
