package com.hp.house.controller;

import com.hp.house.service.MedicalCollectionService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 医保征缴工作台：只读聚合 + 导出，不写任何台账（写操作一律回医保页做，保持单一录入口）。
 */
@RestController
@RequestMapping("/api/medical-collection")
public class MedicalCollectionController {

    @Autowired
    private MedicalCollectionService medicalCollectionService;

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String pay,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            response.put("success", true);
            response.putAll(medicalCollectionService.paged(keyword, group, pay, area, status, page, size));
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    private static final String[] HEADERS = {
        "序号", "户主", "姓名", "关系", "身份证号", "组别", "户籍状态", "联系电话", "缴费状态",
        "医保类型", "参保年度", "参保日期", "参保地", "参保单位", "地点分类", "参保状态(展示行)", "今年记录状态"
    };
    private static final int[] COL_WIDTHS = { 6, 12, 12, 10, 20, 12, 10, 14, 22, 12, 12, 14, 22, 24, 14, 14, 14 };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String pay,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String status) {
        List<Map<String, Object>> data;
        try {
            data = medicalCollectionService.filtered(keyword, group, pay, area, status);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("医保征缴名单");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(HEADERS[i]);
                c.setCellStyle(headerStyle);
            }
            for (int i = 0; i < data.size(); i++) {
                Map<String, Object> r = data.get(i);
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(s(r.get("headName")));
                row.createCell(2).setCellValue(s(r.get("name")));
                row.createCell(3).setCellValue(s(r.get("relation")));
                row.createCell(4).setCellValue(s(r.get("idCard")));
                row.createCell(5).setCellValue(s(r.get("groupName")));
                row.createCell(6).setCellValue(s(r.get("status")));
                row.createCell(7).setCellValue(s(r.get("phone")));
                row.createCell(8).setCellValue(s(r.get("payLabel")));
                row.createCell(9).setCellValue(s(r.get("insuranceType")));
                row.createCell(10).setCellValue(s(r.get("insuranceYear")));
                row.createCell(11).setCellValue(r.get("insuranceDate") == null ? "" : r.get("insuranceDate").toString());
                row.createCell(12).setCellValue(s(r.get("insuranceAddress")));
                row.createCell(13).setCellValue(s(r.get("insuranceCompany")));
                row.createCell(14).setCellValue(s(r.get("areaLabel")));
                row.createCell(15).setCellValue(s(r.get("rawStatus")));
                row.createCell(16).setCellValue(s(r.get("curAbnormal")));
            }
            // 固定列宽不用 autoSizeColumn：无头环境下走 AWT 字体度量又慢又可能 500（与医保导出同做法）
            for (int i = 0; i < HEADERS.length; i++) sheet.setColumnWidth(i, COL_WIDTHS[i] * 256);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode("医保征缴名单.xlsx", "UTF-8"));
            h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
            return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static String s(Object v) { return v == null ? "" : String.valueOf(v); }
}
