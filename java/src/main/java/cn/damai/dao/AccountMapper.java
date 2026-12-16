package cn.damai.dao;

import cn.damai.model.Account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 账号与店铺、模块授权。授权变更和版本递增在同一个事务提交。 */
@Mapper
public interface AccountMapper extends BaseMapper<Account> {
    List<String> listShops(@Param("uid") String uid);

    List<String> listModules(@Param("uid") String uid);

    Long activeVersion(@Param("uid") String uid);

    int countOtherLogin(@Param("uid") String uid, @Param("name") String name);

    void deleteShops(@Param("uid") String uid);

    void deleteModules(@Param("uid") String uid);

    void grantShop(@Param("uid") String uid, @Param("shop") String shop);

    void grantModule(@Param("uid") String uid, @Param("page") String page);

    void changePassword(
            @Param("uid") String uid,
            @Param("salt") String salt,
            @Param("verifier") String verifier);

    void updateLogin(
            @Param("uid") String uid, @Param("name") String name, @Param("active") boolean active);

    void revokeSessions(@Param("uid") String uid);
}
