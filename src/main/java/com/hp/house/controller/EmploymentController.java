package com.hp.house.controller;

import com.hp.house.entity.EmploymentInfo;
import com.hp.house.service.EmploymentAnalysisService;
import com.hp.house.service.EmploymentInfoService;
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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employment")
public class EmploymentController {

    @Autowired
    private EmploymentInfoService employmentInfoService;

    @Autowired
    private EmploymentAnalysisService employmentAnalysisService;

    /** 就业分析总览：地域层级（县内/市内县外/市外省内/省外）+ 方式/行业/收入/组别/年龄交叉 */
    @GetMapping("/analysis")
    public ResponseEntity<Map<String, Object>> analysis(@RequestParam(required = false) String group) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.put("data", employmentAnalysisService.analyze(group));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "统计失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /** 分析页的明细穿透：area 传地域档位（可空=全部已就业），sub 传省名或市名 */
    @GetMapping("/analysis/people")
    public ResponseEntity<Map<String, Object>> analysisPeople(
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sub,
            @RequestParam(required = false) Integer limit) {
        Map<String, Object> response = new HashMap<>();
        try {
            List<Map<String, Object>> list = employmentAnalysisService.people(area, group, sub, limit);
            response.put("success", true);
            response.put("data", list);
            response.put("total", list.size());
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ==================== 分析结果导出 ====================

    private static final String[] ANALYSIS_AREA_HEADERS =
        { "地域分档", "人数", "占已就业(%)", "人均月收入", "主要流向" };
    private static final int[] ANALYSIS_AREA_WIDTHS = { 18, 10, 14, 14, 44 };

    /**
     * 分析页导出：汇总口径 + 各维度分布 + 全量人员明细，共 10 个 sheet。
     * 表头、sheet 名、文件名一律写在这里（源文件 UTF-8），不能挪进 .properties ——
     * 那边按 ISO-8859-1 解码，中文会变乱码。
     */
    @GetMapping("/analysis/export")
    public ResponseEntity<byte[]> exportAnalysis(@RequestParam(required = false) String group) {
        try {
            Map<String, Object> data = employmentAnalysisService.analyze(group);
            List<Map<String, Object>> persons = employmentAnalysisService.people(null, group, null, 5000);

            Map<String, Object> ov = asMap(data.get("overview"));
            Map<String, Object> bl = asMap(data.get("baseline"));
            Map<String, Object> gv = asMap(data.get("governance"));

            try (Workbook wb = new XSSFWorkbook()) {
                CellStyle hs = headerStyleOnce(wb);

                List<Object[]> summary = new ArrayList<>();
                summary.add(new Object[]{"统计口径", "县内 / 市内县外 / 市外省内 / 省外，依据就业地点的行政区划层级判定"});
                summary.add(new Object[]{"本县基准", text(bl.get("label")) + "（" + baselineSource(text(bl.get("source"))) + "）"});
                summary.add(new Object[]{"在册劳动力", number(ov.get("total"))});
                summary.add(new Object[]{"已就业", number(ov.get("employed"))});
                summary.add(new Object[]{"未就业", number(ov.get("unemployed"))});
                summary.add(new Object[]{"县内就业", number(ov.get("inCounty"))});
                summary.add(new Object[]{"跨县外出", number(ov.get("outOfCounty"))});
                summary.add(new Object[]{"外出率(%)", number(ov.get("outRatio"))});
                summary.add(new Object[]{"人均月收入", number(ov.get("avgIncome"))});
                summary.add(new Object[]{"已缴社保", number(ov.get("socialYes"))});
                summary.add(new Object[]{"未缴社保", number(ov.get("socialNo"))});
                summary.add(new Object[]{"未填就业地点", number(gv.get("emptyRegion"))});
                summary.add(new Object[]{"地点无法识别", number(gv.get("unknownRegion"))});
                summary.add(new Object[]{"说明", "「未填」与「无法识别」两类不计入任何地域档位，也不计入外出率"});
                writeSheet(wb, hs, "汇总", new String[]{"指标", "数值"}, summary, new int[]{22, 62});

                List<Object[]> areaRows = new ArrayList<>();
                for (Map<String, Object> a : asList(data.get("areaDist"))) {
                    areaRows.add(new Object[]{text(a.get("label")), number(a.get("count")),
                            number(a.get("pct")), number(a.get("avgIncome")), joinTop(a.get("top"))});
                }
                writeSheet(wb, hs, "地域分布", ANALYSIS_AREA_HEADERS, areaRows, ANALYSIS_AREA_WIDTHS);

                List<Object[]> crossRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("workTypeCross"))) {
                    crossRows.add(new Object[]{text(r.get("name")), number(r.get("total")), number(r.get("inCounty")),
                            number(r.get("outCounty")), number(r.get("outCity")), number(r.get("outProvince")),
                            number(r.get("pending")), number(r.get("unknown")), number(r.get("outRatio"))});
                }
                writeSheet(wb, hs, "方式×地域",
                        new String[]{"就业方式", "合计", "县内", "市内县外", "市外省内", "省外", "层级待补", "地点待规范", "外出率(%)"},
                        crossRows, new int[]{16, 9, 9, 12, 12, 9, 11, 13, 12});

                List<Object[]> flowRows = new ArrayList<>();
                appendFlow(flowRows, "省外就业", data.get("outProvinceFlow"));
                appendFlow(flowRows, "市外省内", data.get("outCityFlow"));
                appendFlow(flowRows, "市内县外", data.get("countyFlow"));
                writeSheet(wb, hs, "流向明细", new String[]{"地域分档", "目的地", "人数"},
                        flowRows, new int[]{16, 24, 10});

                List<Object[]> indRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("industryTop"))) {
                    indRows.add(new Object[]{text(r.get("name")), number(r.get("count")), number(r.get("pct")), number(r.get("avgIncome"))});
                }
                writeSheet(wb, hs, "行业分布", new String[]{"行业", "人数", "占已就业(%)", "人均月收入"},
                        indRows, new int[]{24, 10, 14, 14});

                List<Object[]> incRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("incomeBuckets"))) {
                    incRows.add(new Object[]{text(r.get("name")), number(r.get("count")), number(r.get("pct"))});
                }
                writeSheet(wb, hs, "收入区间", new String[]{"月收入区间", "人数", "占已就业(%)"},
                        incRows, new int[]{18, 10, 14});

                List<Object[]> ageRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("ageDist"))) {
                    ageRows.add(new Object[]{text(r.get("name")), number(r.get("count")),
                            number(r.get("outOfCounty")), number(r.get("outRatio"))});
                }
                writeSheet(wb, hs, "年龄结构", new String[]{"年龄段", "已就业", "跨县外出", "外出率(%)"},
                        ageRows, new int[]{14, 10, 12, 12});

                List<Object[]> grpRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("groupDist"))) {
                    grpRows.add(new Object[]{text(r.get("name")), number(r.get("employed")), number(r.get("outOfCounty")),
                            number(r.get("outRatio")), number(r.get("pct"))});
                }
                writeSheet(wb, hs, "组别对比", new String[]{"组别", "已就业", "跨县外出", "外出率(%)", "登记率(%)"},
                        grpRows, new int[]{16, 10, 12, 12, 12});

                List<Object[]> whyRows = new ArrayList<>();
                for (Map<String, Object> r : asList(data.get("unemployedReasons"))) {
                    whyRows.add(new Object[]{text(r.get("name")), number(r.get("count")), number(r.get("pct"))});
                }
                writeSheet(wb, hs, "未就业原因", new String[]{"原因", "人数", "占未就业(%)"},
                        whyRows, new int[]{24, 10, 14});

                List<Object[]> pRows = new ArrayList<>();
                int seq = 1;
                for (Map<String, Object> p : persons) {
                    pRows.add(new Object[]{seq++, text(p.get("name")), text(p.get("idCard")), text(p.get("groupName")),
                            text(p.get("householdNo")), text(p.get("workType")), text(p.get("industry")),
                            text(p.get("employer")), text(p.get("region")), text(p.get("areaLabel")),
                            number(p.get("age")), number(p.get("monthlyIncome")),
                            Integer.valueOf(1).equals(p.get("socialSecurity")) ? "是" : "否"});
                }
                writeSheet(wb, hs, "人员明细",
                        new String[]{"序号", "姓名", "身份证号", "组别", "户号", "就业方式", "行业", "工作单位",
                                "就业地点", "地域分档", "年龄", "月收入", "社保"},
                        pRows, new int[]{7, 12, 22, 12, 14, 14, 18, 24, 30, 14, 8, 10, 8});

                ByteArrayOutputStream out = new ByteArrayOutputStream();
                workbookTo(wb, out);

                String fileName = "就业分析" + (group == null || group.trim().isEmpty() ? "" : "_" + group.trim()) + ".xlsx";
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
                h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode(fileName, "UTF-8"));
                h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
                return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static void workbookTo(Workbook wb, ByteArrayOutputStream out) throws IOException {
        wb.write(out);
    }

    /** 表头样式全局建一次：POI 的 CellStyle 总数上限约 4000，逐格新建会直接抛异常 */
    private static CellStyle headerStyleOnce(Workbook wb) {
        CellStyle s = wb.createCellStyle();
        Font f = wb.createFont();
        f.setBold(true);
        s.setFont(f);
        s.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return s;
    }

    /** 列宽走固定值而非 autoSizeColumn：后者要逐列跑 AWT 字体度量，多 sheet 导出会慢到秒级且依赖容器字体 */
    private static void writeSheet(Workbook wb, CellStyle hs, String name,
                                   String[] headers, List<Object[]> rows, int[] widths) {
        Sheet sheet = wb.createSheet(name);
        Row head = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell c = head.createCell(i);
            c.setCellValue(headers[i]);
            c.setCellStyle(hs);
            if (widths != null && i < widths.length) sheet.setColumnWidth(i, widths[i] * 256);
        }
        int idx = 1;
        for (Object[] r : rows) {
            Row row = sheet.createRow(idx++);
            for (int i = 0; i < r.length; i++) {
                Cell cell = row.createCell(i);
                Object v = r[i];
                if (v instanceof Number) cell.setCellValue(((Number) v).doubleValue());
                else cell.setCellValue(v == null ? "" : v.toString());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asList(Object o) {
        return o instanceof List ? (List<Map<String, Object>>) o : new ArrayList<>();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new HashMap<>();
    }

    private static void appendFlow(List<Object[]> sink, String label, Object listObj) {
        for (Map<String, Object> r : asList(listObj)) {
            sink.add(new Object[]{label, text(r.get("name")), number(r.get("count"))});
        }
    }

    private static String joinTop(Object topList) {
        List<Map<String, Object>> list = asList(topList);
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> t : list) {
            if (sb.length() > 0) sb.append("、");
            sb.append(text(t.get("name"))).append('(').append(number(t.get("count"))).append(')');
        }
        return sb.toString();
    }

    private static String baselineSource(String s) {
        if ("config".equals(s)) return "显式配置 house.local-region";
        if ("derived".equals(s)) return "按户籍区划众数自动推导";
        if ("builtin".equals(s)) return "系统内置默认，建议显式配置";
        return "无基准，地域档位全部待规范";
    }

    private static String text(Object v) { return v == null ? "" : v.toString(); }

    private static Object number(Object v) {
        if (v == null) return "";
        if (v instanceof BigDecimal) return ((BigDecimal) v).doubleValue();
        return v;
    }

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(employmentInfoService.paged(null, null, null, null, null, null, page, size));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String workType,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(employmentInfoService.paged(keyword, status, workType, group, sortField, sortOrder, page, size));
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/guard")
    public ResponseEntity<Map<String, Object>> guard(@RequestParam String idCard) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(employmentInfoService.guard(idCard));
        } catch (Exception ex) {
            response.put("success", false);
            response.put("message", "校验失败: " + ex.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody EmploymentInfo e) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = employmentInfoService.insert(e);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功，已联动就业标签" : "新增失败");
        } catch (Exception ex) {
            response.put("success", false);
            response.put("message", "新增失败: " + ex.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable Long id, @RequestBody EmploymentInfo e) {
        Map<String, Object> response = new HashMap<>();
        try {
            e.setId(id);
            int result = employmentInfoService.updateById(e);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功，已联动就业标签" : "更新失败");
        } catch (Exception ex) {
            response.put("success", false);
            response.put("message", "更新失败: " + ex.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/id/{id}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long id) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = employmentInfoService.deleteById(id);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功，已联动就业标签" : "删除失败");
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
            List<Map<String, Object>> changes = employmentInfoService.recalcRoles();
            response.put("success", true);
            response.put("changed", changes.size());
            response.put("changes", changes);
            response.put("message", changes.isEmpty()
                    ? "✅ 就业标签已与就业台账完全一致" : "共调整 " + changes.size() + " 处就业标签");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    // ========== 导入/导出/模板统一列顺序 ==========
    private static final String[] EMPLOYMENT_HEADERS = {
        "序号", "身份证号", "姓名", "就业状态", "未就业原因", "就业方式", "就业区域", "行业", "工作单位", "职业岗位",
        "就业地点", "起始日期", "结束日期", "月收入", "是否缴纳社保", "备注"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String workType,
            @RequestParam(required = false) String group) {
        List<EmploymentInfo> data = employmentInfoService.search(keyword, status, workType, group);
        return buildExcel(data, "就业信息台账", false);
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        EmploymentInfo demo = new EmploymentInfo();
        demo.setIdCard("110101199001011234");
        demo.setHouseholdName("李四");
        demo.setEmploymentStatus("已就业");
        demo.setWorkType("经商个体");
        demo.setWorkArea("外出务工");
        demo.setIndustry("批发零售");
        demo.setEmployer("某某电子厂");
        demo.setOccupation("技术员");
        demo.setRegion("广东省/深圳市/南山区");
        demo.setMonthlyIncome(new BigDecimal("5000"));
        demo.setSocialSecurity(1);
        demo.setRemark("示例");
        List<EmploymentInfo> list = new ArrayList<>();
        list.add(demo);
        return buildExcel(list, "就业信息导入模板", true);
    }

    private ResponseEntity<byte[]> buildExcel(List<EmploymentInfo> data, String sheetName, boolean isTemplate) {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EMPLOYMENT_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(EMPLOYMENT_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (int i = 0; i < data.size(); i++) {
                EmploymentInfo e = data.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(nvl(e.getIdCard()));
                row.createCell(2).setCellValue(nvl(e.getHouseholdName()));
                row.createCell(3).setCellValue(nvl(e.getEmploymentStatus()));
                row.createCell(4).setCellValue(nvl(e.getUnemployedReason()));
                row.createCell(5).setCellValue(nvl(e.getWorkType()));
                row.createCell(6).setCellValue(nvl(e.getWorkArea()));
                row.createCell(7).setCellValue(nvl(e.getIndustry()));
                row.createCell(8).setCellValue(nvl(e.getEmployer()));
                row.createCell(9).setCellValue(nvl(e.getOccupation()));
                row.createCell(10).setCellValue(nvl(e.getRegion()));
                row.createCell(11).setCellValue(e.getStartDate() != null ? e.getStartDate().toString() : "");
                row.createCell(12).setCellValue(e.getEndDate() != null ? e.getEndDate().toString() : "");
                row.createCell(13).setCellValue(e.getMonthlyIncome() != null ? e.getMonthlyIncome().doubleValue() : 0);
                row.createCell(14).setCellValue(e.getSocialSecurity() != null && e.getSocialSecurity() == 1 ? "是" : "否");
                row.createCell(15).setCellValue(nvl(e.getRemark()));
            }

            for (int i = 0; i < EMPLOYMENT_HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);

            String fileName = isTemplate ? "就业信息导入模板.xlsx" : "就业信息台账.xlsx";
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
            Map<String, Object> r = employmentInfoService.importFromExcel(file);
            int count          = asInt(r.get("count"));
            int deadSkipped    = asInt(r.get("deadSkipped"));
            int ageSkipped     = asInt(r.get("ageSkipped"));
            int studentSkipped = asInt(r.get("studentSkipped"));

            List<String> skipped = new ArrayList<>();
            if (deadSkipped > 0)    skipped.add("死亡人员 " + deadSkipped + " 条");
            if (ageSkipped > 0)     skipped.add("年龄不在 " + r.get("ageRange") + " 岁 " + ageSkipped + " 条");
            if (studentSkipped > 0) skipped.add("在读大学生已就业 " + studentSkipped + " 条");

            StringBuilder msg = new StringBuilder("成功导入 " + count + " 条（已存在者按身份证覆盖更新）");
            if (!skipped.isEmpty()) {
                msg.append("；按规则跳过 ").append(String.join("、", skipped))
                   .append(" —— 这些行未写入台账，需人工核对，不是导入失败");
            }
            response.put("success", true);
            response.put("count", count);
            response.put("deadSkipped", deadSkipped);
            response.put("skipped", skipped);
            response.put("message", msg.toString());
            return ResponseEntity.ok(response);
        } catch (IOException e) {
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    private static String nvl(String s) { return s != null ? s : ""; }

    private static int asInt(Object v) { return v instanceof Number ? ((Number) v).intValue() : 0; }
}
