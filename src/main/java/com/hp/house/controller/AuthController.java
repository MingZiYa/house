package com.hp.house.controller;

import com.hp.house.entity.SysUser;
import com.hp.house.mapper.SysUserMapper;
import com.hp.house.service.AccessLogService;
import com.hp.house.service.LoginThrottleService;
import com.hp.house.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 登录 / 当前用户信息。无状态 JWT：登录成功返回 token，前端存 localStorage。
 * 密码错误与用户不存在返回同一句话，避免用户名枚举。
 */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final SysUserMapper sysUserMapper;
    private final JwtUtil jwtUtil;
    private final AccessLogService accessLogService;
    private final LoginThrottleService throttle;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthController(SysUserMapper sysUserMapper, JwtUtil jwtUtil, AccessLogService accessLogService,
                          LoginThrottleService throttle) {
        this.sysUserMapper = sysUserMapper;
        this.jwtUtil = jwtUtil;
        this.accessLogService = accessLogService;
        this.throttle = throttle;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Map<String, Object> r = new LinkedHashMap<>();
        String username = body.get("username") == null ? "" : String.valueOf(body.get("username")).trim();
        String password = body.get("password") == null ? "" : String.valueOf(body.get("password"));

        String uk = LoginThrottleService.userKey(username);
        String ik = LoginThrottleService.ipKey(AccessLogService.clientIp(request));

        // ★ 先于密码校验拦截：省一次 BCrypt，也保证「锁定期内正确密码也不放行」
        //   两维度取剩余更长的一个，但对用户回同一句话，绝不区分是账号锁还是 IP 锁、账号是否存在。
        long remain = Math.max(throttle.lockRemainingSeconds(uk), throttle.lockRemainingSeconds(ik));
        if (remain > 0) {
            accessLogService.record("LOGIN_BLOCKED", username, request, 200, "锁定期内尝试，剩余 " + remain + "s");
            r.put("success", false);
            r.put("locked", true);
            r.put("retryAfterSeconds", remain);
            r.put("message", "失败次数过多，为保护账号安全，请在 " + humanize(remain) + "后再试");
            return ResponseEntity.ok(r);
        }

        SysUser u = username.isEmpty() ? null : sysUserMapper.findByUsername(username);
        if (u == null || u.getEnabled() == null || u.getEnabled() != 1
                || !encoder.matches(password, u.getPassword())) {
            throttle.recordFailure(uk, throttle.userMax());
            throttle.recordFailure(ik, throttle.ipMax());
            accessLogService.record("LOGIN_FAIL", username, request, 200, "登录失败");
            r.put("success", false);
            r.put("message", "用户名或密码错误");   // 不透露剩余次数、不透露账号是否存在
            return ResponseEntity.ok(r);
        }

        throttle.recordSuccess(uk);   // 成功清零该账号计数；IP 计数留待窗口自然衰减，防同 NAT 误清

        String token = jwtUtil.generate(u.getUsername(), u.getRole(), rememberOf(body));
        accessLogService.record("LOGIN_OK", u.getUsername(), request, 200, "登录成功 role=" + u.getRole());
        r.put("success", true);
        r.put("token", token);
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("username", u.getUsername());
        user.put("realName", u.getRealName());
        user.put("role", u.getRole());
        // 前端只拿它决定按钮显示不显示；真拦在后端拦截器，改这里不会造成越权
        user.put("perms", com.hp.house.util.Perm.normalize(u.getPerms()));
        r.put("user", user);
        return ResponseEntity.ok(r);
    }

    /** 管理员解锁：按用户名清除锁定/失败计数（IP 维度靠窗口自然衰减）。仅 ADMIN。 */
    @PostMapping("/unlock")
    public ResponseEntity<Map<String, Object>> unlock(
            @RequestAttribute("currentRole") String role,
            @RequestParam(required = false) String username) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) {
            r.put("success", false);
            r.put("message", "仅管理员可解锁账号");
            return ResponseEntity.status(403).body(r);
        }
        if (username == null || username.trim().isEmpty()) {
            r.put("success", false);
            r.put("message", "缺少要解锁的用户名");
            return ResponseEntity.ok(r);
        }
        boolean had = throttle.unlock(LoginThrottleService.userKey(username));
        r.put("success", true);
        r.put("cleared", had);
        r.put("message", had ? ("已解锁「" + username.trim() + "」") : ("「" + username.trim() + "」当前没有锁定记录"));
        return ResponseEntity.ok(r);
    }

    /** 退出登录：前端清 token 前调用一次，记录 LOGOUT（已被拦截器保护，能拿到 currentUser） */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
            @RequestAttribute("currentUser") String currentUser, HttpServletRequest request) {
        accessLogService.record("LOGOUT", currentUser, request, 200, "退出登录");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return ResponseEntity.ok(r);
    }

    /** 供前端刷新后自证登录态；已被拦截器保护，token 无效根本进不来 */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(
            @RequestAttribute("currentUser") String currentUser) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("username", currentUser);
        // 带上角色与权限：管理员改完某人权限，对方刷新页面即生效，不必退出重登。
        SysUser u = sysUserMapper.findByUsername(currentUser);
        if (u != null) {
            r.put("role", u.getRole());
            r.put("perms", com.hp.house.util.Perm.normalize(u.getPerms()));
        }
        return ResponseEntity.ok(r);
    }

    /**
     * 修改自己的登录密码（所有登录用户可用，不校验 ADMIN）：验原密码 → BCrypt 重存。
     * 改完前端会强制退出重登——无状态 JWT 无法作废已发 token，只能靠 7 天自然过期，
     * 所以这里主动清前端 token，让新密码立即成为唯一有效凭证。
     */
    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(
            @RequestAttribute("currentUser") String currentUser,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        String oldPwd = body.get("oldPassword") == null ? "" : String.valueOf(body.get("oldPassword"));
        String newPwd = body.get("newPassword") == null ? "" : String.valueOf(body.get("newPassword"));

        if (newPwd.length() < 6) {
            r.put("success", false); r.put("message", "新密码至少 6 位"); return ResponseEntity.ok(r);
        }
        SysUser u = sysUserMapper.findByUsername(currentUser);
        if (u == null) {
            r.put("success", false); r.put("message", "用户不存在"); return ResponseEntity.ok(r);
        }
        if (!encoder.matches(oldPwd, u.getPassword())) {
            r.put("success", false); r.put("message", "原密码不正确"); return ResponseEntity.ok(r);
        }
        sysUserMapper.updatePassword(u.getId(), encoder.encode(newPwd));
        r.put("success", true); r.put("message", "密码已修改，请重新登录");
        return ResponseEntity.ok(r);
    }

    /** remember 缺省视为 true（保持"默认勾选免登录"的旧行为）；仅显式 false 才短时效 */
    private static boolean rememberOf(Map<String, Object> body) {
        Object raw = body == null ? null : body.get("remember");
        if (raw == null) return true;
        return !"false".equalsIgnoreCase(String.valueOf(raw).trim());
    }

    /** 秒 → 人话：≥120s 说分钟（向上取整），否则说秒 */
    private static String humanize(long seconds) {
        if (seconds >= 120) return ((seconds + 59) / 60) + " 分钟";
        return seconds + " 秒";
    }
}
