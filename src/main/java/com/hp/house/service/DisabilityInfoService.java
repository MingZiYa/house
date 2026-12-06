package com.hp.house.service;

import com.hp.house.entity.DisabilityInfo;
import com.hp.house.entity.Household;
import com.hp.house.mapper.DisabilityInfoMapper;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

@Service
public class DisabilityInfoService {

    @Autowired private DisabilityInfoMapper disabilityInfoMapper;
    @Autowired private RoleSyncService roleSyncService;
    @Autowired private HouseholdMapper householdMapper;

    /** 重度（一、二级）。如某省把三四级智力/精神也纳入护理，改这个集合即可。 */
    private static final Set<String> SEVERE_LEVELS = new HashSet<>(Arrays.asList("一级", "二级"));

    private boolean isSevere(String level) { return level != null && SEVERE_LEVELS.contains(level.trim()); }
    /** 重残标签意义上的「残疾成立」：只要不是注销/吊销都算（过期/到期仅是需换证，残疾仍在）；未填状态默认成立。 */
    private boolean zhongcanHolds(String st) {
        if (st == null) return true;
        String s = st.trim();
        return !(s.contains("注销") || s.contains("吊销"));
    }

    /** 联动居民「重残」标签：残疾成立（非注销/吊销） 且 一二级 */
    private void syncZhongcanRole(String idCard, String level, String status) {
        if (idCard == null || idCard.isEmpty()) return;
        roleSyncService.syncBooleanRole(idCard, "重残", zhongcanHolds(status) && isSevere(level),
                Household::getIsZhongcan, (h, v) -> h.setIsZhongcan(v));
    }

    @Transactional
    public List<Map<String, Object>> recalcRoles() {
        // 以名单为准全量对账 is_zhongcan
        Household probe; // 触发集合用
        java.util.Set<String> severeActive = new java.util.HashSet<>();
        for (DisabilityInfo d : disabilityInfoMapper.findAll()) {
            if (d.getIdCard() != null && zhongcanHolds(d.getCertifyStatus()) && isSevere(d.getDisabilityLevel()))
                severeActive.add(d.getIdCard());
        }
        return roleSyncService.recalcBooleanRole(severeActive, "重残",
                Household::getIsZhongcan, (h, v) -> h.setIsZhongcan(v));
    }

    public DisabilityInfo findByIdCard(String idCard) { return disabilityInfoMapper.findByIdCard(idCard); }
    public List<DisabilityInfo> findAll() { return disabilityInfoMapper.findAll(); }

    public List<DisabilityInfo> search(String keyword, String category, String level, String status, String group) {
        boolean blank = (keyword == null || keyword.trim().isEmpty()) && isEmpty(category) && isEmpty(level) && isEmpty(status) && isEmpty(group);
        if (blank) return findAll();
        return disabilityInfoMapper.findByConditions(keyword, category, level, status, group);
    }
    private static boolean isEmpty(String s) { return s == null || s.isEmpty(); }

    public Map<String, Object> paged(String keyword, String category, String level, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "d.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<DisabilityInfo> data = disabilityInfoMapper.findPage(keyword, category, level, status, group, sortColumn, sortDir, offset, size);
        long total = disabilityInfoMapper.countByConditions(keyword, category, level, status, group);
        Map<String, Object> summary = disabilityInfoMapper.summaryByConditions(keyword, category, level, status, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "certificateDate": return "d.certificate_date";
            case "validityEnd":     return "d.validity_end";
            case "groupName":       return "h.group_name";
            default:                return null;
        }
    }

    @Transactional
    public int insert(DisabilityInfo d) {
        roleSyncService.assertNotDead(d.getIdCard(), "持证残疾档案");
        int r = disabilityInfoMapper.insert(d);
        if (r > 0) syncZhongcanRole(d.getIdCard(), d.getDisabilityLevel(), d.getCertifyStatus());
        return r;
    }

    @Transactional
    public int update(DisabilityInfo d) {
        int r = disabilityInfoMapper.update(d);
        if (r > 0) {
            DisabilityInfo cur = disabilityInfoMapper.findByIdCard(d.getIdCard());
            if (cur != null) syncZhongcanRole(cur.getIdCard(), cur.getDisabilityLevel(), cur.getCertifyStatus());
        }
        return r;
    }

    @Transactional
    public int deleteByIdCard(String idCard) {
        int r = disabilityInfoMapper.deleteByIdCard(idCard);
        if (r > 0) {
            // 名单里没了 → 若该居民也不再是别的重度来源，摘掉重残标（以名单为唯一权威）
            roleSyncService.syncBooleanRole(idCard, "重残", false,
                    Household::getIsZhongcan, (h, v) -> h.setIsZhongcan(v));
        }
        return r;
    }

    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        int total = 0, inserted = 0, skipped = 0, failed = 0;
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
                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                total++;
                idCard = idCard.trim();

                DisabilityInfo d = new DisabilityInfo();
                d.setIdCard(idCard);
                d.setDisabilityNo(cellString(row.getCell(intOrNeg(col.get("残疾证号")))));
                d.setDisabilityCategory(cellString(row.getCell(intOrNeg(col.get("残疾类别")))));
                d.setDisabilityLevel(cellString(row.getCell(intOrNeg(col.get("残疾等级")))));
                d.setCertificateDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("发证日期")))));
                d.setValidityEnd(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("有效期止")))));
                d.setCertifyStatus(cellString(row.getCell(intOrNeg(col.get("持证状态")))));
                d.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));
                try {
                    if (disabilityInfoMapper.insert(d) > 0) {
                        inserted++;
                        syncZhongcanRole(d.getIdCard(), d.getDisabilityLevel(), d.getCertifyStatus());
                    } else {
                        skipped++;
                    }
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + idCard + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }
        Map<String, Object> r = new HashMap<>();
        r.put("total", total); r.put("inserted", inserted); r.put("skipped", skipped); r.put("failed", failed); r.put("errors", errors);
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
}