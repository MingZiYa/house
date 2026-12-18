package com.hp.house.controller;

import com.hp.house.entity.ChildInfo;
import com.hp.house.service.ChildInfoService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFColor;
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
@RequestMapping("/api/child")
public class ChildController {

    @Autowired
    private ChildInfoService childInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(childInfoService.paged(null, null, null, null, null, null, page, size));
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
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(childInfoService.paged(keyword, category, status, group, sortField, sortOrder, page, size));
        } catch (Exception e) {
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
            response.putAll(childInfoService.warnings());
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
            response.put("success", true);
            response.put("data", childInfoService.findByIdCard(idCard));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody ChildInfo c) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = childInfoService.insert(c);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功，已联动儿童标签" : "新增失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String idCard, @RequestBody ChildInfo c) {
        Map<String, Object> response = new HashMap<>();
        try {
            c.setIdCard(idCard);
            int result = childInfoService.update(c);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功，已联动儿童标签" : "更新失败");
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
            int result = childInfoService.deleteByIdCard(idCard);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功，已摘除儿童标签" : "删除失败");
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
            List<Map<String, Object>> changes = childInfoService.recalcRoles();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("message", changes.isEmpty()
                    ? "✅ 孤儿/事实无人抚养标签已与儿童台账完全一致" : "共调整 " + changes.size() + " 处儿童身份标签");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 导入/导出/模板统一列顺序（序号/姓名仅展示，导入按表头名自动忽略） ==========
    private static final String[] CHILD_HEADERS = {
        "序号", "身份证号", "姓名", "儿童类别", "父母认定情形", "抚育方式",
        "监护人", "监护人电话", "认定日期", "补贴标准", "发放状态", "退出日期", "就读状态", "备注",
        "本人低保月补", "实际发放/月"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {
        List<ChildInfo> data = childInfoService.search(keyword, category, status, group);
        return buildExcel(data, "困境儿童保障台账", false);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        ChildInfo demo = new ChildInfo();
        demo.setIdCard("110101201501011234");
        demo.setHouseholdName("小明");
        demo.setChildCategory("孤儿");
        demo.setParentsSituation("父母双亡");
        demo.setFosterType("散居");
        demo.setGuardianName("李某某");
        demo.setGuardianPhone("13800000000");
        demo.setApprovalDate(java.time.LocalDate.of(2023, 6, 1));
        demo.setSubsidyStandard(new java.math.BigDecimal("1200"));
        demo.setSubsidyStatus("正常");
        demo.setSchoolStatus("小学");
        demo.setRemark("示例");
        List<ChildInfo> list = new ArrayList<>();
        list.add(demo);
        return buildExcel(list, "困境儿童保障导入模板", true);
    }

    private ResponseEntity<byte[]> buildExcel(List<ChildInfo> data, String sheetName, boolean isTemplate) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);

            // 表头样式：普通列灰色、必填列（身份证号=col1、儿童类别=col3、发放状态=col10）红色
            CellStyle normalHeader = workbook.createCellStyle();
            Font normalFont = workbook.createFont();
            normalFont.setBold(true);
            normalHeader.setFont(normalFont);
            normalHeader.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            normalHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle redHeader = workbook.createCellStyle();
            org.apache.poi.xssf.usermodel.XSSFFont redFont = (org.apache.poi.xssf.usermodel.XSSFFont) workbook.createFont();
            redFont.setBold(true);
            redFont.setColor(new XSSFColor(new byte[]{(byte) 0xFF, 0x00, 0x00}, null));
            redHeader.setFont(redFont);
            ((org.apache.poi.xssf.usermodel.XSSFCellStyle) redHeader).setFillForegroundColor(
                new XSSFColor(new byte[]{(byte) 0xDD, 0x1E, 0x1E}, null));
            redHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 必填列索引：身份证号[1]、儿童类别[3]、发放状态[10]
            int[] requiredCols = {1, 3, 10};

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < CHILD_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(CHILD_HEADERS[i]);
                boolean isReq = false;
                for (int rc : requiredCols) if (rc == i) { isReq = true; break; }
                cell.setCellStyle(isReq ? redHeader : normalHeader);
            }

            int rowIdx = 1;
            for (int i = 0; i < data.size(); i++) {
                ChildInfo c = data.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(c.getIdCard()));
                row.createCell(2).setCellValue(nvl(c.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(c.getChildCategory()));
                row.createCell(4).setCellValue(nvl(c.getParentsSituation()));
                row.createCell(5).setCellValue(nvl(c.getFosterType()));
                row.createCell(6).setCellValue(nvl(c.getGuardianName()));
                row.createCell(7).setCellValue(nvl(c.getGuardianPhone()));
                row.createCell(8).setCellValue(c.getApprovalDate() != null ? c.getApprovalDate().toString() : "");
                row.createCell(9).setCellValue(c.getSubsidyStandard() != null ? c.getSubsidyStandard().doubleValue() : 0);
                row.createCell(10).setCellValue(nvl(c.getSubsidyStatus()));
                row.createCell(11).setCellValue(c.getExitDate() != null ? c.getExitDate().toString() : "");
                row.createCell(12).setCellValue(nvl(c.getSchoolStatus()));
                row.createCell(13).setCellValue(nvl(c.getRemark()));
                row.createCell(14).setCellValue(c.getDibaoMonthly() != null ? c.getDibaoMonthly().doubleValue() : 0);
                row.createCell(15).setCellValue(c.getActualAmount() != null ? c.getActualAmount().doubleValue() : 0);
            }

            for (int i = 0; i < CHILD_HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            String fileName = isTemplate ? "困境儿童保障导入模板.xlsx" : "困境儿童保障台账.xlsx";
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
            Map<String, Object> stat = childInfoService.importFromExcel(file);
            response.put("success", true);
            response.putAll(stat);
            response.put("message", "读取 " + stat.get("total") + " 行：新增 " + stat.get("inserted")
                    + "，覆盖 " + stat.get("updated") + "，跳过 " + stat.get("skipped")
                    + "，失败 " + stat.get("failed"));
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    private static String nvl(String s) { return s != null ? s : ""; }
}