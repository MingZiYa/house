package com.hp.house.controller;

import com.hp.house.entity.MedicalInsurance;
import com.hp.house.service.MedicalInsuranceService;
import com.hp.house.service.WorkerMedicalSyncService;
import com.hp.house.service.MedicalStatisticsService;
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
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 医保信息控制器
 *
 * @author house
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/medical")
public class MedicalController {

    @Autowired
    private MedicalInsuranceService medicalInsuranceService;

    @Autowired
    private WorkerMedicalSyncService workerMedicalSyncService;

    @Autowired
    private MedicalStatisticsService medicalStatisticsService;

    /**
     * 获取所有医保信息（遗留纯 HTML 页 /api/medical/all 在用）
     * latestOnly 默认 false：旧页面没有展开历年的交互，折叠掉就看不见了。
     */
    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false, defaultValue = "false") boolean latestOnly) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(medicalInsuranceService.paged(null, null, null, null, null, latestOnly, null, null, page, size));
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
            @RequestParam(required = false, defaultValue = "true") boolean latestOnly,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(medicalInsuranceService.paged(keyword, year, type, status, group, latestOnly, sortField, sortOrder, page, size));

        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /**
     * 根据身份证号查询医保信息
     */
    @GetMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> getByIdCard(@PathVariable String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            MedicalInsurance data = medicalInsuranceService.findByIdCard(idCard);
            if (data != null) {
                response.put("success", true);
                response.put("data", data);
            } else {
                response.put("success", false);
                response.put("message", "未找到医保信息");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /**
     * 按身份证取该人全部年度医保记录。给医保页「展开历年参保记录」和登记时上年度带入用。
     * 与上面 /{idCard} 的区别：那条是历史遗留的单条语义，这条返回 list，且不碰任何多列模糊匹配。
     */
    @GetMapping("/list/{idCard}")
    public ResponseEntity<Map<String, Object>> listByIdCard(@PathVariable String idCard) {
        Map<String, Object> body = new HashMap<>();
        try {
            body.put("success", true);
            body.put("data", medicalInsuranceService.listRecordsByIdCard(idCard));
        } catch (Exception e) {
            body.put("success", false);
            body.put("message", "查询该人参保记录失败：" + e.getMessage());
        }
        return ResponseEntity.ok(body);
    }

    /** 📅 单年度内缴费分布：/api/medical/trend-series?grain=month|day&year=2026&by=date|fee&type=&group= */
    @GetMapping("/trend-series")
    public ResponseEntity<Map<String, Object>> trendSeries(
            @RequestParam(required = false, defaultValue = "month") String grain,
            @RequestParam(required = false) String year,
            @RequestParam(required = false, defaultValue = "fee") String by,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.put("data", medicalStatisticsService.trendSeries(grain, year, by, type, status, group));
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "分布统计失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 📈 参保趋势：/api/medical/trend?dim=year|payDate&type=居民医保&span=6&group=一组 */
    @GetMapping("/trend")
    public ResponseEntity<Map<String, Object>> trend(
            @RequestParam(required = false, defaultValue = "year") String dim,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) Integer span) {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.put("data", medicalInsuranceService.trend(dim, type, status, group, span));
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "趋势统计失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 某年度参保概览统计：/api/medical/summary?year=2026（缺省=当前业务年度） */
    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(@RequestParam(required = false) String year) {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.put("data", medicalInsuranceService.annualSummary(year));
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "统计失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 参保分析综合接口：/api/medical/analysis?year=2026 */
    @GetMapping("/analysis")
    public ResponseEntity<Map<String, Object>> analysis(@RequestParam(required = false) String year) {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.put("data", medicalInsuranceService.analysis(year));
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "分析失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /**
     * 新增医保信息
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody MedicalInsurance medicalInsurance) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = medicalInsuranceService.insert(medicalInsurance);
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

    /**
     * 更新医保信息（按主键ID，支持一人多条年度记录）
     */
    @PutMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> update(
            @PathVariable Long id,
            @RequestBody MedicalInsurance medicalInsurance) {
        Map<String, Object> response = new HashMap<>();
        try {
            medicalInsurance.setId(id);
            int result = medicalInsuranceService.updateById(medicalInsurance);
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

    /**
     * 删除医保信息（按主键ID，仅删除该年度记录）
     */
    @DeleteMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = medicalInsuranceService.deleteById(id);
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

    /** 🔄 手动同步：根据医保台账全量对账 household.insurance_type */
    @PostMapping("/recompute-insurance-types")
    public ResponseEntity<Map<String, Object>> recomputeInsuranceTypes() {
        Map<String, Object> resp = new HashMap<>();
        try {
            java.util.List<java.util.Map<String, Object>> diffs =
                    medicalInsuranceService.recomputeAllInsuranceTypes();
            resp.put("success", true);
            resp.put("changes", diffs);
            resp.put("message", diffs.isEmpty()
                    ? "所有居民参保类型均与医保台账一致，无需调整"
                    : "共更新 " + diffs.size() + " 位居民的参保类型");
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "同步失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 🔄 批量同步职工医保：按就业台账写当年记录，不修改以前年度、不删记录 */
    @PostMapping("/sync-worker-insurance")
    public ResponseEntity<Map<String, Object>> syncWorkerInsurance() {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.putAll(workerMedicalSyncService.syncWorkerInsuranceFromEmployment());
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "同步失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 🔄 单人同步职工医保：按养老窗口「职工待遇享受医保」标记触发，写/恢复/转换当年职工医保 */
    @PostMapping("/sync-worker-from-pension")
    public ResponseEntity<Map<String, Object>> syncWorkerFromPension(@RequestParam String idCard) {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.putAll(workerMedicalSyncService.syncWorkerMedicalFromPension(idCard));
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "同步失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    /** 🔄 批量同步职工医保（养老口径）：把所有勾选 has_medical=1 的养老人员写入当年职工医保 */
    @PostMapping("/sync-worker-from-pension-batch")
    public ResponseEntity<Map<String, Object>> syncWorkerFromPensionBatch() {
        Map<String, Object> resp = new HashMap<>();
        try {
            resp.put("success", true);
            resp.putAll(workerMedicalSyncService.syncWorkerMedicalFromPensionBatch());
        } catch (Exception e) {
            e.printStackTrace();
            resp.put("success", false);
            resp.put("message", "同步失败: " + e.getMessage());
        }
        return ResponseEntity.ok(resp);
    }

    // ========== 医保导出/导入/模板统一列顺序（序号仅展示，导入时按表头名自动忽略） ==========
    private static final String[] MEDICAL_HEADERS = {
        "序号", "身份证号", "姓名", "参保年度", "参保日期", "医保类型", "参保状态",
        "缴费金额", "已缴费年限", "参保地", "参保单位", "政府补贴金额", "备注"
    };

    /**
     * 导出当前查询结果为 Excel（与列表查询条件一致，不分页）
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String year,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group) {

        List<MedicalInsurance> data;
        try {
            data = medicalInsuranceService.search(keyword, year, type, status, group);
        } catch (Exception e) {
            // 查询异常必须留堆栈：这一行原本在 try 之外，抛出来只剩一个浏览器错误页，服务端什么都不留
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("医保信息");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < MEDICAL_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(MEDICAL_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < data.size(); i++) {
                MedicalInsurance m = data.get(i);
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(m.getIdCard()));
                row.createCell(2).setCellValue(nvl(m.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(m.getInsuranceYear()));
                row.createCell(4).setCellValue(m.getInsuranceDate() != null ? m.getInsuranceDate().toString() : "");
                row.createCell(5).setCellValue(nvl(m.getInsuranceType()));
                row.createCell(6).setCellValue(nvl(m.getInsuranceStatus()));
                row.createCell(7).setCellValue(m.getPaymentAmount() != null ? m.getPaymentAmount().doubleValue() : 0);
                row.createCell(8).setCellValue(m.getPaymentYears() != null ? m.getPaymentYears() : 0);
                row.createCell(9).setCellValue(nvl(m.getInsuranceAddress()));
                row.createCell(10).setCellValue(nvl(m.getInsuranceCompany()));
                row.createCell(11).setCellValue(m.getSubsidyAmount() != null ? m.getSubsidyAmount().doubleValue() : 0);
                row.createCell(12).setCellValue(nvl(m.getRemark()));
            }

            for (int i = 0; i < MEDICAL_HEADERS.length; i++) {
                // 不用 autoSizeColumn：它按「列 × 行」逐个调 AWT 字体度量，几千行要十几秒，
                // 而且在无字体/无头环境下抛的是运行时异常，本方法的 catch(IOException) 接不住 → 500。
                // 单位是 1/256 个字符宽，身份证 18 位、参保地与备注留宽一些。
                sheet.setColumnWidth(i, MEDICAL_COL_WIDTHS[i] * 256);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("医保信息.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** 与 MEDICAL_HEADERS 一一对应的列宽（字符数）。改列顺序必须同时改这个数组。 */
    private static final int[] MEDICAL_COL_WIDTHS = {
        6, 20, 12, 12, 14, 12, 12, 12, 12, 22, 24, 14, 30
    };

    /**
     * 下载导入模板（含示例数据）
     */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("医保导入模板");

            // 普通表头：浅蓝背景 + 加粗黑字
            org.apache.poi.xssf.usermodel.XSSFCellStyle headerStyle = (org.apache.poi.xssf.usermodel.XSSFCellStyle) workbook.createCellStyle();
            org.apache.poi.xssf.usermodel.XSSFFont headerFont = (org.apache.poi.xssf.usermodel.XSSFFont) workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(new byte[]{(byte)0xBD, (byte)0xE7, (byte)0xFD}, null));
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 必填字段表头：红色背景 + 加粗黑字（醒目提醒）
            org.apache.poi.xssf.usermodel.XSSFCellStyle redHeaderStyle = (org.apache.poi.xssf.usermodel.XSSFCellStyle) workbook.createCellStyle();
            org.apache.poi.xssf.usermodel.XSSFFont redFont = (org.apache.poi.xssf.usermodel.XSSFFont) workbook.createFont();
            redFont.setBold(true);
            redHeaderStyle.setFont(redFont);
            redHeaderStyle.setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(new byte[]{(byte)0xFF, 0x00, 0x00}, null));
            redHeaderStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 必填列的 index：身份证号=1, 参保日期=4, 缴费金额=7
            Set<Integer> requiredCols = Set.of(1, 4, 7);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < MEDICAL_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(MEDICAL_HEADERS[i]);
                cell.setCellStyle(requiredCols.contains(i) ? redHeaderStyle : headerStyle);
            }

            Row sample = sheet.createRow(1);
            String[] demo = {"1", "110101199001011234", "张三", "2026", "2026-01-01", "职工医保", "正常参保",
                             "380", "20", "北京市", "某某单位", "1200", "示例"};
            for (int i = 0; i < demo.length; i++) {
                sample.createCell(i).setCellValue(demo[i]);
            }

            for (int i = 0; i < MEDICAL_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("医保导入模板.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 从 Excel 导入医保数据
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
            Map<String, Object> stat = medicalInsuranceService.importFromExcel(file);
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