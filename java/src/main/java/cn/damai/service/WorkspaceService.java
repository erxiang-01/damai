package cn.damai.service;

import cn.damai.model.*;
import cn.damai.security.Actor;

import jakarta.servlet.http.*;

import java.util.*;

/** 按用户权限提供工作台视图。 */
public interface WorkspaceService {
    Object read(Actor user);
}
