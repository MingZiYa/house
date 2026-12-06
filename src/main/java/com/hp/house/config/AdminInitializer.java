package com.hp.house.config;

import com.hp.house.entity.SysUser;
import com.hp.house.mapper.SysUserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 表内没有任何用户时，用配置口令创建一个 ADMIN，省得手工去算 BCrypt 哈希。
 * 已有用户则什么都不做，不会覆盖你后续建的数据。
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private final SysUserMapper sysUserMapper;
    private final String adminUsername;
    private final String adminPassword;

    public AdminInitializer(SysUserMapper sysUserMapper,
                            @Value("${house.jwt.admin-username:admin}") String adminUsername,
                            @Value("${house.jwt.admin-password:admin123}") String adminPassword) {
        this.sysUserMapper = sysUserMapper;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (sysUserMapper.countAll() > 0) return;
        SysUser u = new SysUser();
        u.setUsername(adminUsername);
        u.setPassword(new BCryptPasswordEncoder().encode(adminPassword));
        u.setRealName("系统管理员");
        u.setRole("ADMIN");
        u.setEnabled(1);
        sysUserMapper.insert(u);
        System.out.println("[house] 已初始化默认管理员账号：" + adminUsername + "（请尽快修改密码）");
    }
}
