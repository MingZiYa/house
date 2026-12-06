package com.hp.house.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * 无状态 JWT 签发与校验。HS256，密钥来自 house.jwt.secret（≥32 字节）。
 * 有效期 house.jwt.expire-days（默认 7 天），前端把 token 存 localStorage 实现免登录。
 */
@Component
public class JwtUtil {

    private final SecretKey key;
    private final long rememberMillis;   // 勾选"免登录"：默认 7 天
    private final long sessionMillis;    // 未勾选：短时，默认 8 小时

    public JwtUtil(@Value("${house.jwt.secret}") String secret,
                   @Value("${house.jwt.expire-days:7}") long expireDays,
                   @Value("${house.jwt.session-hours:8}") long sessionHours) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("house.jwt.secret 长度不足 32 字节，无法用于 HS256 签名");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.rememberMillis = expireDays * 24L * 60L * 60L * 1000L;
        this.sessionMillis = Math.max(1L, sessionHours) * 60L * 60L * 1000L;
    }

    /** 签发 token：remember=true 给 7 天，false 给短时（配合前端 sessionStorage） */
    public String generate(String username, String role, boolean remember) {
        long ttl = remember ? rememberMillis : sessionMillis;
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .claim("remember", remember)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttl))
                .signWith(key)
                .compact();
    }

    /** 校验并解析；无效/过期返回 null，由调用方统一转 401 */
    public Claims parse(String token) {
        try {
            return Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
