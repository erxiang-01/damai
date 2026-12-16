package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import java.util.*;

/** 补货、单据导入和跨明细事务。 */
public interface LedgerService {
    Object apply(Actor user, String action, ObjectNode data);
}
