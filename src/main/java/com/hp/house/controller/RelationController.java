package com.hp.house.controller;

import com.hp.house.service.FamilyRelationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** 跨户家庭关系关联：分户/迁出/外嫁后按身份证维持亲属关系 */
@RestController
@RequestMapping("/api/relation")
public class RelationController {

    private final FamilyRelationService service;

    public RelationController(FamilyRelationService service) {
        this.service = service;
    }

    @GetMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> list(@PathVariable String idCard) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            r.put("success", true);
            r.put("data", service.listByCard(idCard));
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "查询关系失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /** 一户通：整户成员的关系汇总（含同户与跨户） */
    @GetMapping("/of-household/{householdNo}")
    public ResponseEntity<Map<String, Object>> listByHousehold(@PathVariable String householdNo) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            r.put("success", true);
            r.put("data", service.listByHousehold(householdNo));
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "查询家庭关系失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> add(@RequestBody Map<String, String> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            service.add(body.get("aIdCard"), body.get("bIdCard"), body.get("rel"));
            r.put("success", true);
        } catch (IllegalArgumentException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "关联失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> remove(@PathVariable Long id) {
        Map<String, Object> r = new LinkedHashMap<>();
        try {
            service.remove(id);
            r.put("success", true);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "解除失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }
}
