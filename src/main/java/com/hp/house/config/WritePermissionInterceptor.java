package com.hp.house.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hp.house.mapper.SysUserMapper;
import com.hp.house.util.Perm;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 操作级权限闸门。跑在 JwtInterceptor 之后（attribute 已由它注入）。
 *
 * ★ 注册面必须是 /** 而不是 /api/** —— HouseholdController 没有类级 @RequestMapping，
 *   它的 /add、/update、/update-status、/import 全挂在根路径上，只拦 /api/** 等于
 *   把居民主档整张表的写操作放在控制之外（现有的 AccessAudit 就是这个漏法，一并修）。
 *
 * ★ 判定顺序不能乱：先算 required，为 null 就直接放行且**不查库**，
 *   这样 USER 的日常 GET 请求完全没有额外开销。
 */
@Component
public class WritePermissionInterceptor implements HandlerInterceptor {

    private final SysUserMapper sysUserMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public WritePermissionInterceptor(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;

        String uri = req.getRequestURI();
        String required = requiredPerm(req, req.getMethod().toUpperCase());
        if (required == null) return true;

        String role = (String) req.getAttribute("currentRole");
        // ADMIN 无视 perms：保证升级后现有管理员一切照旧
        if (Perm.isAdmin(role)) return true;

        String me = (String) req.getAttribute("currentUser");
        if (me == null || me.isEmpty()) return true;   // 理论不可能：Jwt 已拦；防御性放行不误伤

        com.hp.house.entity.SysUser u = sysUserMapper.findByUsername(me);
        // token 没过期但账号已被删：一个权限都不给。写成 parse(null) 会走"未配置"分支白送基线。
        if (u == null) { reject(resp, required); return false; }

        Set<String> grants = Perm.parse(u.getPerms());
        if (grants.contains(required)) return true;

        reject(resp, required);
        return false;
    }

    /** 返回 null 表示不需要权限（读操作、模板下载、登录相关）。 */
    private static String requiredPerm(HttpServletRequest req, String method) {
        String uri = req.getRequestURI();
        if (uri == null) return null;
        // 静态资源与 SPA 入口
        if (uri.equals("/") || uri.equals("/index.html") || uri.equals("/favicon.ico")
                || uri.equals("/error") || uri.startsWith("/assets/")) return null;

        // 登录自身与"改自己密码"：任何登录用户都必须能用，绝不能按 biz:add 误拦
        if (uri.equals("/api/login") || uri.equals("/api/logout") || uri.equals("/api/me")
                || uri.equals("/api/change-password")) return null;
        // 证明 PDF 预览：任何登录用户都能打印（编辑态未保存时的临时预览）
        if (uri.equals("/api/proof/pdf-preview")) return null;

        // 三个"读也敏感"的系统页：不分 method
        if (uri.startsWith("/api/user"))          return Perm.SYS_USER;
        if (uri.startsWith("/api/access-log"))    return Perm.SYS_AUDIT;
        if (uri.startsWith("/api/data-check"))    return Perm.SYS_CHECK;

        // 业务年度：GET 是读取当前年度（所有页面都要），只有写才管控
        if (uri.startsWith("/api/business-year")) return "GET".equals(method) ? null : Perm.SYS_YEAR;

        // 读操作一律放行（已登录）
        if ("GET".equals(method) || "HEAD".equals(method)) return null;

        // 动作类后缀优先于 method 判定 —— Household 的 /update-status、/update-phone
        // 语义是编辑但用 POST，只看 method 会把它们错归成"新增"。
        // ★ 重算/同步类命名不统一，必须全部收进 sys:recalc。上一版只认 endsWith("/recalc-roles")，
        //   于是 /api/medical/recompute-insurance-types、/api/medical/sync-worker-insurance、
        //   /api/medical/sync-worker-from-pension-batch 三个全表改写接口掉进末尾兜底，
        //   被当成 biz:edit —— 任何录入员都能触发医保险种全表重算。
        if (uri.endsWith("/recalc-roles") || uri.contains("/recompute-") || uri.contains("/sync-")) {
            // 带 ?idCard= 的是单人联动补齐（录入流程里调用），按编辑管，否则录入员会被卡在半路；
            // 没有 idCard 参数的就是批量任务，必须有 sys:recalc。
            String card = req.getParameter("idCard");
            return (card != null && !card.trim().isEmpty()) ? Perm.BIZ_EDIT : Perm.SYS_RECALC;
        }
        if (uri.endsWith("/import"))       return Perm.SYS_IMPORT;
        if (uri.endsWith("/export"))       return Perm.SYS_EXPORT;
        if (uri.endsWith("/unlock"))       return Perm.SYS_USER;   // AuthController 内另有 ADMIN 判定，这里同口径

        if ("DELETE".equals(method)) return Perm.BIZ_DEL;
        if (uri.contains("/update") || uri.endsWith("/head")) return Perm.BIZ_EDIT;
        if ("PUT".equals(method) || "PATCH".equals(method))    return Perm.BIZ_EDIT;
        if (uri.endsWith("/add")) return Perm.BIZ_ADD;
        // POST 到单段裸模块路径（@PostMapping 无子路径 = 各模块的新增）
        if ("POST".equals(method) && uri.matches("^/api/[a-z][a-z-]*$")) return Perm.BIZ_ADD;

        return Perm.BIZ_EDIT;   // 兜底：没识别出来的写操作按"编辑"管，宁可少给也不静默放开
    }

    private void reject(HttpServletResponse resp, String perm) throws Exception {
        resp.setStatus(HttpStatus.FORBIDDEN.value());
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding("UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("noPerm", true);
        body.put("perm", perm);
        body.put("message", "没有「" + Perm.label(perm) + "」权限，请联系管理员开通");
        resp.getWriter().write(objectMapper.writeValueAsString(body));
    }
}