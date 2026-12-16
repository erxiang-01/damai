package cn.damai.controller;

import static cn.damai.domain.Rules.*;

import cn.damai.model.common.Result;
import cn.damai.security.*;
import cn.damai.service.*;

import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.*;

import lombok.RequiredArgsConstructor;

import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.*;

/** 字母验证码、登录退出和账号维护。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class AccountController {

    private final AccountService accounts;
    private final TokenStore tokens;

    @GetMapping("/captcha")
    public Result<?> captcha(HttpServletRequest req) throws IOException {
        return Result.success(tokens.challenge(req.getRemoteAddr()));
    }

    @GetMapping("/session")
    public Result<Actor> session(@RequestAttribute Actor actor) {
        return Result.success(actor);
    }

    @PostMapping("/login")
    public Result<?> login(
            HttpServletRequest req, HttpServletResponse res, @RequestBody ObjectNode data) {
        accounts.login(req, res, data);
        return Result.success(Map.of("ok", true));
    }

    @PostMapping("/logout")
    public Result<?> logout(HttpServletRequest req, HttpServletResponse res) {
        tokens.logout(req, res);
        return Result.success(Map.of("ok", true));
    }

    /** 修改个人资料后重新签发登录快照，改密后强制重新登录。 */
    @PostMapping("/{action:password|profile|account}")
    public Result<?> modify(
            @RequestAttribute Actor actor,
            @PathVariable String action,
            @RequestBody ObjectNode data,
            HttpServletRequest req,
            HttpServletResponse res) {
        actor.confirm(data);
        accounts.modify(actor, action, data);
        if (action.equals("password")) tokens.logout(req, res);
        if (action.equals("profile")) tokens.issue(req, res, accounts.get(actor.id()));
        return Result.success(Map.of("ok", true));
    }
}
