// 文件: src/main/java/com/hp/house/controller/GaolingController.java
package com.hp.house.controller;

import com.hp.house.entity.GaolingInfo;
import com.hp.house.service.GaolingInfoService;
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
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/gaoling")
public class GaolingController {

    @Autowired
    private GaolingInfoService gaolingInfoService;

    @GetMapping("/financial-accounts")
    public ResponseEntity<java.util.List<com.hp.house.entity.FinancialInfo>> financialAccounts(@RequestParam String idCard) {
        return ResponseEntity.ok(gaolingInfoService.findFinancialAccounts(idCard));
    }

    @GetMapping("/upcoming80")
    public ResponseEntity<Map<String, Object>> upcoming80() {
        Map<String, Object> response = new HashMap<>();
        try {
            response.putAll(gaolingInfoService.upcoming80());
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "加载失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(gaolingInfoService.paged(null, null, null, null, null, null, page, size));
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
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(gaolingInfoService.paged(keyword, category, status, group, sortField, sortOrder, page, size));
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
            GaolingInfo data = gaolingInfoService.findByIdCard(idCard);
            if (data != null) {
                response.put("success", true);
                response.put("data", data);
            } else {
                response.put("success", false);
                response.put("message", "未找到高龄补贴信息");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody GaolingInfo gaolingInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = gaolingInfoService.insert(gaolingInfo);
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
            @RequestBody GaolingInfo gaolingInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            gaolingInfo.setIdCard(idCard);
            int result = gaolingInfoService.update(gaolingInfo);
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
            int result = gaolingInfoService.deleteByIdCard(idCard);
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

    /** 手动同步「高龄补贴」标签：全量对账 gaoling_info ↔ household，返回变更明细 */
    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<Map<String, Object>> changes = gaolingInfoService.recalcRoles();
            // 对账已把年龄档位刷新到位，顺带核对金额是否跟上跨档（不另设按钮，避免每次进页全表扫）
            List<Map<String, Object>> tiers = gaolingInfoService.tierMismatch();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("tierMismatch", tiers);
            String msg = changes.isEmpty()
                    ? "✅ 高龄补贴标签已与台账完全一致，无需调整"
                    : "共调整 " + changes.size() + " 位居民的高龄补贴标签";
            if (!tiers.isEmpty()) msg += "；另发现 " + tiers.size() + " 人月补贴与年龄档位不符";
            response.put("message", msg);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 高龄补贴 导出/导入/模板 统一列顺序（序号仅展示，导入按表头名自动忽略） ==========
    private static final String[] GAOLING_HEADERS = {
        "序号", "身份证号", "姓名", "组别", "性别", "年龄", "年龄类别", "补贴状态", "月补贴",
        "发放周期", "联系电话", "银行账号", "开户银行", "审批日期", "停发日期",
        "健康状况", "居住状况", "家庭住址", "备注"
    };

    /** 与 GAOLING_HEADERS 一一对应的列宽（字符数）。改列顺序必须同时改这个数组。 */
    private static final int[] GAOLING_COL_WIDTHS = {
        6, 20, 12, 12, 8, 8, 12, 10, 10, 10, 14, 20, 16, 14, 14, 12, 12, 24, 30
    };

    /**
     * 导出当前查询结果为 Excel（与列表查询条件一致、不分页）。
     * 用固定列宽而非 autoSizeColumn：无头/大数据量下 autoSize 走 AWT 字体度量又慢又可能 500（与医保导出同做法）。
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {

        List<GaolingInfo> data;
        try {
            data = gaolingInfoService.search(keyword, category, status, group);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("高龄补贴");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < GAOLING_HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(GAOLING_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }

            for (int i = 0; i < data.size(); i++) {
                GaolingInfo g = data.get(i);
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(g.getIdCard()));
                row.createCell(2).setCellValue(nvl(g.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(g.getGroupName()));
                row.createCell(4).setCellValue(sexOf(g.getIdCard()));
                row.createCell(5).setCellValue(g.getAge() == null ? "" : String.valueOf(g.getAge()));
                row.createCell(6).setCellValue(nvl(g.getAgeCategory()));
                row.createCell(7).setCellValue(nvl(g.getGaolingStatus()));
                row.createCell(8).setCellValue(g.getMonthlyAmount() == null ? 0 : g.getMonthlyAmount().doubleValue());
                row.createCell(9).setCellValue(nvl(g.getPaymentCycle()));
                row.createCell(10).setCellValue(nvl(g.getContactPhone()));
                row.createCell(11).setCellValue(nvl(g.getBankAccount()));
                row.createCell(12).setCellValue(nvl(g.getBankName()));
                row.createCell(13).setCellValue(g.getApprovalDate() == null ? "" : g.getApprovalDate().toString());
                row.createCell(14).setCellValue(g.getEndDate() == null ? "" : g.getEndDate().toString());
                row.createCell(15).setCellValue(nvl(g.getHealthStatus()));
                row.createCell(16).setCellValue(nvl(g.getLivingStatus()));
                row.createCell(17).setCellValue(nvl(g.getAddress()));
                row.createCell(18).setCellValue(nvl(g.getRemark()));
            }

            for (int i = 0; i < GAOLING_HEADERS.length; i++) {
                sheet.setColumnWidth(i, GAOLING_COL_WIDTHS[i] * 256);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("高龄补贴.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** 下载导入模板（含示例数据；行数极少，autoSize 无压力） */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("高龄补贴导入模板");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < GAOLING_HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(GAOLING_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }

            Row sample = sheet.createRow(1);
            String[] demo = {"1", "431003194001010011", "张桂芳", "一组", "女", "86", "80-89岁", "正常",
                             "80", "按月", "13800000000", "6222000000000000", "农商银行", "2024-01-01", "",
                             "独居", "自理", "某某村12号", "示例"};
            for (int i = 0; i < demo.length; i++) {
                sample.createCell(i).setCellValue(demo[i]);
            }

            for (int i = 0; i < GAOLING_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("高龄补贴导入模板.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** 从 Excel 导入高龄补贴（表头名匹配、按身份证 upsert、自动补年龄/类别并同步标签） */
    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(@RequestParam("file") MultipartFile file) {
        Map<String, Object> response = new HashMap<>();
        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("message", "文件为空");
            return ResponseEntity.badRequest().body(response);
        }
        try {
            Map<String, Object> stat = gaolingInfoService.importFromExcel(file);
            response.put("success", true);
            response.putAll(stat);
            response.put("message", "读取 " + stat.get("total") + " 行：新增 " + stat.get("inserted")
                    + "，跳过 " + stat.get("skipped") + "，失败 " + stat.get("failed"));
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    private static String nvl(String s) { return s == null ? "" : s; }

    /** 性别不入库（高龄表无该列），导出/模板按身份证第 17/15 位奇偶现算 */
    private static String sexOf(String id) {
        if (id == null) return "";
        String v = id.trim();
        int g;
        try {
            if (v.length() == 18)      g = Character.getNumericValue(v.charAt(16));
            else if (v.length() == 15) g = Character.getNumericValue(v.charAt(14));
            else return "";
        } catch (Exception e) { return ""; }
        return g % 2 == 1 ? "男" : "女";
    }
}