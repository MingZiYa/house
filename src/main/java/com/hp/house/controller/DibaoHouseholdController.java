package com.hp.house.controller;

import com.hp.house.entity.*;
import com.hp.house.mapper.DibaoElectricMapper;
import com.hp.house.service.DibaoHouseholdService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 低保户级新端点（与老 /api/dibao/** 完全隔离）。
 */
@RestController
@RequestMapping("/api/dibao-household")
public class DibaoHouseholdController {

    @Autowired
    private DibaoHouseholdService service;

    @Autowired
    private DibaoElectricMapper electricMapper;

    // ========== 户级列表（新首页） ==========

    /**
     * GET /api/dibao-household/list
     * 参数：keyword(户主名/证号/证号), status(状态), page, size
     */
    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> r = new HashMap<>();
        try {
            Map<String, Object> data = service.listPaged(keyword, status, page, size);
            r.put("success", true);
            r.put("data", data);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 一户完整信息（详情页） ==========

    /**
     * GET /api/dibao-household/{headIdCard}
     * 返回：{ household, members[], dependents[], electric }
     */
    @GetMapping("/{headIdCard}")
    public ResponseEntity<Map<String, Object>> getFull(@PathVariable String headIdCard) {
        Map<String, Object> r = new HashMap<>();
        try {
            Map<String, Object> data = service.getFullHousehold(headIdCard);
            if (data == null) {
                r.put("success", false);
                r.put("message", "未找到该低保户");
            } else {
                r.put("success", true);
                r.put("data", data);
            }
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 户级保存/更新 ==========

    /**
     * POST /api/dibao-household
     * body: DibaoHousehold JSON（householdId 有值则更新）
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> save(@RequestBody DibaoHousehold h) {
        Map<String, Object> r = new HashMap<>();
        try {
            // 新建时必须带 headIdCard（关联键）
            if (h.getHouseholdId() == null && h.getHeadIdCard() == null) {
                r.put("success", false);
                r.put("message", "缺少户主身份证号 headIdCard");
                return ResponseEntity.ok(r);
            }
            DibaoHousehold saved = service.saveHousehold(h);
            r.put("success", true);
            r.put("data", saved);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /**
     * POST /api/dibao-household/batch-create
     * body: { household: {...}, members: [{idCard, relationToHead, ...}, ...] }
     * 一个事务：先建 household，再批量 INSERT dibao_info
     */
    @PostMapping("/batch-create")
    public ResponseEntity<Map<String, Object>> batchCreate(@RequestBody Map<String, Object> body) {
        Map<String, Object> r = new HashMap<>();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> hMap = (Map<String, Object>) body.get("household");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> mList = (List<Map<String, Object>>) body.get("members");

            if (hMap == null) { r.put("success", false); r.put("message", "缺少户级信息"); return ResponseEntity.ok(r); }
            String headIdCard = (String) hMap.get("headIdCard");
            if (headIdCard == null) { r.put("success", false); r.put("message", "缺少户主身份证"); return ResponseEntity.ok(r); }

            DibaoHousehold saved = service.batchCreate(hMap, mList);
            r.put("success", true);
            Map<String, Object> d = new HashMap<>();
            d.put("householdId", saved.getHouseholdId());
            d.put("headIdCard", saved.getHeadIdCard());
            d.put("headName", saved.getHeadName());
            d.put("memberCount", mList == null ? 0 : mList.size());
            r.put("data", d);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 导出 Excel ==========

    /**
     * GET /api/dibao-household/export
     * 参数：keyword, status（跟 list 一样，全量不分页）
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {

        List<DibaoHousehold> data = service.listAllForExport(keyword, status);
        DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        // 🆕 批量查电费号，组装 Map<householdId, DibaoElectric>，避免 N+1
        Set<Long> hidSet = new HashSet<>();
        for (DibaoHousehold h : data) if (h.getHouseholdId() != null) hidSet.add(h.getHouseholdId());
        Map<Long, DibaoElectric> elecMap = new HashMap<>();
        if (!hidSet.isEmpty()) {
            List<DibaoElectric> eles = electricMapper.findByHouseholdIds(new ArrayList<>(hidSet));
            for (DibaoElectric e : eles) elecMap.put(e.getHouseholdId(), e);
        }

        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("低保户信息");

            // 表头样式
            CellStyle hdr = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hdr.setFont(hf);
            hdr.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            hdr.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hdr.setAlignment(HorizontalAlignment.CENTER);

            String[] headers = {
                "序号", "户主姓名", "身份证号", "组别", "证号",
                "类别", "类型", "状态", "审批日期", "停保日期",
                "家庭人口", "在保人数", "月金额合计", "月标准金额",
                "发放方式", "开户银行", "银行账号", "住址",
                "帮扶责任人", "联系电话", "管理部门", "申请理由",
                "电费户主", "电费户号", "电费备注",
                "备注"
            };
            Row hr = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell c = hr.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(hdr);
            }

            // 数据行
            for (int i = 0; i < data.size(); i++) {
                DibaoHousehold h = data.get(i);
                Row r = sheet.createRow(i + 1);
                int c = 0;
                r.createCell(c++).setCellValue(i + 1);
                r.createCell(c++).setCellValue(h.getHeadName() != null ? h.getHeadName() : "");
                r.createCell(c++).setCellValue(h.getHeadIdCard() != null ? h.getHeadIdCard() : "");
                r.createCell(c++).setCellValue(h.getGroupName() != null ? h.getGroupName() : "");
                r.createCell(c++).setCellValue(h.getDibaoNo() != null ? h.getDibaoNo() : "");
                r.createCell(c++).setCellValue(h.getDibaoType() != null ? h.getDibaoType() : "");
                r.createCell(c++).setCellValue(h.getDibaoCategory() != null ? h.getDibaoCategory() : "");
                r.createCell(c++).setCellValue(h.getDibaoStatus() != null ? h.getDibaoStatus() : "");
                r.createCell(c++).setCellValue(h.getApprovalDate() != null ? h.getApprovalDate().format(df) : "");
                r.createCell(c++).setCellValue(h.getEndDate() != null ? h.getEndDate().format(df) : "");
                r.createCell(c++).setCellValue(h.getHouseholdSize() != null ? h.getHouseholdSize() : 0);
                r.createCell(c++).setCellValue(h.getActiveMemberCount() != null ? h.getActiveMemberCount() : 0);
                r.createCell(c++).setCellValue(h.getMemberTotalAmount() != null ? h.getMemberTotalAmount().doubleValue() : 0);
                r.createCell(c++).setCellValue(h.getMonthlyAmount() != null ? h.getMonthlyAmount().doubleValue() : 0);
                r.createCell(c++).setCellValue(h.getPaymentMethod() != null ? h.getPaymentMethod() : "");
                r.createCell(c++).setCellValue(h.getBankName() != null ? h.getBankName() : "");
                r.createCell(c++).setCellValue(h.getBankAccount() != null ? h.getBankAccount() : "");
                r.createCell(c++).setCellValue(h.getAddress() != null ? h.getAddress() : "");
                r.createCell(c++).setCellValue(h.getWorkerName() != null ? h.getWorkerName() : "");
                r.createCell(c++).setCellValue(h.getWorkerPhone() != null ? h.getWorkerPhone() : "");
                r.createCell(c++).setCellValue(h.getManageDept() != null ? h.getManageDept() : "");
                r.createCell(c++).setCellValue(h.getApplyReason() != null ? h.getApplyReason() : "");
                // 🆕 电费号（从 map 取）
                DibaoElectric elec = elecMap.get(h.getHouseholdId());
                r.createCell(c++).setCellValue(elec != null && elec.getOwnerName() != null ? elec.getOwnerName() : "");
                r.createCell(c++).setCellValue(elec != null && elec.getElectricNo() != null ? elec.getElectricNo() : "");
                r.createCell(c++).setCellValue(elec != null && elec.getRemark() != null ? elec.getRemark() : "");
                r.createCell(c).setCellValue(h.getRemark() != null ? h.getRemark() : "");
            }

            // 列宽自适应
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            // 身份证号和地址放宽一点
            sheet.setColumnWidth(2, 18 * 256);   // 身份证号
            sheet.setColumnWidth(17, 30 * 256);  // 住址
            sheet.setColumnWidth(21, 25 * 256);  // 申请理由
            sheet.setColumnWidth(23, 18 * 256);  // 电费户号

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            wb.write(bos);
            bos.close();

            String filename = URLEncoder.encode("低保户信息_" + java.time.LocalDate.now().format(df) + ".xlsx", StandardCharsets.UTF_8);
            HttpHeaders h2 = new HttpHeaders();
            h2.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h2.setContentDispositionFormData("attachment", filename);
            h2.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(bos.toByteArray(), h2, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @DeleteMapping("/{householdId}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long householdId) {
        Map<String, Object> r = new HashMap<>();
        try {
            boolean ok = service.deleteHousehold(householdId);
            r.put("success", ok);
            if (!ok) r.put("message", "删除失败：户不存在");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 抚养人 CRUD ==========

    /** POST /api/dibao-household/{householdId}/dependent */
    @PostMapping("/{householdId}/dependent")
    public ResponseEntity<Map<String, Object>> addDependent(
            @PathVariable Long householdId,
            @RequestBody DibaoDependent d) {
        Map<String, Object> r = new HashMap<>();
        try {
            DibaoDependent saved = service.addDependent(householdId, d);
            r.put("success", true);
            r.put("data", saved);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /** PUT /api/dibao-household/dependent/{id} */
    @PutMapping("/dependent/{id}")
    public ResponseEntity<Map<String, Object>> updateDependent(
            @PathVariable Long id,
            @RequestBody DibaoDependent d) {
        d.setId(id);
        Map<String, Object> r = new HashMap<>();
        try {
            DibaoDependent saved = service.updateDependent(d);
            r.put("success", true);
            r.put("data", saved);
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /** DELETE /api/dibao-household/dependent/{id} */
    @DeleteMapping("/dependent/{id}")
    public ResponseEntity<Map<String, Object>> deleteDependent(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        try {
            boolean ok = service.deleteDependent(id);
            r.put("success", ok);
            if (!ok) r.put("message", "删除失败");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 电费号 upsert ==========

    /** POST /api/dibao-household/{householdId}/electric（存在则更新，不存在则新增） */
    @PostMapping("/{householdId}/electric")
    public ResponseEntity<Map<String, Object>> saveElectric(
            @PathVariable Long householdId,
            @RequestBody DibaoElectric e) {
        Map<String, Object> r = new HashMap<>();
        try {
            DibaoElectric saved = service.saveElectric(householdId, e);
            r.put("success", true);
            r.put("data", saved);
        } catch (Exception ex) {
            ex.printStackTrace();
            r.put("success", false);
            r.put("message", ex.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @DeleteMapping("/electric/{id}")
    public ResponseEntity<Map<String, Object>> deleteElectric(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        try {
            boolean ok = service.deleteElectric(id);
            r.put("success", ok);
            if (!ok) r.put("message", "删除失败");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }
}