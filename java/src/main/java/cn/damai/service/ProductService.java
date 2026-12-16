package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 跨店产品价格、供应商与箱规批量变更。 */
public interface ProductService {
    Object bulk(Actor user, ObjectNode data);
}
