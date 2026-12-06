package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 系统用户，对应 sys_user 表。
 * password 只存 BCrypt 哈希，任何接口都不返回给前端。
 */
@Data
public class SysUser {
    private Long id;
    private String username;
    private String password;      // BCrypt 哈希
    private String realName;
    private String role;          // ADMIN / USER
    /** 操作权限点逗号串。ADMIN 不读此列；USER 为空时按 Perm.DEFAULT_FOR_USER 处理。 */
    private String perms;
    private Integer enabled;      // 1 启用 0 停用
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
