package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

/** 店内明细公共列。主键由店铺和记录编号组成，修改时必须同时匹配两列。 */
@Getter
@Setter
public abstract class LedgerRow {
    /** 所属店铺 */
    @TableField(value = "`shop_id`", updateStrategy = FieldStrategy.NEVER)
    private String shopId;

    /** 记录编号，兼容原账本 */
    @TableField(value = "`id`", updateStrategy = FieldStrategy.NEVER)
    private String recordId;

    /** 店内原始顺序 */
    @TableField(value = "`seq_no`", updateStrategy = FieldStrategy.ALWAYS)
    private Long seqNo;

    /** 软删除 */
    @TableField(value = "`archived`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean archived;

    /** 待核实，不计入汇总 */
    @TableField(value = "`held`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean held;

    /** 随批次归档 */
    @TableField(value = "`deleted_batch`", updateStrategy = FieldStrategy.ALWAYS)
    private Boolean deletedBatch;

    /** 备注 */
    @TableField(value = "`note`", updateStrategy = FieldStrategy.ALWAYS)
    private String note;

    /** 来源行 */
    @TableField(value = "`source_ref`", updateStrategy = FieldStrategy.ALWAYS)
    private String sourceRef;

    /** 导入原件名 */
    @TableField(value = "`source_file`", updateStrategy = FieldStrategy.ALWAYS)
    private String sourceFile;

    /** 历史附加属性，禁止存放核心金额 */
    @TableField(value = "`extras`", updateStrategy = FieldStrategy.ALWAYS)
    private String extras;
}
