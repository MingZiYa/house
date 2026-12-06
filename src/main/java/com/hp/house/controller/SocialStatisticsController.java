package com.hp.house.controller;

import com.hp.house.service.SocialStatisticsService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/social")
public class SocialStatisticsController {

    private final SocialStatisticsService service;

    public SocialStatisticsController(SocialStatisticsService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return service.overview();
    }

    /** 按组别聚合各救助类型分布，用于 ECharts 柱状图 */
    @GetMapping("/distribution")
    public Map<String, Object> distribution() {
        return service.distributionByGroup();
    }

    /** 导出各组别救助分布明细 Excel */
    @GetMapping("/export-distribution")
    public ResponseEntity<byte[]> exportDistribution() {
        byte[] body = service.exportDistributionExcel();
        String encoded = URLEncoder.encode("各组别救助分布明细.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        h.setContentDispositionFormData("attachment", encoded);
        h.setCacheControl("must-revalidate");
        return ResponseEntity.ok().headers(h).body(body);
    }

    /** 导出各统计口径的正在享受人员明细为 Excel */
    @GetMapping("/export/{type}")
    public ResponseEntity<byte[]> export(@PathVariable String type) {
        byte[] body = service.exportExcel(type);
        String filename = switch (type) {
            case "tekun"    -> "特困人员名单";
            case "dibao"    -> "低保在保名单";
            case "tuopinhu" -> "脱贫户名单";
            case "jiancehu" -> "监测户名单";
            case "poverty"  -> "返贫监测名单";
            case "gaoling"  -> "高龄补贴名单";
            case "pension"  -> "养老待遇名单";
            case "severe"   -> "重残人员名单";
            case "subsidy"  -> "两项补贴名单";
            case "employed" -> "已就业人员名单";
            case "college"  -> "大学生名单";
            default -> "救助名单";
        };
        String encoded = URLEncoder.encode(filename + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        h.setContentDispositionFormData("attachment", encoded);
        h.setCacheControl("must-revalidate");
        return ResponseEntity.ok().headers(h).body(body);
    }
}