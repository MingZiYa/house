package com.hp.house.controller;

import com.hp.house.entity.StudentInfo;
import com.hp.house.service.StudentInfoService;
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
@RequestMapping("/api/student")
public class StudentController {

    @Autowired
    private StudentInfoService studentInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(studentInfoService.paged(null, null, null, null, null, null, page, size));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String eduLevel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(studentInfoService.paged(keyword, eduLevel, status, group, sortField, sortOrder, page, size));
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
            response.putAll(studentInfoService.warnings());
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/card/{idCard}")
    public ResponseEntity<Map<String, Object>> listByCard(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.put("data", studentInfoService.listByIdCard(idCard));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody StudentInfo s) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = studentInfoService.insert(s);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功，已联动大学生标签" : "新增失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable Long id, @RequestBody StudentInfo s) {
        Map<String, Object> response = new HashMap<>();
        try {
            s.setId(id);
            int result = studentInfoService.updateById(s);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功，已联动大学生标签" : "更新失败");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "更新失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = studentInfoService.deleteById(id);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功，已联动大学生标签" : "删除失败");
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
            List<Map<String, Object>> changes = studentInfoService.recalcRoles();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("message", changes.isEmpty()
                    ? "✅ 大学生标签已与在读台账完全一致" : "共调整 " + changes.size() + " 处大学生标签");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 导入/导出/模板统一列顺序（序号/姓名仅展示，导入按表头名自动忽略） ==========
    private static final String[] STUDENT_HEADERS = {
        "序号", "身份证号", "姓名", "所在地区", "所在学校", "专业", "学历层次", "入学年份", "学制", "在读状态", "毕业年份", "备注"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String eduLevel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {
        List<StudentInfo> data = studentInfoService.search(keyword, eduLevel, status, group);
        return buildExcel(data, "大学生信息台账", false);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        StudentInfo demo = new StudentInfo();
        demo.setIdCard("110101200401011234");
        demo.setHouseholdName("张三");
        demo.setRegion("北京市/市辖区/东城区");
        demo.setSchool("北京大学");
        demo.setMajor("计算机科学与技术");
        demo.setEduLevel("本科");
        demo.setEnrollYear("2023");
        demo.setStudyLength(4);
        demo.setStudyStatus("在读");
        demo.setRemark("示例");
        List<StudentInfo> list = new ArrayList<>();
        list.add(demo);
        return buildExcel(list, "大学生信息导入模板", true);
    }

    private ResponseEntity<byte[]> buildExcel(List<StudentInfo> data, String sheetName, boolean isTemplate) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < STUDENT_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(STUDENT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (int i = 0; i < data.size(); i++) {
                StudentInfo s = data.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(s.getIdCard()));
                row.createCell(2).setCellValue(nvl(s.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(s.getRegion()));
                row.createCell(4).setCellValue(nvl(s.getSchool()));
                row.createCell(5).setCellValue(nvl(s.getMajor()));
                row.createCell(6).setCellValue(nvl(s.getEduLevel()));
                row.createCell(7).setCellValue(nvl(s.getEnrollYear()));
                row.createCell(8).setCellValue(s.getStudyLength() != null ? s.getStudyLength() : 0);
                row.createCell(9).setCellValue(nvl(s.getStudyStatus()));
                row.createCell(10).setCellValue(nvl(s.getGraduateYear()));
                row.createCell(11).setCellValue(nvl(s.getRemark()));
            }

            for (int i = 0; i < STUDENT_HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            String fileName = isTemplate ? "大学生信息导入模板.xlsx" : "大学生信息台账.xlsx";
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
            Map<String, Object> stat = studentInfoService.importFromExcel(file);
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