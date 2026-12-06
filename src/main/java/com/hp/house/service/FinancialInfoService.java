package com.hp.house.service;

import com.hp.house.entity.FinancialInfo;
import com.hp.house.mapper.FinancialInfoMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class FinancialInfoService {

    @Autowired
    private FinancialInfoMapper financialInfoMapper;

    /** Excel 列顺序（导入导出共用，永不改） */
    public static final String[] FINANCIAL_HEADERS = {
            "身份证号","姓名","组别","户号",
            "银行名称","银行账号","账户类型","账户状态","卡类型",
            "账户余额","月收入","月支出",
            "开户日期","开户支行",
            "补贴类型","补贴金额","补贴发放日期",
            "备注"
    };

    /** 关联展示字段（不参与导入落库，由后端从 household 反查） */
    private static final Set<String> READONLY_COLS = new HashSet<>(Arrays.asList("姓名","组别","户号"));

    // ========== 现有 CRUD 保持 ==========
    public List<FinancialInfo> findByIdCard(String idCard) { return financialInfoMapper.findByIdCard(idCard); }
    public List<FinancialInfo> findAll() { return financialInfoMapper.findAll(); }
    public List<FinancialInfo> search(String keyword, String bank, String type, String status, String group) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasBank = bank != null && !bank.isEmpty();
        boolean hasType = type != null && !type.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        if (!hasKeyword && !hasBank && !hasType && !hasStatus && !hasGroup) return findAll();
        return financialInfoMapper.findByConditions(keyword, bank, type, status, group);
    }
    public int insert(FinancialInfo f) { return financialInfoMapper.insert(f); }
    public int update(FinancialInfo f) { return financialInfoMapper.update(f); }
    public int deleteById(Long id) { return financialInfoMapper.deleteById(id); }

    /** DB 真分页 + SQL 聚合；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String bank, String type, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "f.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<FinancialInfo> data = financialInfoMapper.findPage(keyword, bank, type, status, group, sortColumn, sortDir, offset, size);
        long total = financialInfoMapper.countByConditions(keyword, bank, type, status, group);
        Map<String, Object> summary = financialInfoMapper.summaryByConditions(keyword, bank, type, status, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "balance":      return "f.balance";
            case "subsidyAmount":return "f.subsidy_amount";
            case "monthlyIncome":return "f.monthly_income";
            case "groupName":    return "h.group_name";
            case "createTime":   return "f.create_time";
            default:             return null;
        }
    }

    // ========== 导出（携带查询条件） ==========
    public void exportToExcel(String keyword, String bank, String type, String status, String group,
                              HttpServletResponse response) throws Exception {
        List<FinancialInfo> data = search(keyword, bank, type, status, group);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("存折银行卡");
            Font headerFont = wb.createFont(); headerFont.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row header = sheet.createRow(0);
            for (int i = 0; i < FINANCIAL_HEADERS.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(FINANCIAL_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }
            for (int r = 0; r < data.size(); r++) {
                FinancialInfo f = data.get(r);
                Row row = sheet.createRow(r + 1);
                int col = 0;
                row.createCell(col++).setCellValue(nvl(f.getIdCard()));
                row.createCell(col++).setCellValue(nvl(f.getHouseholdName()));
                row.createCell(col++).setCellValue(nvl(f.getGroupName()));
                row.createCell(col++).setCellValue(nvl(f.getHouseholdNo()));
                row.createCell(col++).setCellValue(nvl(f.getBankName()));
                row.createCell(col++).setCellValue(nvl(f.getBankAccount()));
                row.createCell(col++).setCellValue(nvl(f.getAccountType()));
                row.createCell(col++).setCellValue(nvl(f.getAccountStatus()));
                row.createCell(col++).setCellValue(nvl(f.getCardType()));
                row.createCell(col++).setCellValue(toDouble(f.getBalance()));
                row.createCell(col++).setCellValue(toDouble(f.getMonthlyIncome()));
                row.createCell(col++).setCellValue(toDouble(f.getMonthlyExpense()));
                row.createCell(col++).setCellValue(formatDate(f.getOpenDate()));
                row.createCell(col++).setCellValue(nvl(f.getOpenBranch()));
                row.createCell(col++).setCellValue(nvl(f.getSubsidyType()));
                row.createCell(col++).setCellValue(toDouble(f.getSubsidyAmount()));
                row.createCell(col++).setCellValue(formatDate(f.getSubsidyDate()));
                row.createCell(col++).setCellValue(nvl(f.getRemark()));
            }
            for (int i = 0; i < FINANCIAL_HEADERS.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            byte[] bytes = out.toByteArray();
            String filename = URLEncoder.encode("存折银行卡信息.xlsx", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + filename);
            response.setHeader("Cache-Control", "must-revalidate, proxy-revalidate, max-age=0");
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
            response.flushBuffer();
        }
    }

    // ========== 导入（按 idCard + bankAccount 联合键 upsert） ==========
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws Exception {
        int inserted = 0, updated = 0, skipped = 0;
        List<Map<String, Object>> errors = new ArrayList<>();

        // 建索引：key = idCard|bankAccount
        Map<String, FinancialInfo> index = new HashMap<>();
        for (FinancialInfo exist : financialInfoMapper.findAll()) {
            if (exist.getIdCard() == null) continue;
            String key = exist.getIdCard() + "|" + (exist.getBankAccount() == null ? "" : exist.getBankAccount());
            index.put(key, exist);
        }

        try (InputStream is = file.getInputStream(); Workbook wb = new XSSFWorkbook(is)) {
            Sheet sheet = wb.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) throw new IllegalArgumentException("Excel 首行为空");
            Map<String, Integer> colIdx = new HashMap<>();
            for (int i = 0; i < headerRow.getLastCellNum(); i++) {
                String h = cellString(headerRow.getCell(i));
                if (h != null && !h.isEmpty()) colIdx.put(h, i);
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                try {
                    String idCard = colIdx.containsKey("身份证号") ? cellString(row.getCell(colIdx.get("身份证号"))) : null;
                    if (idCard == null || idCard.trim().isEmpty()) { skipped++; continue; }
                    idCard = idCard.trim();
                    String bankAccount = colIdx.containsKey("银行账号") ? trimOr(cellString(row.getCell(colIdx.get("银行账号")))) : null;

                    FinancialInfo f = new FinancialInfo();
                    f.setIdCard(idCard);
                    if (colIdx.containsKey("银行名称"))     f.setBankName(col(colIdx, row, "银行名称"));
                    f.setBankAccount(bankAccount);
                    if (colIdx.containsKey("账户类型"))     f.setAccountType(col(colIdx, row, "账户类型"));
                    if (colIdx.containsKey("账户状态"))     f.setAccountStatus(orDefault(col(colIdx, row, "账户状态"), "正常"));
                    if (colIdx.containsKey("卡类型"))       f.setCardType(col(colIdx, row, "卡类型"));
                    if (colIdx.containsKey("账户余额"))     f.setBalance(cellDecimal(row.getCell(colIdx.get("账户余额"))));
                    if (colIdx.containsKey("月收入"))       f.setMonthlyIncome(cellDecimal(row.getCell(colIdx.get("月收入"))));
                    if (colIdx.containsKey("月支出"))       f.setMonthlyExpense(cellDecimal(row.getCell(colIdx.get("月支出"))));
                    if (colIdx.containsKey("开户日期"))     f.setOpenDate(cellDate(row.getCell(colIdx.get("开户日期"))));
                    if (colIdx.containsKey("开户支行"))     f.setOpenBranch(col(colIdx, row, "开户支行"));
                    if (colIdx.containsKey("补贴类型"))     f.setSubsidyType(col(colIdx, row, "补贴类型"));
                    if (colIdx.containsKey("补贴金额"))     f.setSubsidyAmount(cellDecimal(row.getCell(colIdx.get("补贴金额"))));
                    if (colIdx.containsKey("补贴发放日期")) f.setSubsidyDate(cellDate(row.getCell(colIdx.get("补贴发放日期"))));
                    if (colIdx.containsKey("备注"))         f.setRemark(col(colIdx, row, "备注"));

                    String key = idCard + "|" + (bankAccount == null ? "" : bankAccount);
                    FinancialInfo exist = index.get(key);
                    if (exist != null) {
                        f.setId(exist.getId());
                        financialInfoMapper.update(f);
                        updated++;
                    } else {
                        financialInfoMapper.insert(f);
                        index.put(key, f);
                        inserted++;
                    }
                } catch (Exception e) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("row", r + 1);
                    err.put("msg", e.getMessage());
                    errors.add(err);
                    skipped++;
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("inserted", inserted);
        result.put("updated", updated);
        result.put("skipped", skipped);
        result.put("errors", errors);
        return result;
    }

    // ========== 模板下载（表头 + 一行示例） ==========
    public void createTemplate(HttpServletResponse response) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(WorkbookUtil.createSafeSheetName("存折银行卡导入模板"));
            Font headerFont = wb.createFont(); headerFont.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row h = sheet.createRow(0);
            for (int i = 0; i < FINANCIAL_HEADERS.length; i++) {
                Cell c = h.createCell(i);
                c.setCellValue(FINANCIAL_HEADERS[i]);
                c.setCellStyle(headerStyle);
            }
            String[] sample = {
                    "110101199001011234","张三","一组","H001",
                    "中国农业银行","6228480000000000001","存折","正常","借记卡",
                    "1500.00","300.00","0.00",
                    "2020-01-15","某某支行",
                    "养老金","300.00","2026-01-15",
                    "示例数据，可删除"
            };
            Row r = sheet.createRow(1);
            for (int i = 0; i < sample.length; i++) r.createCell(i).setCellValue(sample[i]);
            for (int i = 0; i < FINANCIAL_HEADERS.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            byte[] bytes = out.toByteArray();
            String filename = URLEncoder.encode("存折银行卡导入模板.xlsx", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + filename);
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
            response.flushBuffer();
        }
    }

    // ========== 私有辅助 ==========
    private String col(Map<String,Integer> idx, Row row, String name) {
        Integer i = idx.get(name);
        return i == null ? null : cellString(row.getCell(i));
    }
    private String trimOr(String s) { return s == null ? null : s.trim(); }
    private String orDefault(String s, String d) { return (s == null || s.trim().isEmpty()) ? d : s.trim(); }
    private String nvl(String s) { return s == null ? "" : s; }
    private double toDouble(BigDecimal b) { return b == null ? 0.0 : b.doubleValue(); }
    private String formatDate(LocalDate d) { return d == null ? "" : d.format(DateTimeFormatter.ISO_LOCAL_DATE); }

    private String cellString(Cell c) {
        if (c == null) return null;
        switch (c.getCellType()) {
            case STRING:  return c.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(c)) {
                    return new java.text.SimpleDateFormat("yyyy-MM-dd").format(c.getDateCellValue());
                }
                double d = c.getNumericCellValue();
                if (d == Math.floor(d) && !Double.isInfinite(d)) return String.valueOf((long) d);
                return String.valueOf(d);
            case BOOLEAN: return String.valueOf(c.getBooleanCellValue());
            case FORMULA:
                try { return c.getStringCellValue().trim(); }
                catch (Exception e) { return String.valueOf(c.getNumericCellValue()); }
            default: return null;
        }
    }
    private BigDecimal cellDecimal(Cell c) {
        String s = cellString(c);
        if (s == null || s.isEmpty()) return null;
        try { return new BigDecimal(s.replace(",", "").trim()); } catch (Exception e) { return null; }
    }
    private LocalDate cellDate(Cell c) {
        return ExcelDateUtil.fromCell(c);
    }
}
