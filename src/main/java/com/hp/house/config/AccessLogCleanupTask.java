package com.hp.house.config;

import com.hp.house.service.AccessLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 访问审计表定期瘦身：每周一 03:00 删除 keep-days 天前的记录。
 * keep-days 走配置 house.audit.keep-days，默认 180 天；设很大即可变相关闭自动删。
 */
@Component
public class AccessLogCleanupTask {

    private static final Logger log = LoggerFactory.getLogger(AccessLogCleanupTask.class);

    @Value("${house.audit.keep-days:180}")
    private int keepDays;

    @Autowired
    private AccessLogService accessLogService;

    @Scheduled(cron = "0 0 3 ? * MON")
    public void cleanup() {
        try {
            int n = accessLogService.cleanup(keepDays);
            log.info("[审计清理] 已删除 {} 天前的访问审计记录 {} 条", keepDays, n);
        } catch (Exception e) {
            log.warn("[审计清理] 执行失败：{}", e.getMessage(), e);
        }
    }
}
