package com.hp.house.controller;

import com.hp.house.entity.SubsidyInfo;
import com.hp.house.service.SubsidyInfoService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/subsidy")
public class SubsidyController {

    @Autowired
    private SubsidyInfoService subsidyInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(subsidyInfoService.paged(null, null, null, null, null, null, null, page, size));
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
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(subsidyInfoService.paged(keyword, category, level, group, kind, sortField, sortOrder, page, size));
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/warnings")
    public ResponseEntity<Map<String, Object>> warnings() {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(subsidyInfoService.warnings());
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody SubsidyInfo subsidyInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = subsidyInfoService.insert(subsidyInfo);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功，已联动居民补贴标签" : "新增失败");
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String idCard, @RequestBody SubsidyInfo subsidyInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            subsidyInfo.setIdCard(idCard);
            int result = subsidyInfoService.update(subsidyInfo);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功，已联动居民补贴标签" : "更新失败");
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
            int result = subsidyInfoService.deleteByIdCard(idCard);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功，已摘除居民补贴标签" : "删除失败");
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<Map<String, Object>> changes = subsidyInfoService.recalcRoles();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("message", changes.isEmpty()
                    ? "✅ 生活/护理补贴标签已与台账完全一致" : "共调整 " + changes.size() + " 处补贴标签");
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 导入/导出/模板统一列顺序（序号/姓名仅展示，导入按表头名自动忽略） ==========
    private static final String[] SUBSIDY_HEADERS = {
        "序号", "身份证号", "姓名", "残疾证号", "残疾类别", "残疾等级",
        "生活补贴标准", "生活补贴状态", "生活补贴审批日期", "生活补贴停发日期",
        "护理补贴标准", "护理补贴状态", "护理补贴审批日期", "护理补贴停发日期",
        "银行账号", "开户银行", "发放周期", "备注"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String kind) {
        List<SubsidyInfo> data = subsidyInfoService.search(keyword, category, level, group, kind);
        return buildExcel(data, "两项补贴", false);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        SubsidyInfo demo = new SubsidyInfo();
        demo.setIdCard("110101199001011234");
        demo.setHouseholdName("张三");
        demo.setDisabilityNo("110101199001011234");
        demo.setDisabilityCategory("肢体");
        demo.setDisabilityLevel("一级");
        demo.setLivingAmount(new java.math.BigDecimal("100"));
        demo.setLivingStatus("正常");
        demo.setLivingApprovalDate(java.time.LocalDate.of(2025, 1, 1));
        demo.setNursingAmount(new java.math.BigDecimal("120"));
        demo.setNursingStatus("正常");
        demo.setNursingApprovalDate(java.time.LocalDate.of(2025, 3, 1));
        demo.setPaymentCycle("按月");
        demo.setBankAccount("6222020000000000");
        demo.setBankName("农信社");
        demo.setRemark("示例");
        List<SubsidyInfo> list = new ArrayList<>();
        list.add(demo);
        return buildExcel(list, "两项补贴导入模板", true);
    }

    private ResponseEntity<byte[]> buildExcel(List<SubsidyInfo> data, String sheetName, boolean isTemplate) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < SUBSIDY_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(SUBSIDY_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (int i = 0; i < data.size(); i++) {
                SubsidyInfo s = data.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(s.getIdCard()));
                row.createCell(2).setCellValue(nvl(s.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(s.getDisabilityNo()));
                row.createCell(4).setCellValue(nvl(s.getDisabilityCategory()));
                row.createCell(5).setCellValue(nvl(s.getDisabilityLevel()));
                row.createCell(6).setCellValue(s.getLivingAmount() != null ? s.getLivingAmount().doubleValue() : 0);
                row.createCell(7).setCellValue(nvl(s.getLivingStatus()));
                row.createCell(8).setCellValue(s.getLivingApprovalDate() != null ? s.getLivingApprovalDate().toString() : "");
                row.createCell(9).setCellValue(s.getLivingEndDate() != null ? s.getLivingEndDate().toString() : "");
                row.createCell(10).setCellValue(s.getNursingAmount() != null ? s.getNursingAmount().doubleValue() : 0);
                row.createCell(11).setCellValue(nvl(s.getNursingStatus()));
                row.createCell(12).setCellValue(s.getNursingApprovalDate() != null ? s.getNursingApprovalDate().toString() : "");
                row.createCell(13).setCellValue(s.getNursingEndDate() != null ? s.getNursingEndDate().toString() : "");
                row.createCell(14).setCellValue(nvl(s.getBankAccount()));
                row.createCell(15).setCellValue(nvl(s.getBankName()));
                row.createCell(16).setCellValue(nvl(s.getPaymentCycle()));
                row.createCell(17).setCellValue(nvl(s.getRemark()));
            }

            for (int i = 0; i < SUBSIDY_HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            String fileName = isTemplate ? "两项补贴导入模板.xlsx" : "两项补贴.xlsx";
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode(fileName, "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(@RequestParam("file") MultipartFile file) {
        Map<String, Object> response = new HashMap<>();
        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("message", "文件为空");
            return ResponseEntity.badRequest().body(response);
        }
        try {
            int count = subsidyInfoService.importFromExcel(file);
            response.put("success", true);
            response.put("count", count);
            response.put("message", "成功导入 " + count + " 条（身份证已存在或异常行已跳过）");
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    private static String nvl(String s) { return s != null ? s : ""; }
}
