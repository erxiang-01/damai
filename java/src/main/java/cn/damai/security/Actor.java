package cn.damai.security;

import static cn.damai.domain.Rules.*;

import java.util.*;

/** Redis 会话仅存非凭据资料和授权快照。每次请求核对 MySQL 中的启用状态与授权版本。 */
public record Actor(
        String id,
        String name,
        String fullName,
        String phone,
        String position,
        boolean admin,
        boolean active,
        List<String> shops,
        List<String> pages,
        long version) {
    public boolean has(String page) {
        return admin || pages.contains(page);
    }

    public void shop(String id) {
        allow(admin || shops.contains(id));
    }

    /** 防止账号切换后旧页面仍代另一人提交数据。 */
    public void confirm(com.fasterxml.jackson.databind.JsonNode payload) {
        allow(id.equals(text(payload, "actor")));
    }

    public void check(String type) {
        allow(has(module(type)));
    }
}
