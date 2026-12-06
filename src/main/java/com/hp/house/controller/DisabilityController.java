package com.hp.house.controller;

import com.hp.house.entity.DisabilityInfo;
import com.hp.house.service.DisabilityInfoService;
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
@RequestMapping("/api/disability")
public class DisabilityController {

    @Autowired
    private DisabilityInfoService disabilityInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(disabilityInfoService.paged(null, null, null, null, null, null, null, page, size));
        } catch (Exception e) {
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
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(disabilityInfoService.paged(keyword, category, level, status, group, sortField, sortOrder, page, size));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> getByIdCard(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            DisabilityInfo data = disabilityInfoService.findByIdCard(idCard);
            response.put("success", true);
            response.put("data", data);
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody DisabilityInfo d) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = disabilityInfoService.insert(d);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功，已联动重残标签" : "新增失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String idCard, @RequestBody DisabilityInfo d) {
        Map<String, Object> response = new HashMap<>();
        try {
            d.setIdCard(idCard);
            int result = disabilityInfoService.update(d);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功，已联动重残标签" : "更新失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = disabilityInfoService.deleteByIdCard(idCard);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功" : "删除失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<Map<String, Object>> changes = disabilityInfoService.recalcRoles();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("message", changes.isEmpty()
                    ? "✅ 重残标签已与持证名单完全一致" : "共调整 " + changes.size() + " 位居民的重残标签");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 导入/导出/模板列顺序（序号/姓名仅展示，导入按表头名忽略） ==========
    private static final String[] DISABILITY_HEADERS = {
        "序号", "身份证号", "姓名", "残疾证号", "残疾类别", "残疾等级",
        "发证日期", "有效期止", "持证状态", "备注"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {
        List<DisabilityInfo> data = disabilityInfoService.search(keyword, category, level, status, group);
        return buildExcel(data, "持证残疾人名单", false);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        DisabilityInfo demo = new DisabilityInfo();
        demo.setIdCard("110101199001011234");
        demo.setHouseholdName("张三");
        demo.setDisabilityNo("11010119900101123441");
        demo.setDisabilityCategory("肢体");
        demo.setDisabilityLevel("二级");
        demo.setCertificateDate(java.time.LocalDate.of(2020, 5, 1));
        demo.setValidityEnd(java.time.LocalDate.of(2030, 5, 1));
        demo.setCertifyStatus("持证");
        demo.setRemark("示例");
        List<DisabilityInfo> list = new ArrayList<>();
        list.add(demo);
        return buildExcel(list, "持证残疾人导入模板", true);
    }

    private ResponseEntity<byte[]> buildExcel(List<DisabilityInfo> data, String sheetName, boolean isTemplate) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < DISABILITY_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(DISABILITY_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (int i = 0; i < data.size(); i++) {
                DisabilityInfo d = data.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(d.getIdCard()));
                row.createCell(2).setCellValue(nvl(d.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(d.getDisabilityNo()));
                row.createCell(4).setCellValue(nvl(d.getDisabilityCategory()));
                row.createCell(5).setCellValue(nvl(d.getDisabilityLevel()));
                row.createCell(6).setCellValue(d.getCertificateDate() != null ? d.getCertificateDate().toString() : "");
                row.createCell(7).setCellValue(d.getValidityEnd() != null ? d.getValidityEnd().toString() : "");
                row.createCell(8).setCellValue(nvl(d.getCertifyStatus()));
                row.createCell(9).setCellValue(nvl(d.getRemark()));
            }

            for (int i = 0; i < DISABILITY_HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            String fileName = isTemplate ? "持证残疾人导入模板.xlsx" : "持证残疾人名单.xlsx";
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
            Map<String, Object> stat = disabilityInfoService.importFromExcel(file);
            response.put("success", true);
            response.putAll(stat);
            response.put("message", "读取 " + stat.get("total") + " 行：新增 " + stat.get("inserted")
                    + "，跳过 " + stat.get("skipped") + "，失败 " + stat.get("failed"));
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    private static String nvl(String s) { return s != null ? s : ""; }
}