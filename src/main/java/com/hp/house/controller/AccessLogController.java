package com.hp.house.controller;

import com.hp.house.service.AccessLogService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 访问/登录审计查询，仅 ADMIN。返回体沿用全站 {success,data,total,page,size,totalPages}。
 */
@RestController
@RequestMapping("/api/access-log")
public class AccessLogController {

    private final AccessLogService accessLogService;

    public AccessLogController(AccessLogService accessLogService) {
        this.accessLogService = accessLogService;
    }

    private ResponseEntity<Map<String, Object>> forbidden() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", "仅管理员可查看访问审计");
        return ResponseEntity.status(403).body(r);
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(
            @RequestAttribute("currentRole") String role,
            @RequestParam(required = false) String event,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        r.put("success", true);
        r.putAll(accessLogService.paged(event, username, ip, keyword, start, end, page, size));
        return ResponseEntity.ok(r);
    }

    @DeleteMapping
    public ResponseEntity<Map<String, Object>> cleanup(
            @RequestAttribute("currentRole") String role,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate before,
            @RequestParam(defaultValue = "90") int days) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden(role);
        int n;
        String msg;
        if (before != null) {
            n = accessLogService.cleanup(before);
            msg = "已清理 " + before + " 之前的记录，共 " + n + " 条";
        } else {
            n = accessLogService.cleanup(days);
            msg = "已清理 " + days + " 天前的记录，共 " + n + " 条";
        }
        r.put("success", true);
        r.put("message", msg);
        return ResponseEntity.ok(r);
    }

    /** 导出当前筛选结果为 CSV，走前端 download()（带 Authorization，不进浏览器历史） */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestAttribute("currentRole") String role,
            @RequestParam(required = false) String event,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        if (!"ADMIN".equals(role)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();

        byte[] body = accessLogService.exportCsv(event, username, ip, keyword, start, end);
        String name = URLEncoder.encode("访问审计.csv", StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        h.setContentDispositionFormData("attachment", name);
        h.setCacheControl("must-revalidate, no-transform, max-age=0");
        return new ResponseEntity<>(body, h, HttpStatus.OK);
    }

    // role 参数仅为与 forbidden 签名对齐
    private ResponseEntity<Map<String, Object>> forbidden(String role) { return forbidden(); }
}