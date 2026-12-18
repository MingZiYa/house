package com.hp.house.service;

import com.hp.house.entity.ChildInfo;
import com.hp.house.entity.Household;
import com.hp.house.mapper.ChildInfoMapper;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@Service
public class ChildInfoService {

    @Autowired private ChildInfoMapper childInfoMapper;
    @Autowired private RoleSyncService roleSyncService;
    @Autowired private HouseholdMapper householdMapper;

    private static final String GU = "孤儿";
    private static final String WF = "事实无人抚养";

    /** 发放状态严格「正常」才在册（已成年退出/停发/空 都不算） */
    private boolean inForce(String st) { return st != null && st.trim().equals("正常"); }

    /** 联动居民两个标签：孤儿→is_guer，事实无人抚养→is_wfry */
    private void syncBothRoles(String idCard, String category, String status) {
        boolean on = inForce(status);
        roleSyncService.syncBooleanRole(idCard, "孤儿", on && GU.equals(category),
                Household::getIsGuer, (h, v) -> h.setIsGuer(v));
        roleSyncService.syncBooleanRole(idCard, "事实无人抚养", on && WF.equals(category),
                Household::getIsWfry, (h, v) -> h.setIsWfry(v));
    }

    @Transactional
    public List<Map<String, Object>> recalcRoles() {
        Set<String> guActive = new HashSet<>();
        Set<String> wfActive = new HashSet<>();
        for (ChildInfo c : childInfoMapper.findAll()) {
            if (c.getIdCard() == null || c.getIdCard().isEmpty()) continue;
            if (!inForce(c.getSubsidyStatus())) continue;
            if (GU.equals(c.getChildCategory())) guActive.add(c.getIdCard());
            else if (WF.equals(c.getChildCategory())) wfActive.add(c.getIdCard());
        }
        List<Map<String, Object>> diffs = new ArrayList<>();
        diffs.addAll(roleSyncService.recalcBooleanRole(guActive, "孤儿",
                Household::getIsGuer, (h, v) -> h.setIsGuer(v)));
        diffs.addAll(roleSyncService.recalcBooleanRole(wfActive, "事实无人抚养",
                Household::getIsWfry, (h, v) -> h.setIsWfry(v)));
        return diffs;
    }

    public ChildInfo findByIdCard(String idCard) { return childInfoMapper.findByIdCard(idCard); }
    public List<ChildInfo> findAll() { return childInfoMapper.findAll(); }

    /** 顶部待办：超龄未退出（在册但已满 18） */
    public Map<String, Object> warnings() {
        List<Map<String, Object>> ageOut = childInfoMapper.findAgeOutWarnings();
        Map<String, Object> r = new HashMap<>();
        r.put("ageOut", ageOut);
        r.put("ageOutCount", ageOut.size());
        return r;
    }

    public List<ChildInfo> search(String keyword, String category, String status, String group) {
        boolean blank = isEmpty(keyword) && isEmpty(category) && isEmpty(status) && isEmpty(group);
        if (blank) return findAll();
        return childInfoMapper.findByConditions(keyword, category, status, group);
    }
    private static boolean isEmpty(String s) { return s == null || s.trim().isEmpty(); }

    public Map<String, Object> paged(String keyword, String category, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "c.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<ChildInfo> data = childInfoMapper.findPage(keyword, category, status, group, sortColumn, sortDir, offset, size);
        long total = childInfoMapper.countByConditions(keyword, category, status, group);
        Map<String, Object> summary = childInfoMapper.summaryByConditions(keyword, category, status, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "approvalDate":    return "c.approval_date";
            case "subsidyStandard": return "c.subsidy_standard";
            case "groupName":       return "h.group_name";
            default:                return null;
        }
    }

    @Transactional
    public int insert(ChildInfo c) {
        roleSyncService.assertNotDead(c.getIdCard(), "儿童档案");
        int r = childInfoMapper.insert(c);
        if (r > 0) syncBothRoles(c.getIdCard(), c.getChildCategory(), c.getSubsidyStatus());
        return r;
    }

    @Transactional
    public int update(ChildInfo c) {
        int r = childInfoMapper.update(c);
        if (r > 0) {
            ChildInfo cur = childInfoMapper.findByIdCard(c.getIdCard());
            if (cur != null) syncBothRoles(cur.getIdCard(), cur.getChildCategory(), cur.getSubsidyStatus());
        }
        return r;
    }

