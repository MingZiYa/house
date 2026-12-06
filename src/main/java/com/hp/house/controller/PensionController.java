package com.hp.house.controller;

import com.hp.house.entity.PensionInsurance;
import com.hp.house.service.PensionInsuranceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pension")
public class PensionController {

    @Autowired
    private PensionInsuranceService pensionInsuranceService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(pensionInsuranceService.paged(
                    null, null, null, null, null, null, null, null, null, page, size));
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String year,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String verifyOutside,
            @RequestParam(required = false) String verifyCard,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(pensionInsuranceService.paged(keyword, year, type, status, group,
                    verifyOutside, verifyCard, sortField, sortOrder, page, size));
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> getByIdCard(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            PensionInsurance data = pensionInsuranceService.findByIdCard(idCard);
            if (data != null) {
                response.put("success", true);
                response.put("data", data);
            } else {
                response.put("success", false);
                response.put("message", "未找到养老保险信息");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody PensionInsurance pensionInsurance) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = pensionInsuranceService.insert(pensionInsurance);
            if (result > 0) {
                response.put("success", true);
                response.put("message", "新增成功");
            } else {
                response.put("success", false);
                response.put("message", "新增失败");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> update(
            @PathVariable String idCard,
            @RequestBody PensionInsurance pensionInsurance) {
        Map<String, Object> response = new HashMap<>();
        try {
            pensionInsurance.setIdCard(idCard);
            int result = pensionInsuranceService.update(pensionInsurance);
            if (result > 0) {
                response.put("success", true);
                response.put("message", "更新成功");
            } else {
                response.put("success", false);
                response.put("message", "更新失败");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = pensionInsuranceService.deleteByIdCard(idCard);
            if (result > 0) {
                response.put("success", true);
                response.put("message", "删除成功");
            } else {
                response.put("success", false);
                response.put("message", "删除失败");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /* ========== 手动同步「养老待遇」标签 ========== */
    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> r = new HashMap<>();
        try {
            List<Map<String, Object>> changes = pensionInsuranceService.recalcRoles();
            r.put("success", true);
            r.put("changed", changes.size());
            r.put("changes", changes);
            r.put("message", changes.isEmpty() ? "✅ 养老待遇标签已与台账完全一致，无需调整"
                                                : "共调整 " + changes.size() + " 位居民的养老待遇标签");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 手工核定：逐条标记基本金额 + 标准生效月 ========== */
    @PostMapping("/{id}/mark-basic")
    public ResponseEntity<Map<String, Object>> markBasic(@PathVariable Long id,
                                                         @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new HashMap<>();
        try {
            Object b = body.get("basicAmount");
            java.math.BigDecimal basic = (b == null || b.toString().trim().isEmpty())
                    ? null : new java.math.BigDecimal(b.toString().trim());
            r.put("success", true);
            r.put("message", pensionInsuranceService.markBasicAmount(id, basic, str(body.get("effectiveMonth"))));
        } catch (IllegalArgumentException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "核定失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    /* ========== 申领前置手工核查（外地参保 / 社保卡） ========== */
    @PostMapping("/{id}/verify")
    public ResponseEntity<Map<String, Object>> verify(@PathVariable Long id,
                                                      @RequestBody Map<String, String> body) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("message", pensionInsuranceService.saveVerify(
                    id, body.get("verifyOutside"), body.get("verifyCard")));
        } catch (IllegalArgumentException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "标记失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 申领校验取数：到龄月份 / 应缴与已缴年限 / 是否满足 ========== */
    @GetMapping("/{id}/apply-check")
    public ResponseEntity<Map<String, Object>> applyCheck(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", pensionInsuranceService.applyCheck(id));
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "取数失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 状态流转：待遇申领 / 发放（含金额录入） / 撤回 / 人工标记 ========== */
    @PostMapping("/{id}/transition")
    public ResponseEntity<Map<String, Object>> transition(@PathVariable Long id,
                                                          @RequestParam String to,
                                                          @RequestBody(required = false) com.hp.house.entity.PensionInsurance amounts) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("message", pensionInsuranceService.transition(id, to, amounts));
        } catch (IllegalArgumentException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "操作失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 基础养老金调标（批量更新已领取人员基本金额） ========== */
    @PostMapping("/adjust-basic")
    public ResponseEntity<Map<String, Object>> adjustBasic(
            @RequestParam java.math.BigDecimal basicAmount,
            @RequestParam(required = false) String effectiveMonth,
            @RequestParam(required = false) String group,
            @RequestParam(required = false, defaultValue = "false") boolean allYears,
            @RequestParam(required = false, defaultValue = "false") boolean preview) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.putAll(pensionInsuranceService.adjustBasicAmount(basicAmount, effectiveMonth, group, allYears, preview));
        } catch (IllegalArgumentException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "调标失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 导出（携带当前查询条件，含核查筛选） ========== */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String year,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String verifyOutside,
            @RequestParam(required = false) String verifyCard) {
        try {
            byte[] bytes = pensionInsuranceService.exportToExcel(keyword, year, type, status, group,
                    verifyOutside, verifyCard);
            String filename = URLEncoder.encode("养老保险信息.xlsx", StandardCharsets.UTF_8.name()).replace("+", "%20");
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            h.setContentDispositionFormData("attachment", filename);
            return new ResponseEntity<>(bytes, h, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /* ========== 导入 ========== */
    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(@RequestParam("file") MultipartFile file) {
        Map<String, Object> r = new HashMap<>();
        try {
            if (file == null || file.isEmpty()) {
                r.put("success", false); r.put("message", "请选择文件"); return ResponseEntity.ok(r);
            }
            Map<String, Object> stat = pensionInsuranceService.importFromExcel(file);
            r.put("success", true);
            r.put("message", "导入完成：新增 " + stat.get("inserted") + " 条，更新 "
                              + stat.get("updated") + " 条，跳过 " + stat.get("skipped") + " 条（身份证无效/空行）");
            r.putAll(stat);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "导入失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /* ========== 模板下载 ========== */
    @GetMapping("/template")
    public ResponseEntity<byte[]> template() {
        try {
            byte[] bytes = pensionInsuranceService.createTemplate();
            String filename = URLEncoder.encode("养老保险导入模板.xlsx", StandardCharsets.UTF_8.name()).replace("+", "%20");
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            h.setContentDispositionFormData("attachment", filename);
            return new ResponseEntity<>(bytes, h, HttpStatus.OK);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/upcoming60")
    public ResponseEntity<Map<String, Object>> upcoming60() {
        Map<String, Object> response = new HashMap<>();
        try {
            response.putAll(pensionInsuranceService.upcoming60());
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "加载失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }
}
