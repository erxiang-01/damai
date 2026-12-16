package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

/** 店铺与账本版本 */
@Getter
@Setter
@TableName(value = "shop", autoResultMap = true)
public class Shop {
    /** 永久店铺编号 */
    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    /** 店铺名称 */
    @TableField(value = "`name`")
    private String name;

    /** 站点 */
    @TableField(value = "`site`")
    private String site;

    /** 备注 */
    @TableField(value = "`note`")
    private String note;

    /** 显示顺序 */
    @TableField(value = "`position_no`")
    private Integer positionNo;

    /** 跨页面写入乐观锁 */
    @TableField(value = "`revision`")
    private Long revision;
}
