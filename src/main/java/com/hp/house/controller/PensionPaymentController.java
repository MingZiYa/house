package com.hp.house.controller;

import com.hp.house.entity.PensionPayment;
import com.hp.house.service.PensionPaymentService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/payment")
public class PensionPaymentController {

    @Autowired
    private PensionPaymentService service;

    /** 下拉：缴费性质 */
    @GetMapping("/type-options")
    public ResponseEntity<Map<String, Object>> typeOptions() {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("data", PensionPaymentService.TYPE_LABELS);
        return ResponseEntity.ok(r);
    }

    /** 下拉：出资人类型 */
    @GetMapping("/payer-options")
    public ResponseEntity<Map<String, Object>> payerOptions() {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("data", PensionPaymentService.PAYER_LABELS);
        return ResponseEntity.ok(r);
    }

    /** 下拉：缴费渠道 */
    @GetMapping("/channel-options")
    public ResponseEntity<Map<String, Object>> channelOptions() {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("data", PensionPaymentService.CHANNELS);
        return ResponseEntity.ok(r);
    }

    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer paymentType,
            @RequestParam(required = false) Integer payerType,
            @RequestParam(required = false) String payerName,
            @RequestParam(required = false) String group,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.putAll(service.paged(keyword, year, paymentType, payerType, payerName, group, page, size));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /** 某人全部缴费记录（家庭防纠纷） */
    @GetMapping("/person/{idCard}")
    public ResponseEntity<Map<String, Object>> person(@PathVariable String idCard) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", service.findByIdCard(idCard));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/{recordId}")
    public ResponseEntity<Map<String, Object>> byId(@PathVariable Long recordId) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", service.findById(recordId));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String group) {
        Map<String, Object> r = new HashMap<>();
        try {
            r.put("success", true);
            r.put("data", service.summaryByYear(year, group));
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /**
     * 新增缴费（支持批量拆单）
     * body: {
     *   idCard, paymentType, paymentYears:[2021,2022], totalAmount,
     *   payerType, payerName, handlerName, payMethod, payChannel, payDate, remark
     * }
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> add(
            @RequestAttribute("currentUser") String currentUser,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> r = new HashMap<>();
        try {
            String idCard = (String) body.get("idCard");

            Integer paymentType = body.get("paymentType") == null ? null
                    : Integer.parseInt(body.get("paymentType").toString());

            @SuppressWarnings("unchecked")
            List<Integer> years = (List<Integer>) body.get("paymentYears");

            BigDecimal total = new BigDecimal(body.get("totalAmount").toString());

            Integer payerType = body.get("payerType") == null ? null
                    : Integer.parseInt(body.get("payerType").toString());
            String payerName   = (String) body.get("payerName");
            String handlerName = (String) body.get("handlerName");
            String payMethod   = (String) body.get("payMethod");
            String payChannel  = (String) body.get("payChannel");
            String payDateStr  = (String) body.get("payDate");
            String remark      = (String) body.get("remark");

            LocalDate payDate = (payDateStr != null && !payDateStr.isBlank())
                    ? LocalDate.parse(payDateStr) : null;

            int rows = service.add(idCard, paymentType, years, total, payerType,
                    payerName, handlerName, payMethod, payChannel, payDate, remark, currentUser);
            r.put("success", true);
            r.put("message", "新增成功，共 " + rows + " 条记录");
            r.put("rows", rows);
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @PutMapping("/{recordId}")
    public ResponseEntity<Map<String, Object>> update(
            @PathVariable Long recordId,
            @RequestBody PensionPayment body) {
        Map<String, Object> r = new HashMap<>();
        try {
            body.setRecordId(recordId);
            service.update(body);
            r.put("success", true);
            r.put("message", "更新成功");
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable Long recordId) {
        Map<String, Object> r = new HashMap<>();
        try {
            service.delete(recordId);
            r.put("success", true);
            r.put("message", "删除成功");
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    /**
     * Excel 导出（按当前筛选条件导出全部匹配记录，不分页）
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer paymentType,
            @RequestParam(required = false) Integer payerType,
            @RequestParam(required = false) String payerName,
            @RequestParam(required = false) String group) throws Exception {

        @SuppressWarnings("unchecked")
        List<PensionPayment> all = (List<PensionPayment>) service.paged(keyword, year, paymentType, payerType, payerName, group, 1, Integer.MAX_VALUE).get("list");
        if (all == null) all = new ArrayList<>();

        String[] HEADERS = {"参保人", "身份证号", "组别", "缴费性质", "费款年度",
                "金额(元)", "付款人类型", "付款人", "付款方式", "缴费经办人",
                "缴费渠道", "缴费日期", "备注"};

        String[] TYPE_LABELS = {"", "正常缴费", "断档补缴", "提档补差"};
        String[] PAYER_LABELS = {"", "本人", "亲属", "村集体", "社会资助"};

        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("养老缴费记录");

            // 表头样式
            CellStyle headerStyle = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            headerStyle.setFont(hf);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(HEADERS[i]);
                c.setCellStyle(headerStyle);
            }

            DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            int rowIdx = 1;
            for (PensionPayment p : all) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(p.getHouseholdName() != null ? p.getHouseholdName() : "");
                row.createCell(1).setCellValue(p.getIdCard() != null ? p.getIdCard() : "");
                row.createCell(2).setCellValue(p.getGroupName() != null ? p.getGroupName() : "");
                row.createCell(3).setCellValue(p.getPaymentType() != null && p.getPaymentType() < TYPE_LABELS.length
                        ? TYPE_LABELS[p.getPaymentType()] : "");
                row.createCell(4).setCellValue(p.getPaymentYear() != null ? p.getPaymentYear() : 0);
                row.createCell(5).setCellValue(p.getPayAmount() != null ? p.getPayAmount().doubleValue() : 0);
                row.createCell(6).setCellValue(p.getPayerType() != null && p.getPayerType() < PAYER_LABELS.length
                        ? PAYER_LABELS[p.getPayerType()] : "");
                row.createCell(7).setCellValue(p.getPayerName() != null ? p.getPayerName() : "");
                row.createCell(8).setCellValue(p.getPayMethod() != null ? p.getPayMethod() : "");
                row.createCell(9).setCellValue(p.getHandlerName() != null ? p.getHandlerName() : "");
                row.createCell(10).setCellValue(p.getPayChannel() != null ? p.getPayChannel() : "");
                row.createCell(11).setCellValue(p.getPayDate() != null ? p.getPayDate().format(df) : "");
                row.createCell(12).setCellValue(p.getRemark() != null ? p.getRemark() : "");
            }

            // 自适应列宽
            for (int i = 0; i < HEADERS.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            byte[] bytes = baos.toByteArray();

            String fname = URLEncoder.encode("养老缴费记录_" + LocalDate.now() + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + fname)
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }
    }

    /**
     * Excel 导入（从 Excel 解析缴费记录并批量写入）
     */
    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(
            @RequestAttribute("currentUser") String currentUser,
            @RequestParam("file") MultipartFile file) {
        Map<String, Object> r = new HashMap<>();
        try {
            if (file == null || file.isEmpty()) {
                r.put("success", false); r.put("message", "请上传 Excel 文件");
                return ResponseEntity.ok(r);
            }

            DateTimeFormatter df = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            int success = 0, fail = 0;
            List<String> errors = new ArrayList<>();

            try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
                Sheet sheet = wb.getSheetAt(0);
                for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    if (row == null) continue;
                    try {
                        String idCard = getCellStr(row.getCell(1));
                        if (idCard == null || idCard.isBlank()) { fail++; continue; }

                        PensionPayment pp = new PensionPayment();
                        pp.setIdCard(idCard.trim());

                        String typeStr = getCellStr(row.getCell(3));
                        pp.setPaymentType(mapType(typeStr));

                        Double yearVal = getCellNum(row.getCell(4));
                        pp.setPaymentYear(yearVal != null ? yearVal.intValue() : null);

                        Double amt = getCellNum(row.getCell(5));
                        pp.setPayAmount(amt != null ? BigDecimal.valueOf(amt) : null);

                        String payerTypeStr = getCellStr(row.getCell(6));
                        pp.setPayerType(mapPayerType(payerTypeStr));

                        pp.setPayerName(getCellStr(row.getCell(7)));
                        pp.setPayMethod(getCellStr(row.getCell(8)));
                        pp.setHandlerName(getCellStr(row.getCell(9)));
                        pp.setPayChannel(getCellStr(row.getCell(10)));

                        String dateStr = getCellStr(row.getCell(11));
                        if (dateStr != null && !dateStr.isBlank()) {
                            try { pp.setPayDate(LocalDate.parse(dateStr, df)); } catch (Exception e) {
                                try { pp.setPayDate(LocalDate.parse(dateStr)); } catch (Exception ignored) {}
                            }
                        }

                        pp.setRemark(getCellStr(row.getCell(12)));
                        service.importOne(pp, currentUser);
                        success++;
                    } catch (Exception e) {
                        fail++;
                        errors.add("第" + (i + 1) + "行: " + e.getMessage());
                    }
                }
            }

            r.put("success", true);
            r.put("message", "导入完成：成功 " + success + " 条，失败 " + fail + " 条");
            r.put("successCount", success);
            r.put("failCount", fail);
            if (!errors.isEmpty()) r.put("errors", errors);
        } catch (Exception e) {
            r.put("success", false);
            r.put("message", "导入失败: " + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    private static String getCellStr(Cell c) {
        if (c == null) return null;
        switch (c.getCellType()) {
            case STRING: return c.getStringCellValue().trim();
            case NUMERIC: return String.valueOf((long) c.getNumericCellValue());
            case BOOLEAN: return String.valueOf(c.getBooleanCellValue());
            default: return null;
        }
    }
    private static Double getCellNum(Cell c) {
        if (c == null) return null;
        return c.getCellType() == CellType.NUMERIC ? c.getNumericCellValue() : null;
    }
    private static Integer mapType(String s) {
        if (s == null) return null;
        if (s.contains("正常")) return 1;
        if (s.contains("断档")) return 2;
        if (s.contains("提档")) return 3;
        return null;
    }
    private static Integer mapPayerType(String s) {
        if (s == null) return null;
        if (s.equals("本人")) return 1;
        if (s.equals("亲属")) return 2;
        if (s.contains("村集体")) return 3;
        if (s.contains("资助")) return 4;
        return null;
    }
}