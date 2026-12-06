package com.hp.house.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hp.house.util.JwtUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 登录态校验：要求 Authorization: Bearer <token>。
 * 失败统一返回 401 + {success:false,message}，与前端 http.js 的 401/403 分支对齐。
 * 静态资源与登录接口在 WebMvcConfig 里已放行，不进这里。
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;

        String auth = req.getHeader("Authorization");
        String token = (auth != null && auth.startsWith("Bearer ")) ? auth.substring(7).trim() : null;
        Claims claims = token == null ? null : jwtUtil.parse(token);

        if (claims == null) {
            resp.setStatus(HttpStatus.UNAUTHORIZED.value());
            resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
            resp.setCharacterEncoding("UTF-8");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("message", "未登录或登录已失效，请重新登录");
            resp.getWriter().write(objectMapper.writeValueAsString(body));
            return false;
        }

        // 供下游 Controller 需要时读取当前登录人
        req.setAttribute("currentUser", claims.getSubject());
        req.setAttribute("currentRole", claims.get("role", String.class));
        return true;
    }
}