    @Transactional
    public int deleteByIdCard(String idCard) {
        int r = childInfoMapper.deleteByIdCard(idCard);
        if (r > 0) syncBothRoles(idCard, null, "停发"); // 删除后两个儿童标签一并摘除
        return r;
    }

    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        List<Map<String, String>> overwriteList = new ArrayList<>();
        List<Map<String, String>> skipList = new ArrayList<>();
        int total = 0, inserted = 0, updated = 0, skipped = 0, failed = 0;
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                return buildImportResult(0, 0, 0, 0, 0, errors, overwriteList, skipList);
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
                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                total++;

                // 展示用：反查 household 拿姓名（Excel 没填的情况）
                String excelName = cellString(row.getCell(intOrNeg(col.get("姓名"))));
                String displayName = (excelName != null && !excelName.trim().isEmpty())
                        ? excelName.trim()
                        : (householdMapper.findByIdCard(idCard.trim()) != null
                            ? householdMapper.findByIdCard(idCard.trim()).getName() : "");

                ChildInfo c = new ChildInfo();
                c.setIdCard(idCard.trim());
                c.setChildCategory(cellString(row.getCell(intOrNeg(col.get("儿童类别")))));
                c.setParentsSituation(cellString(row.getCell(intOrNeg(col.get("父母认定情形")))));
                c.setFosterType(cellString(row.getCell(intOrNeg(col.get("抚育方式")))));
                c.setGuardianName(cellString(row.getCell(intOrNeg(col.get("监护人")))));
                c.setGuardianPhone(cellString(row.getCell(intOrNeg(col.get("监护人电话")))));
                c.setApprovalDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("认定日期")))));
                c.setSubsidyStandard(cellDecimal(row.getCell(intOrNeg(col.get("补贴标准")))));
                c.setSubsidyStatus(cellString(row.getCell(intOrNeg(col.get("发放状态")))));
                c.setExitDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("退出日期")))));
                c.setSchoolStatus(cellString(row.getCell(intOrNeg(col.get("就读状态")))));
                c.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));
                try {
                    ChildInfo existing = childInfoMapper.findByIdCard(c.getIdCard());
                    if (existing != null) {
                        // 已存在 → 覆盖更新
                        c.setId(existing.getId());
                        if (childInfoMapper.update(c) > 0) {
                            updated++;
                            syncBothRoles(c.getIdCard(), c.getChildCategory(), c.getSubsidyStatus());
                            if (overwriteList.size() < 50) {
                                Map<String, String> item = new LinkedHashMap<>();
                                item.put("lineNo", String.valueOf(lineNo));
                                item.put("idCard", idCard.trim());
                                item.put("name", displayName);
                                item.put("category", c.getChildCategory() != null ? c.getChildCategory() : "");
                                item.put("status", c.getSubsidyStatus() != null ? c.getSubsidyStatus() : "");
                                item.put("reason", "已有档案，已覆盖更新");
                                overwriteList.add(item);
                            }
                        } else {
                            skipped++;
                            addSkipItem(skipList, lineNo, idCard, displayName, c, "更新失败");
                        }
                    } else {
                        // 不存在 → 新增
                        if (childInfoMapper.insert(c) > 0) {
                            inserted++;
                            syncBothRoles(c.getIdCard(), c.getChildCategory(), c.getSubsidyStatus());
                        } else {
                            skipped++;
                            addSkipItem(skipList, lineNo, idCard, displayName, c, "新增失败");
                        }
                    }
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + idCard + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }
        return buildImportResult(total, inserted, updated, skipped, failed, errors, overwriteList, skipList);
    }

    private void addSkipItem(List<Map<String, String>> skipList, int lineNo, String idCard,
                              String name, ChildInfo c, String reason) {
        if (skipList.size() >= 50) return;
        Map<String, String> item = new LinkedHashMap<>();
        item.put("lineNo", String.valueOf(lineNo));
        item.put("idCard", idCard.trim());
        item.put("name", name);
        item.put("category", c.getChildCategory() != null ? c.getChildCategory() : "");
        item.put("status", c.getSubsidyStatus() != null ? c.getSubsidyStatus() : "");
        item.put("reason", reason);
        skipList.add(item);
    }

    private Map<String, Object> buildImportResult(int total, int inserted, int updated, int skipped,
                                                   int failed, List<String> errors,
                                                   List<Map<String, String>> overwriteList,
                                                   List<Map<String, String>> skipList) {
        Map<String, Object> r = new HashMap<>();
        r.put("total", total);
        r.put("inserted", inserted);
        r.put("updated", updated);
        r.put("skipped", skipped);
        r.put("failed", failed);
        r.put("errors", errors);
        r.put("overwriteTotal", updated);
        r.put("overwriteList", overwriteList);
        r.put("skipTotal", skipped);
        r.put("skipList", skipList);
        return r;
    }

    private int intOrNeg(Integer idx) { return idx == null ? -1 : idx; }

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
}