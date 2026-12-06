package com.hp.house.controller;

import com.hp.house.entity.Household;
import com.hp.house.service.DataCheckService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 数据体检查询，仅 ADMIN。返回体沿用全站 {success,data,...}。 */
@RestController
@RequestMapping("/api/data-check")
public class DataCheckController {

    private final DataCheckService dataCheckService;

    public DataCheckController(DataCheckService dataCheckService) {
        this.dataCheckService = dataCheckService;
    }

    private ResponseEntity<Map<String, Object>> forbidden() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", "仅管理员可查看数据体检");
        return ResponseEntity.status(403).body(r);
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(@RequestAttribute("currentRole") String role) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden();
        r.put("success", true);
        r.put("data", dataCheckService.summary());
        return ResponseEntity.ok(r);
    }

    @GetMapping("/detail")
    public ResponseEntity<Map<String, Object>> detail(
            @RequestAttribute("currentRole") String role,
            @RequestParam String check) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!"ADMIN".equals(role)) return forbidden();

        if (dataCheckService.isCross(check)) {
            List<Map<String, Object>> list = dataCheckService.crossDetail(check);
            r.put("success", true);
            r.put("data", list);
            r.put("total", list.size());
            r.put("cross", true);
            r.put("sampled", list.size() >= 200);
        } else {
            List<Household> list = dataCheckService.detail(check);
            r.put("success", true);
            r.put("data", list);
            r.put("total", list.size());
            r.put("cross", false);
            r.put("sampled", list.size() >= 200);
        }
        return ResponseEntity.ok(r);
    }
}
