package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 目的仓与计费报价 */
@Getter
@Setter
@TableName(value = "shipment_route", autoResultMap = true)
public class ShipmentRoute extends LedgerRow {
    /** 同店批次名 */
    @TableField(value = "`batch`", updateStrategy = FieldStrategy.ALWAYS)
    private String batch;

    /** 亚马逊物流货件编号（FBA） */
    @TableField(value = "`fba`", updateStrategy = FieldStrategy.ALWAYS)
    private String fba;

    /** 目的仓 */
    @TableField(value = "`warehouse`", updateStrategy = FieldStrategy.ALWAYS)
    private String warehouse;

    /** 收货地址 */
    @TableField(value = "`address`", updateStrategy = FieldStrategy.ALWAYS)
    private String address;

    /** 物流跟踪单号 */
    @TableField(value = "`track`", updateStrategy = FieldStrategy.ALWAYS)
    private String track;

    /** 解析出该货件的外箱标文件名 */
    @TableField(value = "`filename`", updateStrategy = FieldStrategy.ALWAYS)
    private String filename;

    /** 箱数 */
    @TableField(value = "`boxes`", updateStrategy = FieldStrategy.ALWAYS)
    private Integer boxes;

    /** 该目的仓的计费重量，单位为千克 */
    @TableField(value = "`weight`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal weight;

    /** 该目的仓的物流报价单价 */
    @TableField(value = "`rate`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal rate;

    /** 分仓计费方式，支持整票、按箱或按公斤 */
    @TableField(value = "`method`", updateStrategy = FieldStrategy.ALWAYS)
    private String method;

    /** 该目的仓的预估物流费，单位为元 */
    @TableField(value = "`amount`", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 装箱方式，支持整批按比例、每箱相同或逐仓指定数量 */
    @TableField(value = "`packing`", updateStrategy = FieldStrategy.ALWAYS)
    private String packing;
}
