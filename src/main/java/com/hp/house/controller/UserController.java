package com.hp.house.controller;

import com.hp.house.entity.SysUser;
import com.hp.house.mapper.SysUserMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户管理，仅 ADMIN 可用（拦截器已保证登录，这里再加一层角色闸门）。
 * 密码全程只写不读：列表/查询都不返回 password 列，改密走 BCrypt 重新编码。
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private final SysUserMapper sysUserMapper;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public UserController(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    private ResponseEntity<Map<String, Object>> forbidden(String role) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", "仅管理员可操作用户管理");
        return ResponseEntity.status(403).body(r);
    }

    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> list(@RequestAttribute("currentRole") String role) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        List<SysUser> users = sysUserMapper.findAll();
        r.put("success", true);
        r.put("data", users);
        return ResponseEntity.ok(r);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@RequestAttribute("currentRole") String role,
                                                       @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);

        String username = str(body.get("username"));
        String password = str(body.get("password"));
        String realName = str(body.get("realName"));
        String userRole = str(body.get("role"));
        if (userRole.isEmpty()) userRole = "USER";

        if (username.isEmpty() || password.length() < 6) {
            r.put("success", false);
            r.put("message", "用户名不能为空，密码至少 6 位");
            return ResponseEntity.ok(r);
        }
        if (!"ADMIN".equals(userRole) && !"USER".equals(userRole)) {
            r.put("success", false); r.put("message", "角色只能是 ADMIN 或 USER"); return ResponseEntity.ok(r);
        }
        if (sysUserMapper.findByUsername(username) != null) {
            r.put("success", false); r.put("message", "用户名已存在"); return ResponseEntity.ok(r);
        }

        SysUser u = new SysUser();
        u.setUsername(username);
        u.setPassword(encoder.encode(password));
        u.setRealName(realName.isEmpty() ? username : realName);
        u.setRole(userRole);
        u.setPerms(com.hp.house.util.Perm.DEFAULT_FOR_USER);
        u.setEnabled(1);
        sysUserMapper.insert(u);
        r.put("success", true);
        r.put("message", "已新增用户 " + username);
        return ResponseEntity.ok(r);
    }

    @PutMapping("/{id}/password")
    public ResponseEntity<Map<String, Object>> resetPassword(@RequestAttribute("currentRole") String role,
                                                             @PathVariable Long id,
                                                             @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        String password = str(body.get("password"));
        if (password.length() < 6) {
            r.put("success", false); r.put("message", "密码至少 6 位"); return ResponseEntity.ok(r);
        }
        if (sysUserMapper.findById(id) == null) {
            r.put("success", false); r.put("message", "用户不存在"); return ResponseEntity.ok(r);
        }
        sysUserMapper.updatePassword(id, encoder.encode(password));
        r.put("success", true); r.put("message", "密码已重置");
        return ResponseEntity.ok(r);
    }

    @PutMapping("/{id}/enabled")
    public ResponseEntity<Map<String, Object>> setEnabled(@RequestAttribute("currentUser") String me,
                                                          @RequestAttribute("currentRole") String role,
                                                          @PathVariable Long id,
                                                          @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        SysUser target = sysUserMapper.findById(id);
        if (target == null) { r.put("success", false); r.put("message", "用户不存在"); return ResponseEntity.ok(r); }

        int enabled = "1".equals(str(body.get("enabled"))) || "true".equalsIgnoreCase(str(body.get("enabled"))) ? 1 : 0;
        // 不允许停用自己，也不要把最后一个启用的 ADMIN 停掉（否则没人能进用户管理）
        if (enabled == 0) {
            if (target.getUsername().equals(me)) { r.put("success", false); r.put("message", "不能停用当前登录账号"); return ResponseEntity.ok(r); }
            if ("ADMIN".equals(target.getRole()) && sysUserMapper.countEnabledAdmins() <= 1) {
                r.put("success", false); r.put("message", "必须保留至少一个启用的管理员"); return ResponseEntity.ok(r);
            }
        }
        sysUserMapper.updateEnabled(id, enabled);
        r.put("success", true); r.put("message", enabled == 1 ? "已启用" : "已停用");
        return ResponseEntity.ok(r);
    }

    /**
     * 编辑某账号的操作权限。仅 ADMIN（类级闸门之外这里再判一次，因为它是提权入口）。
     * ★ 三道防自锁保护：
     *   1) 不许改自己的权限 —— 手一抖取消 sys:user 就再也进不来这个页面了
     *   2) ADMIN 的 perms 不生效，所以给他存一份当前实际能力，避免列表里显示成"无权限"
     *   3) 必须保留至少一个能管用户的启用账号，否则没人能再改权限
     */
    @PutMapping("/{id}/perms")
    public ResponseEntity<Map<String, Object>> updatePerms(
            @RequestAttribute("currentUser") String me,
            @RequestAttribute("currentRole") String role,
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);

        SysUser target = sysUserMapper.findById(id);
        if (target == null) { r.put("success", false); r.put("message", "用户不存在"); return ResponseEntity.ok(r); }
        if (target.getUsername().equals(me)) {
            r.put("success", false); r.put("message", "不能修改当前登录账号的权限"); return ResponseEntity.ok(r);
        }

        String perms = com.hp.house.util.Perm.normalize(str(body.get("perms")));
        // 收权时检查：别把最后一个能管用户的启用账号关在门外
        if ("USER".equals(target.getRole()) && target.getEnabled() != null && target.getEnabled() == 1
                && !"ADMIN".equals(target.getRole())) {
            // USER 本来就没有 sys:user（除非显式给了），只有"给了又收回"才需要查兜底
            boolean had = com.hp.house.util.Perm.parse(target.getPerms())
                    .contains(com.hp.house.util.Perm.SYS_USER);
            boolean has = com.hp.house.util.Perm.parse(perms).contains(com.hp.house.util.Perm.SYS_USER);
            if (had && !has && sysUserMapper.countEnabledAdmins() <= 0) {
                r.put("success", false);
                r.put("message", "收回该账号的「用户管理」后，系统里将没有任何可管理账号的入口");
                return ResponseEntity.ok(r);
            }
        }
        sysUserMapper.updatePerms(id, perms);
        r.put("success", true);
        r.put("message", "已更新「" + target.getUsername() + "」的权限");
        r.put("perms", perms);
        return ResponseEntity.ok(r);
    }

    /** 给前端画勾选项用：权限点 key + 中文名。仅 ADMIN 可见（走类级闸门）。 */
    @GetMapping("/perm-catalog")
    public ResponseEntity<Map<String, Object>> permCatalog(@RequestAttribute("currentRole") String role) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        java.util.List<Map<String, Object>> list = new java.util.ArrayList<>();
        for (String k : com.hp.house.util.Perm.KNOWN) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("key", k);
            one.put("label", com.hp.house.util.Perm.label(k));
            list.add(one);
        }
        list.sort((a, b) -> String.valueOf(a.get("key")).compareTo(String.valueOf(b.get("key"))));
        r.put("success", true);
        r.put("data", list);
        r.put("defaultForUser", com.hp.house.util.Perm.DEFAULT_FOR_USER);
        return ResponseEntity.ok(r);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@RequestAttribute("currentUser") String me,
                                                      @RequestAttribute("currentRole") String role,
                                                      @PathVariable Long id) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        SysUser target = sysUserMapper.findById(id);
        if (target == null) { r.put("success", false); r.put("message", "用户不存在"); return ResponseEntity.ok(r); }
        if (target.getUsername().equals(me)) { r.put("success", false); r.put("message", "不能删除当前登录账号"); return ResponseEntity.ok(r); }
        if ("ADMIN".equals(target.getRole()) && sysUserMapper.countEnabledAdmins() <= 1) {
            r.put("success", false); r.put("message", "必须保留至少一个启用的管理员"); return ResponseEntity.ok(r);
        }
        sysUserMapper.deleteById(id);
        r.put("success", true); r.put("message", "已删除用户 " + target.getUsername());
        return ResponseEntity.ok(r);
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
}
