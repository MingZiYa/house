// 文件: src/main/java/com/hp/house/controller/TekunController.java
package com.hp.house.controller;

import com.hp.house.entity.TekunInfo;
import com.hp.house.service.TekunInfoService;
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
import java.time.YearMonth;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tekun")
public class TekunController {

    @Autowired
    private TekunInfoService tekunInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(tekunInfoService.paged(null, null, null, null, null, null, null, page, size));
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
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String careLevel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(tekunInfoService.paged(keyword, type, careLevel, status, group, sortField, sortOrder, page, size));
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
            TekunInfo data = tekunInfoService.findByIdCard(idCard);
            if (data != null) {
                response.put("success", true);
                response.put("data", data);
            } else {
                response.put("success", false);
                response.put("message", "未找到特困信息");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody TekunInfo tekunInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = tekunInfoService.insert(tekunInfo);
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
            @RequestBody TekunInfo tekunInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            tekunInfo.setIdCard(idCard);
            int result = tekunInfoService.update(tekunInfo);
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
            int result = tekunInfoService.deleteByIdCard(idCard);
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

    // ========== 特困导出/导入/模板统一列顺序（序号仅展示，导入时按表头名自动忽略） ==========
    private static final String[] TEKUN_HEADERS = {
        "序号", "身份证号", "姓名", "联系电话", "特困类别", "护理等级", "特困状态",
        "审批日期", "停保日期", "月供养金", "月护理补贴", "年供养总额",
        "发放方式", "银行账号", "开户银行", "监护人姓名", "监护人电话", "与监护人关系", "家庭住址", "备注"
    };

    /**
     * 导出当前查询结果（与列表查询条件一致，不分页）
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String careLevel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {

        List<TekunInfo> data = tekunInfoService.search(keyword, type, careLevel, status, group);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("特困信息");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < TEKUN_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(TEKUN_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < data.size(); i++) {
                TekunInfo t = data.get(i);
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(t.getIdCard()));
                row.createCell(2).setCellValue(nvl(t.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(t.getContactPhone()));
                row.createCell(4).setCellValue(nvl(t.getTekunType()));
                row.createCell(5).setCellValue(nvl(t.getCareLevel()));
                row.createCell(6).setCellValue(nvl(t.getTekunStatus()));
                row.createCell(7).setCellValue(t.getApprovalDate() != null ? YearMonth.from(t.getApprovalDate()).toString() : "");
                row.createCell(8).setCellValue(t.getEndDate() != null ? t.getEndDate().toString() : "");
                row.createCell(9).setCellValue(t.getMonthlyAmount() != null ? t.getMonthlyAmount().doubleValue() : 0);
                row.createCell(10).setCellValue(t.getCareAmount() != null ? t.getCareAmount().doubleValue() : 0);
                row.createCell(11).setCellValue(t.getAnnualTotal() != null ? t.getAnnualTotal().doubleValue() : 0);
                row.createCell(12).setCellValue(nvl(t.getPaymentMethod()));
                row.createCell(13).setCellValue(nvl(t.getBankAccount()));
                row.createCell(14).setCellValue(nvl(t.getBankName()));
                row.createCell(15).setCellValue(nvl(t.getGuardianName()));
                row.createCell(16).setCellValue(nvl(t.getGuardianPhone()));
                row.createCell(17).setCellValue(nvl(t.getGuardianRelation()));
                row.createCell(18).setCellValue(nvl(t.getAddress()));
                row.createCell(19).setCellValue(nvl(t.getRemark()));
            }

            for (int i = 0; i < TEKUN_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("特困信息.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 下载导入模板（含示例数据）
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("特困导入模板");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < TEKUN_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(TEKUN_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            Row sample = sheet.createRow(1);
            String[] demo = {"1", "110101199001011234", "张三", "13800000000", "特困集中供养", "全护理", "正常",
                             "2026-01", "2026-12-31", "800", "300", "9600", "银行代发",
                             "6222000000000000", "农商银行", "李四", "13900000000", "子女", "某某村12号", "示例"};
            for (int i = 0; i < demo.length; i++) {
                sample.createCell(i).setCellValue(demo[i]);
            }

            for (int i = 0; i < TEKUN_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("特困导入模板.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 从 Excel 导入特困数据
     */
    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(@RequestParam("file") MultipartFile file) {
        Map<String, Object> response = new HashMap<>();
        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("message", "文件为空");
            return ResponseEntity.badRequest().body(response);
        }
        try {
            Map<String, Object> stat = tekunInfoService.importFromExcel(file);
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

    /** 手动同步「特困」标签：全量对账 tekun_info ↔ household，返回变更明细 */
    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> r = new HashMap<>();
        try {
            List<Map<String, Object>> changes = tekunInfoService.recalcRoles();
            r.put("success", true);
            r.put("changed", changes.size());
            r.put("changes", changes);
            r.put("message", changes.isEmpty() ? "✅ 特困标签已与台账完全一致，无需调整"
                                                : "共调整 " + changes.size() + " 位居民的特困标签");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    private static String nvl(String s) { return s != null ? s : ""; }
}