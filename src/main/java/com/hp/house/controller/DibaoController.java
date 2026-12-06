// 文件: src/main/java/com/hp/house/controller/DibaoController.java
package com.hp.house.controller;

import com.hp.house.entity.DibaoInfo;
import com.hp.house.service.DibaoInfoService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dibao")
public class DibaoController {

    @Autowired
    private DibaoInfoService dibaoInfoService;

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return query(null, null, null, null, null, null, page, size);
    }

    /** 分页单位为「户」：命中任一成员会带出整户 */
    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) Boolean onlyFunded,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return query(keyword, type, category, status, group, onlyFunded, page, size);
    }

    private ResponseEntity<Map<String, Object>> query(String keyword, String type, String category,
                                                      String status, String group, Boolean onlyFunded,
                                                      int page, int size) {
        Map<String, Object> response = new HashMap<>();
        try {
            Map<String, Object> paged = dibaoInfoService.listPaged(keyword, type, category, status, group, onlyFunded, page, size);
            response.put("success", true);
            response.putAll(paged);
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
            DibaoInfo data = dibaoInfoService.findByIdCard(idCard);
            response.put("success", data != null);
            if (data != null) {
                response.put("data", data);
            } else {
                response.put("message", "未找到低保信息");
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "查询失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> insert(@RequestBody DibaoInfo dibaoInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (dibaoInfo.getIdCard() == null || dibaoInfo.getIdCard().trim().length() != 18) {
                response.put("success", false);
                response.put("message", "身份证号必须为18位");
                return ResponseEntity.ok(response);
            }
            int result = dibaoInfoService.insert(dibaoInfo);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "新增成功" : "新增失败");
        } catch (IllegalArgumentException e) {
            response.put("success", false);
            response.put("message", e.getMessage());
        } catch (DuplicateKeyException e) {
            response.put("success", false);
            response.put("message", "该身份证号已登记低保（唯一键冲突），请直接编辑已有记录");
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "新增失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /** 变更保障户主：body = { oldHeadIdCard, newHeadIdCard } */
    @PutMapping("/head")
    public ResponseEntity<Map<String, Object>> changeHead(@RequestBody Map<String, String> body) {
        Map<String, Object> response = new HashMap<>();
        try {
            int result = dibaoInfoService.changeHead(body.get("oldHeadIdCard"), body.get("newHeadIdCard"));
            response.put("success", result > 0);
            response.put("message", result > 0 ? "户主已变更，全户归类与户级信息已交接" : "未发生变化");
        } catch (IllegalArgumentException e) {
            response.put("success", false);
            response.put("message", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "变更失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{idCard}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String idCard, @RequestBody DibaoInfo dibaoInfo) {
        Map<String, Object> response = new HashMap<>();
        try {
            dibaoInfo.setIdCard(idCard);
            int result = dibaoInfoService.update(dibaoInfo);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "更新成功"
                    : (result == 0 ? "没有发生变化（归类键可能被锁死，见下方提示）" : "更新失败：该身份证号尚无低保记录"));
            if (result <= 0) {
                response.put("hint", "若这一行的「保障户主身份证」原本为空，请先在成员弹窗里填写目标户主身份证再保存。");
            }
        } catch (IllegalArgumentException e) {
            response.put("success", false);
            response.put("message", e.getMessage());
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
            int result = dibaoInfoService.deleteByIdCard(idCard);
            response.put("success", result > 0);
            response.put("message", result > 0 ? "删除成功" : "删除失败");
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
        }
        return ResponseEntity.ok(response);
    }

    /** 手动全量对账：把 household.is_dibao/is_dibian/roles 里的「低保/低边」位与 dibao_info 对齐，返回实际变更明细 */
    @PostMapping("/recalc-roles")
    public ResponseEntity<Map<String, Object>> recalcRoles() {
        Map<String, Object> r = new HashMap<>();
        try {
            List<Map<String, Object>> changes = dibaoInfoService.recalcAllRoles();
            r.put("success", true);
            r.put("changed", changes.size());
            r.put("changes", changes);
            r.put("message", changes.isEmpty()
                    ? "✅ 低保标签已与台账完全一致，无需调整"
                    : "共调整 " + changes.size() + " 位居民的低保标签");
        } catch (Exception e) {
            e.printStackTrace();
            r.put("success", false);
            r.put("message", "同步失败：" + e.getMessage());
        }
        return ResponseEntity.ok(r);
    }

    // ========== 低保导入导出统一列顺序（姓名/户主姓名/是否户主仅展示，导入自动忽略） ==========
    private static final String[] DIBAO_HEADERS = {
        "序号", "身份证号", "姓名", "与户主关系", "保障户主身份证", "保障户主姓名", "是否户主",
        "低保类别", "保障身份", "保障状态", "审批日期", "停保日期",
        "月保障金", "年保障金", "保障人数", "人均收入",
        "银行账号", "开户银行", "发放方式", "帮扶责任人", "责任人电话", "家庭住址", "备注"
    };

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) Boolean onlyFunded) {

        List<DibaoInfo> data = dibaoInfoService.searchAll(keyword, type, category, status, group, onlyFunded);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("低保信息");
            CellStyle headerStyle = boldHeader(workbook, IndexedColors.GREY_25_PERCENT);
            CellStyle textStyle = textStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < DIBAO_HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(DIBAO_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }

            // 预扫描：算出每户成员数与户主姓名（不依赖行顺序）
            Map<String, Integer> headCount = new HashMap<>();
            Map<String, String> headNames = new HashMap<>();
            for (DibaoInfo d : data) {
                String hk = headKeyOf(d);
                headCount.merge(hk, 1, Integer::sum);
                if (hk.equals(d.getIdCard())) {
                    headNames.put(hk, nvl(d.getHouseholdName()));
                }
            }

            int seqNo = 0, r = 1;
            String lastHead = null;
            for (DibaoInfo d : data) {
                String hk = headKeyOf(d);
                boolean isHead = hk.equals(d.getIdCard());
                if (!hk.equals(lastHead)) { seqNo++; lastHead = hk; }   // 换户才递增，成员行序号留空

                Row row = sheet.createRow(r++);
                Integer cnt = headCount.get(hk);
                for (int i = 0; i < DIBAO_HEADERS.length; i++) {
                    // 户级列只写户主行；8=保障身份、9=保障状态、11=停保日期、12/13=月/年金额 均为人员级，每行都写
                    if (!isHead && i >= 7 && i <= 21 && i != 8 && i != 9 && i != 11 && i != 12 && i != 13) { continue; }
                    String v;
                    switch (i) {
                        case 0:  v = isHead ? String.valueOf(seqNo) : ""; break;
                        case 1:  v = nvl(d.getIdCard()); break;
                        case 2:  v = nvl(d.getHouseholdName()); break;
                        case 3:  v = isHead ? "本人" : nvl(d.getRelationToHead()); break;
                        case 4:  v = hk; break;
                        case 5:  v = nvl(headNames.get(hk)); break;
                        case 6:  v = isHead ? "户主" : "成员"; break;
                        case 7:  v = nvl(d.getDibaoType()); break;        // 低保类别
                        case 8:  v = nvl(d.getDibaoCategory()); break;    // 保障身份
                        case 9:  v = nvl(d.getDibaoStatus()); break;
                        case 10: v = d.getApprovalDate() == null ? "" : d.getApprovalDate().toString(); break;
                        case 11: v = d.getEndDate() == null ? "" : d.getEndDate().toString(); break;
                        case 12: v = d.getMonthlyAmount() == null ? "" : d.getMonthlyAmount().toPlainString(); break;
                        case 13: v = d.getAnnualAmount() == null ? "" : d.getAnnualAmount().toPlainString(); break;
                        case 14: v = isHead ? String.valueOf(cnt == null ? 1 : cnt) : ""; break;
                        case 15: v = d.getPerCapitaIncome() == null ? "" : d.getPerCapitaIncome().toPlainString(); break;
                        case 16: v = nvl(d.getBankAccount()); break;
                        case 17: v = nvl(d.getBankName()); break;
                        case 18: v = nvl(d.getPaymentMethod()); break;
                        case 19: v = nvl(d.getWorkerName()); break;
                        case 20: v = nvl(d.getWorkerPhone()); break;
                        case 21: v = nvl(d.getAddress()); break;
                        default: v = nvl(d.getRemark()); break;
                    }
                    writeText(row, i, v, textStyle);
                }
            }

            for (int i = 0; i < DIBAO_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            return xlsxResponse(sheet.getWorkbook(), "低保信息.xlsx");
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("低保导入模板");
            CellStyle headerStyle = boldHeader(workbook, IndexedColors.LIGHT_YELLOW);
            CellStyle textStyle = textStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < DIBAO_HEADERS.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(DIBAO_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }
            // 身份证列强制文本，防止 Excel 数值化丢精度
            sheet.setDefaultColumnStyle(1, textStyle);
            sheet.setDefaultColumnStyle(4, textStyle);

            String[][] demo = {
                {"1", "110101199001011234", "张三世", "本人", "110101199001011234", "张三世", "户主",
                 "农村低保", "整户保", "正常", "2024-01-01", "", "720", "8640", "4", "380",
                 "6222000000000000", "农商银行", "银行代发", "李四", "13900000000", "某某村12号", "户主行"},
                {"1", "110101199202022345", "王小花", "配偶", "110101199001011234", "张三世", "成员",
                 "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "成员行：户级列留空"},
                {"2", "110101198503033456", "李大山", "本人", "110101198503033456", "李大山", "户主",
                 "城市低保", "单人保", "正常", "2024-03-01", "", "", "", "", "",
                 "", "", "", "", "", "", "单人保：金额人数留空"}
            };
            for (int i = 0; i < demo.length; i++) {
                Row row = sheet.createRow(i + 1);
                for (int j = 0; j < demo[i].length; j++) {
                    Cell c = row.createCell(j);
                    c.setCellValue(demo[i][j]);
                    if (j == 1 || j == 4) {
                        c.setCellStyle(textStyle);
                    }
                }
            }

            Row tip = sheet.createRow(demo.length + 2);
            tip.createCell(0).setCellValue("填写说明：①「身份证号」「保障户主身份证」必须为文本格式；"
                + "②户级信息（类别/身份/状态/日期/金额/人数/账号/责任人/住址）只需填在户主行，成员行留空；"
                + "③「保障户主身份证」留空表示本人任户主；④「保障身份」为单人保或低保边缘户时金额留空；"
                + "⑤同一户主的行建议相邻排列，序号仅参考、以「保障户主身份证」为准。");
            Row row1 = sheet.createRow(demo.length + 3);
            row1.createCell(22).setCellValue("示例：户级信息只填户主行；个人保障金每人一行各填各的，户金额由系统累计；留空按 0 计");

            for (int i = 0; i < DIBAO_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            return xlsxResponse(workbook, "低保导入模板.xlsx");
        } catch (IOException e) {
            e.printStackTrace();
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importExcel(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "skip") String mode) {
        Map<String, Object> response = new HashMap<>();
        if (file == null || file.isEmpty()) {
            response.put("success", false);
            response.put("message", "请选择要导入的文件");
            return ResponseEntity.badRequest().body(response);
        }
        String name = file.getOriginalFilename();
        if (name == null || !(name.toLowerCase().endsWith(".xlsx") || name.toLowerCase().endsWith(".xls"))) {
            response.put("success", false);
            response.put("message", "仅支持 .xlsx / .xls 文件");
            return ResponseEntity.ok(response);
        }
        try {
            Map<String, Object> stat = dibaoInfoService.importFromExcel(file, "update".equals(mode));
            response.put("success", true);
            response.putAll(stat);
            response.put("message", "读取 " + stat.get("total") + " 行：新增 " + stat.get("inserted")
                    + "，覆盖 " + stat.get("updated") + "，跳过已存在 " + stat.get("skipped")
                    + "，失败 " + stat.get("failed"));
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            response.put("success", false);
            response.put("message", "导入失败: " + e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    private static String nvl(String s) { return s == null ? "" : s; }

    /** 归类键兜底：与 SQL 的 Head_Key 完全一致，空即本人任户主 */
    private static String headKeyOf(DibaoInfo d) {
        String h = d.getDibaoHeadIdCard();
        return (h == null || h.trim().isEmpty()) ? d.getIdCard() : h.trim();
    }

    private CellStyle boldHeader(Workbook wb, IndexedColors bg) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(bg.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle textStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setDataFormat(wb.createDataFormat().getFormat("@"));
        return style;
    }

    private void writeText(Row row, int idx, String value, CellStyle textStyle) {
        Cell c = row.createCell(idx);
        c.setCellStyle(textStyle);
        c.setCellValue(value);
    }

    private ResponseEntity<byte[]> xlsxResponse(Workbook workbook, String fileName) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        h.setContentDispositionFormData("attachment", java.net.URLEncoder.encode(fileName, "UTF-8"));
        h.setCacheControl("must-revalidate, proxy-revalidate, max-age=0");
        return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
    }
}