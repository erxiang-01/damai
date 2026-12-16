package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 按类型校验新增或编辑的明细。 */
public interface RecordService {

    java.util.Set<String> BULK =
            Set.of("unit", "units", "boxWeight", "supplier", "category", "spec", "carton");

    void save(Actor user, ObjectNode payload, Map<String, ObjectNode> rows);
}
