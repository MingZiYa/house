package com.hp.house.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 全局登录拦截：拦 /**，仅放行 SPA 入口与 Vite 产物。
 * Household 的裸路径接口（/search、/export、/template、/update-relation 等）不在放行名单，
 * 因此会被一并保护 —— 这正是期望行为。
 * 遗留多页 UI（dibao.html 等）已随 Vue SPA 上线而删除，故不再放行 /*.html / /css / /js / /partials。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;
    private final AccessAuditInterceptor accessAuditInterceptor;
    private final WritePermissionInterceptor writePermissionInterceptor;

    public WebMvcConfig(JwtInterceptor jwtInterceptor, AccessAuditInterceptor accessAuditInterceptor,
                        WritePermissionInterceptor writePermissionInterceptor) {
        this.jwtInterceptor = jwtInterceptor;
        this.accessAuditInterceptor = accessAuditInterceptor;
        this.writePermissionInterceptor = writePermissionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/api/login",           // 登录本身
                        "/", "/index.html",     // SPA 入口
                        "/favicon.ico", "/error",
                        "/assets/**"            // Vite 打包产物
                );
        // 权限闸门必须在 Jwt 之后：currentRole/currentUser 是它注入的。
        // 注册面用 /** —— 见 WritePermissionInterceptor 注释，/api/** 会漏掉居民主档全部写接口。
        registry.addInterceptor(writePermissionInterceptor)
                .addPathPatterns("/**");
        // 审计：★ 原来只记 /api/**，而 HouseholdController 的 /add、/update、/import
        //   挂在根路径上，导致居民档案的写操作从来没进过审计页。扩到同一张覆盖面。
        registry.addInterceptor(accessAuditInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/assets/**", "/", "/index.html", "/favicon.ico", "/error");
    }
}
