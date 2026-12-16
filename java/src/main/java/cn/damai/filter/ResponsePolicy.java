package cn.damai.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.stereotype.Component;

import java.io.IOException;

/** 统一关闭接口缓存和内容类型猜测。已知长度超过上限时提前拒绝请求，避免加载大文件。 */
@Component
public class ResponsePolicy implements Filter {
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var response = (HttpServletResponse) res;
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        if (req.getContentLengthLong() > 58L * 1024 * 1024) {
            response.sendError(413);
            return;
        }
        chain.doFilter(req, res);
    }
}
