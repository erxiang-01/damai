package cn.damai.model;

import com.baomidou.mybatisplus.annotation.*;

import lombok.Getter;
import lombok.Setter;

/** 登录用户 */
@Getter
@Setter
@TableName(value = "account", autoResultMap = true)
public class Account {
    /** 账号编号 */
    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    /** 登录名 */
    @TableField(value = "`login_name`")
    private String loginName;

    /** 校验登录密码所用的随机盐值 */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @TableField(value = "`salt`")
    private String salt;

    /** 登录密码经 PBKDF2 与 SHA-256 派生的校验值 */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @TableField(value = "`verifier`")
    private String verifier;

    /** 是否拥有全部店铺和页面的管理权限 */
    @TableField(value = "`is_admin`")
    private Boolean isAdmin;

    /** 是否启用 */
    @TableField(value = "`active`")
    private Boolean active;

    /** 姓名 */
    @TableField(value = "`full_name`")
    private String fullName;

    /** 手机号 */
    @TableField(value = "`phone`")
    private String phone;

    /** 职位 */
    @TableField(value = "`position_name`")
    private String positionName;

    /** 授权版本号，改密、变更资料或权限后递增，旧会话随即失效 */
    @TableField(value = "`auth_version`")
    private Long authVersion;
}
