package com.hp.house.controller;

import com.hp.house.mapper.DeathWarningMapper;
import com.hp.house.service.BusinessWarningService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/warnings")
public class WarningController {

    @Autowired
    private DeathWarningMapper deathWarningMapper;

    @Autowired
    private BusinessWarningService businessWarningService;

    @GetMapping("/death")
    public ResponseEntity<Map<String, Object>> death() {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("dibao", deathWarningMapper.findDeadDibao());
            r.put("tekun", deathWarningMapper.findDeadTekun());
            r.put("disability", deathWarningMapper.findDeadDisability());
            r.put("subsidy", deathWarningMapper.findDeadSubsidy());
            r.put("gaoling", deathWarningMapper.findDeadGaoling());
            r.put("pension", deathWarningMapper.findDeadPension());
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/todo")
    public ResponseEntity<Map<String, Object>> todoSummary() {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            r.put("success", true);
            r.put("data", businessWarningService.summary());
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/todo/detail")
    public ResponseEntity<Map<String, Object>> todoDetail(@RequestParam String type) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            if ("death_pending".equals(type)) {
                Map<String, Object> deathData = businessWarningService.deathDetail();
                long total = deathData.values().stream()
                    .filter(v -> v instanceof List).mapToLong(v -> ((List<?>) v).size()).sum();
                r.put("success", true);
                r.put("data", deathData);
                r.put("death", true);
                r.put("total", total);
            } else {
                Map<String, Object> body = businessWarningService.detail(type);
                r.put("success", true);
                r.putAll(body);
                List<?> list = (List<?>) body.getOrDefault("data", new ArrayList<>());
                r.put("total", list.size());
            }
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }
}