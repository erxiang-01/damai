package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import com.baomidou.mybatisplus.extension.service.IService;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 店铺维护和工作台选项。 */
public interface ShopService extends IService<Shop> {

    List<Map<String, Object>> shops();

    Object shop(Actor user, ObjectNode payload);
}
