package com.hp.house.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录防爆破：按「用户名」「客户端 IP」两个维度在内存里统计连续失败次数，超阈值临时锁定。
 *
 * 选内存不选库：项目无迁移框架、单机 jar 部署，锁定是「瞬时频率」问题而非「事实」，
 * 内存足够，且重启即清零本身就是「误锁兜底」；跨重启持久化收益极低、代价是要 ALTER 表。
 * 多实例部署时各节点独立计数（阈值按单节点生效）——需要全局共享请改用 Redis 或 DB，本服务已把状态收敛到单个 map，替换成本低。
 */
@Service
public class LoginThrottleService {

    private final boolean enabled;
    private final int userMax;
    private final int ipMax;
    private final long windowMillis;
    private final long lockMillis;

    /** 每个 key 的失败计数与锁定状态；仅在启用时写入 */
    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    /** 内存上限：超过就懒清理过期项，避免异常流量把 map 撑爆 */
    private static final int SWEEP_THRESHOLD = 5000;

    public LoginThrottleService(
            @Value("${house.login.enabled:true}") boolean enabled,
            @Value("${house.login.max-attempts:5}") int userMax,
            @Value("${house.login.ip-max-attempts:20}") int ipMax,
            @Value("${house.login.window-minutes:15}") long windowMinutes,
            @Value("${house.login.lock-minutes:15}") long lockMinutes) {
        this.enabled = enabled;
        this.userMax = Math.max(1, userMax);
        this.ipMax = Math.max(1, ipMax);
        this.windowMillis = Math.max(1, windowMinutes) * 60_000L;
        this.lockMillis = Math.max(1, lockMinutes) * 60_000L;
    }

    public static String userKey(String username) {
        return "u:" + (username == null ? "" : username.trim().toLowerCase());
    }

    public static String ipKey(String ip) {
        return "ip:" + (ip == null ? "?" : ip);
    }

    /** 账号维度的连败上限，供调用方记录失败时传入 */
    public int userMax() { return userMax; }
    /** IP 维度上限 */
    public int ipMax() { return ipMax; }

    /** 当前是否处于锁定期；返回剩余秒数（>0=锁定中，0=未锁定或已关闭） */
    public long lockRemainingSeconds(String key) {
        if (!enabled) return 0;
        Attempt a = attempts.get(key);
        if (a == null) return 0;
        long now = System.currentTimeMillis();
        if (a.lockUntil > now) return (a.lockUntil - now + 999) / 1000;
        return 0;
    }

    /**
     * 记录一次失败。锁定期内的再尝试只保留原锁定结束时间，不叠加、也不因反复试而无限延长
     * （否则攻击者能用「持续撞库」把一个正常用户永久锁死 —— 变成 DoS）。
     */
    public void recordFailure(String key, int max) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        attempts.compute(key, (k, a) -> {
            if (a == null) a = new Attempt();
            if (a.lockUntil > now) return a;                 // 已在锁定期，保持原结束时间
            if (a.windowStart == 0 || now - a.windowStart > windowMillis) {
                a.windowStart = now;                         // 窗口过期 → 重新起算
                a.count = 1;
            } else {
                a.count++;
            }
            if (a.count >= max) a.lockUntil = now + lockMillis;
            return a;
        });
        sweepIfNeeded(now);
    }

    /** 登录成功：清掉该主体计数（账号维度） */
    public void recordSuccess(String key) {
        attempts.remove(key);
    }

    /** 管理员解锁：清掉该 key 的失败与锁定；返回是否确实存在过记录 */
    public boolean unlock(String key) {
        return attempts.remove(key) != null;
    }

    private void sweepIfNeeded(long now) {
        if (attempts.size() < SWEEP_THRESHOLD) return;
        attempts.entrySet().removeIf(e -> {
            Attempt a = e.getValue();
            if (a.lockUntil > now) return false;             // 仍在锁定，保留
            return a.windowStart == 0 || now - a.windowStart > windowMillis; // 未锁且窗口过期 → 回收
        });
    }

    private static final class Attempt {
        int count;
        long windowStart;
        long lockUntil;
    }
}
