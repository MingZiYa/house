// 文件: src/main/java/com/hp/house/service/GaolingInfoService.java
package com.hp.house.service;

import com.hp.house.entity.GaolingInfo;
import com.hp.house.entity.Household;
import com.hp.house.mapper.GaolingInfoMapper;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class GaolingInfoService {

    @Autowired
    private GaolingInfoMapper gaolingInfoMapper;

    @Autowired private RoleSyncService roleSyncService;
    @Autowired private com.hp.house.mapper.HouseholdMapper householdMapper;
    @Autowired private com.hp.house.mapper.FinancialInfoMapper financialInfoMapper;

    /** 高龄标签仅在"正常"发放状态下挂载；"办理中"/"停发"都摘标 */
    private boolean isGaolingActive(String status) {
        return status != null && status.trim().equals("正常");
    }

    private void syncGaolingRole(String idCard, String status) {
        roleSyncService.syncBooleanRole(idCard, "高龄补贴", isGaolingActive(status),
                Household::getIsGaoling, (h, v) -> h.setIsGaoling(v));
    }

    @Transactional
    public java.util.List<java.util.Map<String, Object>> recalcRoles() {
        // 标签对账时顺带刷新年龄/类别快照，纠正跨年度失真，让 over80/over90 统计与筛选同口径
        gaolingInfoMapper.refreshAges();
        java.util.Set<String> active = new java.util.HashSet<>();
        for (GaolingInfo g : gaolingInfoMapper.findAll()) {
            if (g.getIdCard() != null && isGaolingActive(g.getGaolingStatus())) active.add(g.getIdCard());
        }
        return roleSyncService.recalcBooleanRole(active, "高龄补贴",
                Household::getIsGaoling, (h, v) -> h.setIsGaoling(v));
    }

    /**
     * 高龄补贴档位标准（元/月）——★ 示例值，政策调整或与本县标准不符时改这里。
     * 档位核对以本表为准，refreshAges 跨档（如 89→90 岁）后金额不会自动变，只提示人工确认。
     */
    private static final Map<String, BigDecimal> TIER_STANDARD = Map.of(
            "80-89岁", new BigDecimal("80"),
            "90-99岁", new BigDecimal("100"),
            "100岁以上", new BigDecimal("300"));

    /** 档位核对：正常在册人员的月补贴是否与当前年龄档位标准不一致（含未填金额），主要抓跨档后漏调 */
    public java.util.List<java.util.Map<String, Object>> tierMismatch() {
        java.util.List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        for (GaolingInfo g : gaolingInfoMapper.findAll()) {
            if (!isGaolingActive(g.getGaolingStatus())) continue;   // 办理中/停发不发钱，不判
            BigDecimal std = TIER_STANDARD.get(g.getAgeCategory());
            if (std == null) continue;                              // 未满80或类别异常，无标准可比
            BigDecimal cur = g.getMonthlyAmount();
            if (cur == null || cur.compareTo(std) != 0) {
                Map<String, Object> m = new HashMap<>();
                m.put("idCard", g.getIdCard());
                m.put("name", g.getHouseholdName());
                m.put("groupName", g.getGroupName());
                m.put("age", g.getAge());
                m.put("ageCategory", g.getAgeCategory());
                m.put("monthlyAmount", cur);
                m.put("standardAmount", std);
                out.add(m);
            }
        }
        return out;
    }

    /** 按身份证取金融表里的银行账户候选（多个账号供前端选择） */
    public java.util.List<com.hp.house.entity.FinancialInfo> findFinancialAccounts(String idCard) {
        if (idCard == null || idCard.isEmpty()) return java.util.Collections.emptyList();
        return financialInfoMapper.findByIdCard(idCard);
    }

    public GaolingInfo findByIdCard(String idCard) {
        return gaolingInfoMapper.findByIdCard(idCard);
    }

    public List<GaolingInfo> findAll() {
        return gaolingInfoMapper.findAll();
    }

    public List<GaolingInfo> search(String keyword, String category, String status, String group) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasCategory = category != null && !category.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        if (!hasKeyword && !hasCategory && !hasStatus && !hasGroup) {
            return findAll();
        }
        return gaolingInfoMapper.findByConditions(keyword, category, status, group);
    }

    /** DB 真分页 + SQL 聚合统计；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String category, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "g.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        java.util.List<GaolingInfo> data = gaolingInfoMapper.findPage(
                keyword, category, status, group, sortColumn, sortDir, offset, size);
        long total = gaolingInfoMapper.countByConditions(keyword, category, status, group);
        Map<String, Object> summary = gaolingInfoMapper.summaryByConditions(keyword, category, status, group);
        Map<String, Object> r = new java.util.HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            // 与 XML 的 Live_Age 同口径：显示的是实时年龄，排序也得按实时来，不能再吃 g.age 快照
            case "age":           return "COALESCE(TIMESTAMPDIFF(YEAR, g.birth_date, CURDATE()), g.age)";
            case "monthlyAmount": return "g.monthly_amount";
            case "groupName":     return "h.group_name";
            default:              return null;
        }
    }

    /** 高龄补贴预警：未来 2 个月内即将满 80 岁、且尚未办理的居民 */
    public Map<String, Object> upcoming80() {
        java.util.List<Map<String, Object>> list = householdMapper.findUpcoming80Birthday();
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("list", list);
        r.put("count", list.size());
        return r;
    }

    @Transactional
    public int insert(GaolingInfo gaolingInfo) {
        roleSyncService.assertNotDead(gaolingInfo.getIdCard(), "高龄补贴");   // 统一死亡校验
        int r = gaolingInfoMapper.insert(gaolingInfo);
        if (r > 0) syncGaolingRole(gaolingInfo.getIdCard(), gaolingInfo.getGaolingStatus());
        return r;
    }

    @Transactional
    public int update(GaolingInfo gaolingInfo) {
        String st = gaolingInfo.getGaolingStatus();
        // 快速「停发/发放」只发 {idCard, gaolingStatus} 不带日期（见 GaolingView.quickChangeStatus）：
        // 停发补当天，否则 endDate 会长期空着
        if ("停发".equals(st) && gaolingInfo.getEndDate() == null) {
            gaolingInfo.setEndDate(LocalDate.now());
        }
        // 审批日期只在「首次发放」补当天：办理中→正常且库里从没审批过才算待遇起算日。
        // 恢复（停发→正常）绝不覆盖——PATCH 只带状态、payload 的 approvalDate 恒为 null，
        // 必须回查台账里已有值就原样保留（审批日期是历史事实，不随停发/恢复轮回变动）
        if ("正常".equals(st) && gaolingInfo.getApprovalDate() == null) {
            GaolingInfo old = gaolingInfoMapper.findByIdCard(gaolingInfo.getIdCard());
            if (old != null && old.getApprovalDate() == null) {
                gaolingInfo.setApprovalDate(LocalDate.now());
            }
        }
        int r = gaolingInfoMapper.update(gaolingInfo);
        if (r > 0 && gaolingInfo.getGaolingStatus() != null) {
            syncGaolingRole(gaolingInfo.getIdCard(), gaolingInfo.getGaolingStatus());
        }
        return r;
    }

    @Transactional
    public int deleteByIdCard(String idCard) {
        int r = gaolingInfoMapper.deleteByIdCard(idCard);
        // 记录删掉 = 该人不再享受高龄待遇 → 必须同步摘「高龄补贴」标签，
        // 否则标签会一直挂到下次手动「标签对账」才消失（与医保删除即重算的做法对齐）
        if (r > 0) syncGaolingRole(idCard, null);
        return r;
    }

    /**
     * 从 Excel 导入高龄补贴（表头名匹配、容忍列顺序；按身份证 upsert）。
     * 年龄/生日/类别一律按身份证重算入库，与列表实时口径一致；补贴状态缺省「正常」并同步标签。
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        int total = 0, inserted = 0, skipped = 0, failed = 0;
        Map<String, String> cardStatus = new LinkedHashMap<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                Map<String, Object> r = new HashMap<>();
                r.put("total", 0); r.put("inserted", 0); r.put("skipped", 0); r.put("failed", 0); r.put("errors", errors);
                return r;
            }
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) col.put(name.trim(), i);
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                int lineNo = r + 1;

                String idCard = cellString(cell(row, col, "身份证号"));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                idCard = idCard.trim();
                total++;

                GaolingInfo g = new GaolingInfo();
                g.setIdCard(idCard);
                g.setAgeCategory(cellString(cell(row, col, "年龄类别")));
                g.setGaolingStatus(cellString(cell(row, col, "补贴状态")));
                g.setMonthlyAmount(cellDecimal(cell(row, col, "月补贴")));
                g.setPaymentCycle(cellString(cell(row, col, "发放周期")));
                g.setBankAccount(cellString(cell(row, col, "银行账号")));
                g.setBankName(cellString(cell(row, col, "开户银行")));
                g.setApprovalDate(cellDate(cell(row, col, "审批日期")));
                g.setEndDate(cellDate(cell(row, col, "停发日期")));
                g.setHealthStatus(cellString(cell(row, col, "健康状况")));
                g.setLivingStatus(cellString(cell(row, col, "居住状况")));
                g.setAddress(cellString(cell(row, col, "家庭住址")));
                g.setRemark(cellString(cell(row, col, "备注")));

                LocalDate birth = birthOfIdCard(idCard);
                if (birth != null) {
                    int age = ageFromBirth(birth);
                    g.setBirthDate(birth);
                    g.setAge(age);
                    if (isBlank(g.getAgeCategory())) g.setAgeCategory(categoryOfAge(age));
                }
                if (isBlank(g.getGaolingStatus())) g.setGaolingStatus("正常");

                try {
                    GaolingInfo exist = gaolingInfoMapper.findByIdCard(idCard);
                    if (exist == null) {
                        try { roleSyncService.assertNotDead(idCard, "高龄补贴"); }
                        catch (IllegalArgumentException deadEx) { skipped++; continue; }
                        if (gaolingInfoMapper.insert(g) > 0) inserted++;
                        else skipped++;
                    } else {
                        gaolingInfoMapper.update(g);
                        skipped++;
                    }
                    cardStatus.put(idCard, g.getGaolingStatus());
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + idCard + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }

        for (Map.Entry<String, String> en : cardStatus.entrySet()) {
            syncGaolingRole(en.getKey(), en.getValue());
        }
        Map<String, Object> r = new HashMap<>();
        r.put("total", total); r.put("inserted", inserted); r.put("skipped", skipped); r.put("failed", failed); r.put("errors", errors);
        return r;
    }

    // ===== 导入辅助（POI 单元格读取 + 身份证推生日/年龄，与前端 idCard.js 同口径）=====
    private Cell cell(Row row, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        return (i == null || i < 0) ? null : row.getCell(i);
    }
    private static boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }

    private String cellString(Cell cell) {
        if (cell == null) return null;
        switch (cell.getCellType()) {
            case STRING: return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                double d = cell.getNumericCellValue();
                return (d == Math.rint(d)) ? String.valueOf((long) d) : String.valueOf(d);
            case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try { return cell.getStringCellValue(); }
                catch (Exception e) { return String.valueOf(cell.getNumericCellValue()); }
            default: return null;
        }
    }
    private BigDecimal cellDecimal(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return new BigDecimal(s.trim().replace(",", "")); } catch (Exception e) { return null; }
    }
    private LocalDate cellDate(Cell cell) {
        return com.hp.house.util.ExcelDateUtil.fromCell(cell);
    }
    private static LocalDate birthOfIdCard(String id) {
        String v = id == null ? null : id.trim();
        if (v == null) return null;
        int y, m, d;
        try {
            if (v.length() == 18)      { y = Integer.parseInt(v.substring(6, 10));  m = Integer.parseInt(v.substring(10, 12)); d = Integer.parseInt(v.substring(12, 14)); }
            else if (v.length() == 15) { y = 1900 + Integer.parseInt(v.substring(6, 8)); m = Integer.parseInt(v.substring(8, 10)); d = Integer.parseInt(v.substring(10, 12)); }
            else return null;
        } catch (Exception e) { return null; }
        if (m < 1 || m > 12 || d < 1 || d > 31) return null;
        try { return LocalDate.of(y, m, d); } catch (Exception e) { return null; }
    }
    private static int ageFromBirth(LocalDate b) {
        LocalDate now = LocalDate.now();
        int age = now.getYear() - b.getYear();
        if (now.getMonthValue() < b.getMonthValue()
                || (now.getMonthValue() == b.getMonthValue() && now.getDayOfMonth() < b.getDayOfMonth())) age--;
        return age;
    }
    private static String categoryOfAge(int age) {
        if (age >= 100) return "100岁以上";
        if (age >= 90)  return "90-99岁";
        if (age >= 80)  return "80-89岁";
        return "";
    }
}