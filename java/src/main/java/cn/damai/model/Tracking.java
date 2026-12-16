package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

/** 物流跟踪 */
@Getter
@Setter
@TableName(value = "tracking", autoResultMap = true)
public class Tracking extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 亚马逊物流货件编号（FBA） */
    @TableField(value = "`fba`", updateStrategy = FieldStrategy.ALWAYS)
    private String fba;

    /** 物流跟踪单号 */
    @TableField(value = "`track`", updateStrategy = FieldStrategy.ALWAYS)
    private String track;
}
