package cn.damai.filter;

import static cn.damai.domain.Rules.allow;

import cn.damai.service.AccountService;

import jakarta.servlet.http.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** 统一核验同源写入、Redis 登录令牌和授权版本，控制器从请求属性取得操作人。 */
@Component
public class LoginInterceptor implements HandlerInterceptor {
    private final AccountService accounts;
    private final String origin;

    public LoginInterceptor(AccountService accounts, @Value("${app.origin}") String origin) {
        this.accounts = accounts;
        this.origin = origin;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!request.getMethod().equals("GET")) {
            allow(
                    origin.equals(request.getHeader("Origin"))
                            && "1".equals(request.getHeader("X-Daimai")));
        }
        String uri = request.getServletPath();
        if (!uri.equals("/api/login")
                && !uri.equals("/api/logout")
                && !uri.equals("/api/captcha")) {
            request.setAttribute("actor", accounts.current(request));
        }
        return true;
    }
}
