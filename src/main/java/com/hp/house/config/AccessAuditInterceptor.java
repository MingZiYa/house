package com.hp.house.config;

import com.hp.house.service.AccessLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 访问审计：只记“写操作”和“导出/模板”，不记普通 GET 浏览（降噪）。
 * 注册在 JwtInterceptor 之后，故 currentUser/currentRole 已注入；未登录(401)请求进不到这。
 * 登录成败由 AuthController 单独记，这里跳过 /api/login；审计页自身 /api/access-log 也跳过。
 */
@Component
public class AccessAuditInterceptor implements HandlerInterceptor {

    private final AccessLogService accessLogService;

    public AccessAuditInterceptor(AccessLogService accessLogService) {
        this.accessLogService = accessLogService;
    }

    @Override
    public void afterCompletion(HttpServletRequest req, HttpServletResponse resp, Object handler, Exception ex) {
        String method = req.getMethod().toUpperCase();
        if ("OPTIONS".equals(method)) return;
        String path = req.getRequestURI();
        if (path.startsWith("/api/login") || path.startsWith("/api/access-log")) return;

        String event;
        if (path.endsWith("/export") || path.endsWith("/template")) {
            event = "EXPORT";
        } else if (path.startsWith("/api/") && (method.equals("POST") || method.equals("PUT") || method.equals("DELETE"))) {
            event = "WRITE";
        } else {
            return; // 其余 GET 浏览不记
        }

        String user = (String) req.getAttribute("currentUser");
        accessLogService.record(event, user, req, resp.getStatus(), method + " " + path);
    }
}
