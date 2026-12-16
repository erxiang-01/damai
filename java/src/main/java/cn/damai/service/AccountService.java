package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import com.baomidou.mybatisplus.extension.service.IService;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 登录校验、个人资料、店铺权限和模块权限。 */
public interface AccountService extends IService<Account> {

    Actor get(String uid);

    List<Actor> listActors();

    Actor current(HttpServletRequest request);

    void login(HttpServletRequest request, HttpServletResponse response, ObjectNode body);

    void modify(Actor actor, String action, ObjectNode data);
}
