package com.hp.house.service;

import com.hp.house.entity.AccessLog;
import com.hp.house.mapper.AccessLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AccessLogService {

    @Autowired
    private AccessLogMapper accessLogMapper;

    /** 记录一条审计；任何异常都吞掉，绝不因审计失败而拖垮业务请求 */
    public void record(String event, String username, HttpServletRequest req, Integer status, String detail) {
        try {
            AccessLog log = new AccessLog();
            log.setEvent(event);
            log.setUsername(username == null || username.isEmpty() ? null : username);
            log.setIp(clientIp(req));
            String ua = req == null ? null : req.getHeader("User-Agent");
            log.setUserAgent(ua == null ? null : (ua.length() > 255 ? ua.substring(0, 255) : ua));
            log.setDetail(detail == null ? null : (detail.length() > 255 ? detail.substring(0, 255) : detail));
            log.setHttpStatus(status);
            accessLogMapper.insert(log);
        } catch (Exception ignore) {
            // 审计写库失败不影响主流程
        }
    }

    public Map<String, Object> paged(String event, String username, String ip, String keyword,
                                     LocalDate startDate, LocalDate endDate, int page, int size) {
        LocalDateTime start = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime end   = endDate   == null ? null : endDate.atTime(LocalTime.MAX);
        int offset = Math.max(0, (page - 1) * size);
        List<AccessLog> data = accessLogMapper.findPage(event, username, ip, keyword, start, end, offset, size);
        long total = accessLogMapper.countByConditions(event, username, ip, keyword, start, end);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size));
        return r;
    }

    public int cleanup(int days) {
        return accessLogMapper.deleteBefore(LocalDateTime.now().minusDays(days));
    }

    public int cleanup(LocalDate before) {
        return accessLogMapper.deleteBefore(before.atStartOfDay());
    }

    /** 生成 CSV（UTF-8 带 BOM，Excel 直接双击不乱码）；字段加引号、内部引号翻倍、去掉换行防串列 */
    public byte[] exportCsv(String event, String username, String ip, String keyword,
                            LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate == null ? null : startDate.atStartOfDay();
        LocalDateTime end   = endDate   == null ? null : endDate.atTime(LocalTime.MAX);
        List<AccessLog> list = accessLogMapper.findByConditions(event, username, ip, keyword, start, end);

        StringBuilder sb = new StringBuilder();
        sb.append('\ufeff');
        sb.append("时间,事件,用户,IP,详情,状态,User-Agent\n");
        for (AccessLog l : list) {
            sb.append(csv(l.getCreateTime() == null ? "" : l.getCreateTime().toString())).append(',')
              .append(csv(l.getEvent())).append(',')
              .append(csv(l.getUsername())).append(',')
              .append(csv(l.getIp())).append(',')
              .append(csv(l.getDetail())).append(',')
              .append(csv(l.getHttpStatus() == null ? "" : String.valueOf(l.getHttpStatus()))).append(',')
              .append(csv(l.getUserAgent())).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String csv(String v) {
        if (v == null) return "\"\"";
        v = v.replace("\r", " ").replace("\n", " ");
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    /** 有反代优先 X-Forwarded-For，否则真实直连 IP */
    public static String clientIp(HttpServletRequest req) {
        if (req == null) return null;
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
        String real = req.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) return real.trim();
        return req.getRemoteAddr();
    }
}