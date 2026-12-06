package com.hp.house.controller;

import com.hp.house.config.BusinessYearHolder;
import com.hp.house.service.MedicalInsuranceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务年度读写。
 * 切换年度不改动任何医保/就业记录，只重算 household.insurance_type 这个派生缓存列，
 * 因此来回切年份是安全且可重复的。
 */
@RestController
@RequestMapping("/api/business-year")
public class BusinessYearController {

    @Autowired
    private BusinessYearHolder businessYear;

    @Autowired
    private MedicalInsuranceService medicalInsuranceService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> get() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("year", businessYear.get());
        r.put("configuredYear", String.valueOf(businessYear.getConfiguredYear()));
        r.put("overridden", businessYear.isOverridden());
        r.put("candidates", businessYear.candidates());
        return ResponseEntity.ok(r);
    }

    /**
     * 切换业务年度。body { "year": "2028" }；传空或 "default" = 清除覆盖、回到配置值。
     * 切完立刻全量对账，否则居民页「医保参保」会整体滞后一年 —— 这一步就是过去必须靠重启
     * （InsuranceTypeSyncRunner）才能补齐的事，现在不用重启了。
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> set(@RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> r = new LinkedHashMap<>();
        Integer prevOverride = businessYear.getOverride();
        try {
            Object raw = body == null ? null : body.get("year");
            String s = raw == null ? "" : String.valueOf(raw).trim();

            Integer target = null;
            if (!s.isEmpty() && !"default".equalsIgnoreCase(s)) {
                if (!s.matches("\\d{4}")) {
                    r.put("success", false);
                    r.put("message", "年度必须是 4 位数字，例如 2028");
                    return ResponseEntity.badRequest().body(r);
                }
                target = Integer.valueOf(s);
            }

            businessYear.set(target);
            int changed;
            try {
                changed = medicalInsuranceService.recomputeAllInsuranceTypes().size();
            } catch (RuntimeException ex) {
                businessYear.set(prevOverride);   // 对账没成就把年度退回原地，不留半改状态
                throw ex;
            }

            String year = businessYear.get();
            r.put("success", true);
            r.put("year", year);
            r.put("configuredYear", String.valueOf(businessYear.getConfiguredYear()));
            r.put("overridden", businessYear.isOverridden());
            r.put("candidates", businessYear.candidates());
            r.put("changed", changed);
            r.put("message", String.format("当前参保年度：%s%s，参保类型标签已重算 %d 人（未改动任何医保记录）",
                    year,
                    businessYear.isOverridden() ? "（临时覆盖，重启后回到 " + businessYear.getConfiguredYear() + "）"
                                                : "（已回到配置默认值）",
                    changed));
            return ResponseEntity.ok(r);
        } catch (IllegalArgumentException e) {
            businessYear.set(prevOverride);
            r.put("success", false);
            r.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(r);
        } catch (Exception e) {
            businessYear.set(prevOverride);
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "切换失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(r);
        }
    }
}
