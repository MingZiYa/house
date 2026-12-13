package com.hp.house.controller;

import com.hp.house.entity.BirthCertificate;
import com.hp.house.mapper.BirthCertificateMapper;
import com.hp.house.service.BirthCertificateService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/birth")
public class BirthCertificateController {

    @Autowired
    private BirthCertificateService birthService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.putAll(birthService.paged(null, null, null, null, null, null, page, size));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.putAll(birthService.paged(keyword, group, year, month, sortField, sortOrder, page, size));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary() {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", birthService.summary());
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getById(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", birthService.findById(id));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody BirthCertificate b) {
        Map<String, Object> r = new HashMap<>();
        try {
            int result = birthService.insert(b);
            r.put("success", result > 0);
            r.put("message", result > 0 ? "新增成功" : "新增失败");
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable Long id, @RequestBody BirthCertificate b) {
        Map<String, Object> r = new HashMap<>();
        try {
            b.setId(id);
            int result = birthService.update(b);
            r.put("success", result > 0);
            r.put("message", result > 0 ? "更新成功" : "更新失败");
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "更新失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        try {
            int result = birthService.deleteById(id);
            r.put("success", result > 0);
            r.put("message", result > 0 ? "删除成功" : "删除失败");
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "删除失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @Autowired
    private BirthCertificateMapper birthMapper;

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) throws Exception {

        List<BirthCertificate> all = birthMapper.findByConditions(keyword, group, year, month);
        if (all == null) all = new ArrayList<>();

        String[] HEADERS = {"姓名", "性别", "出生日期", "出生证号", "出生医院",
                "父亲", "父亲身份证", "母亲", "母亲身份证",
                "组别", "户号", "身份证号", "备注"};

        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("新生儿记录");
            CellStyle headerStyle = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            headerStyle.setFont(hf);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row hrow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell c = hrow.createCell(i);
                c.setCellValue(HEADERS[i]);
                c.setCellStyle(headerStyle);
            }

            DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            int idx = 1;
            for (BirthCertificate b : all) {
                Row row = sheet.createRow(idx++);
                row.createCell(0).setCellValue(b.getChildName() != null ? b.getChildName() : "");
                row.createCell(1).setCellValue(b.getGender() != null ? b.getGender() : "");
                row.createCell(2).setCellValue(b.getBirthDate() != null ? b.getBirthDate().format(df) : "");
                row.createCell(3).setCellValue(b.getBirthNo() != null ? b.getBirthNo() : "");
                row.createCell(4).setCellValue(b.getBirthHospital() != null ? b.getBirthHospital() : "");
                row.createCell(5).setCellValue(b.getFatherName() != null ? b.getFatherName() : "");
                row.createCell(6).setCellValue(b.getFatherIdcard() != null ? b.getFatherIdcard() : "");
                row.createCell(7).setCellValue(b.getMotherName() != null ? b.getMotherName() : "");
                row.createCell(8).setCellValue(b.getMotherIdcard() != null ? b.getMotherIdcard() : "");
                row.createCell(9).setCellValue(b.getGroupName() != null ? b.getGroupName() : "");
                row.createCell(10).setCellValue(b.getHouseholdNo() != null ? b.getHouseholdNo() : "");
                row.createCell(11).setCellValue(b.getIdCard() != null ? b.getIdCard() : "");
                row.createCell(12).setCellValue(b.getRemark() != null ? b.getRemark() : "");
            }
            for (int i = 0; i < HEADERS.length; i++) sheet.autoSizeColumn(i);

            String fname = URLEncoder.encode("新生儿记录.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
            byte[] bytes = new byte[0];
            try (java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream()) {
                wb.write(baos);
                bytes = baos.toByteArray();
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fname)
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }
    }
}