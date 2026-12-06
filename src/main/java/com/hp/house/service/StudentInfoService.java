package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.StudentInfo;
import com.hp.house.mapper.StudentInfoMapper;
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
public class StudentInfoService {

    @Autowired private StudentInfoMapper studentInfoMapper;
    @Autowired private RoleSyncService roleSyncService;

    private static final String IN_SCHOOL = "在读";
    private boolean inSchool(String status) { return status != null && status.trim().equals(IN_SCHOOL); }

    /** 联动「大学生」标签：该人只要存在任意“在读”学历行就挂标，全部非在读则摘标 */
    private void syncCollegeRole(String idCard) {
        if (idCard == null || idCard.isEmpty()) return;
        boolean active = false;
        List<StudentInfo> rows = studentInfoMapper.listByIdCard(idCard);
        if (rows != null) {
            for (StudentInfo s : rows) {
                if (inSchool(s.getStudyStatus())) { active = true; break; }
            }
        }
        roleSyncService.syncBooleanRole(idCard, "大学生", active,
                Household::getIsCollege, (h, v) -> h.setIsCollege(v));
    }

    @Transactional
    public List<Map<String, Object>> recalcRoles() {
        Set<String> active = new HashSet<>();
        for (StudentInfo s : studentInfoMapper.findAll()) {
            if (s.getIdCard() == null || s.getIdCard().isEmpty()) continue;
            if (inSchool(s.getStudyStatus())) active.add(s.getIdCard());
        }
        return roleSyncService.recalcBooleanRole(active, "大学生",
                Household::getIsCollege, (h, v) -> h.setIsCollege(v));
    }

    public List<StudentInfo> listByIdCard(String idCard) { return studentInfoMapper.listByIdCard(idCard); }
    public List<StudentInfo> findAll() { return studentInfoMapper.findAll(); }

    /** 顶部待办：毕业预警（某阶段在读且入学已满 4 年） */
    public Map<String, Object> warnings() {
        List<Map<String, Object>> graduating = studentInfoMapper.findGraduateWarnings();
        Map<String, Object> r = new HashMap<>();
        r.put("graduating", graduating);
        r.put("graduatingCount", graduating.size());
        return r;
    }

    public List<StudentInfo> search(String keyword, String eduLevel, String status, String group) {
        boolean blank = isEmpty(keyword) && isEmpty(eduLevel) && isEmpty(status) && isEmpty(group);
        if (blank) return findAll();
        return studentInfoMapper.findByConditions(keyword, eduLevel, status, group);
    }
    private static boolean isEmpty(String s) { return s == null || s.trim().isEmpty(); }

    public Map<String, Object> paged(String keyword, String eduLevel, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "c.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<StudentInfo> data = studentInfoMapper.findPage(keyword, eduLevel, status, group, sortColumn, sortDir, offset, size);
        long total = studentInfoMapper.countByConditions(keyword, eduLevel, status, group);
        Map<String, Object> summary = studentInfoMapper.summaryByConditions(keyword, eduLevel, status, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "enrollYear": return "c.enroll_year";
            case "groupName":  return "h.group_name";
            default:           return null;
        }
    }

    @Transactional
    public int insert(StudentInfo s) {
        roleSyncService.assertNotDead(s.getIdCard(), "大学生学历档案");
        int r = studentInfoMapper.insert(s);
        if (r > 0) {
            if (inSchool(s.getStudyStatus())) {
                studentInfoMapper.demoteOtherInSchool(s.getIdCard(), s.getId());
            }
            syncCollegeRole(s.getIdCard());
        }
        return r;
    }

    @Transactional
    public int updateById(StudentInfo s) {
        int r = studentInfoMapper.updateById(s);
        if (r > 0) {
            String idCard = s.getIdCard();
            if (idCard == null || idCard.isEmpty()) {
                StudentInfo db = studentInfoMapper.findById(s.getId());
                if (db != null) idCard = db.getIdCard();
            }
            if (inSchool(s.getStudyStatus())) {
                studentInfoMapper.demoteOtherInSchool(idCard, s.getId());
            }
            syncCollegeRole(idCard);
        }
        return r;
    }

    @Transactional
    public int deleteById(Long id) {
        StudentInfo rec = studentInfoMapper.findById(id);
        int r = studentInfoMapper.deleteById(id);
        if (r > 0 && rec != null) syncCollegeRole(rec.getIdCard());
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

                StudentInfo s = new StudentInfo();
                s.setIdCard(idCard.trim());
                s.setRegion(cellString(row.getCell(intOrNeg(col.get("所在地区")))));
                s.setSchool(cellString(row.getCell(intOrNeg(col.get("所在学校")))));
                s.setMajor(cellString(row.getCell(intOrNeg(col.get("专业")))));
                s.setEduLevel(cellString(row.getCell(intOrNeg(col.get("学历层次")))));
                s.setEnrollYear(cellString(row.getCell(intOrNeg(col.get("入学年份")))));
                BigDecimal len = cellDecimal(row.getCell(intOrNeg(col.get("学制"))));
                s.setStudyLength(len == null ? null : len.intValue());
                s.setStudyStatus(cellString(row.getCell(intOrNeg(col.get("在读状态")))));
                s.setGraduateYear(cellString(row.getCell(intOrNeg(col.get("毕业年份")))));
                s.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));
                try {
                    if (studentInfoMapper.insert(s) > 0) {
                        inserted++;
                        syncCollegeRole(s.getIdCard());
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

    private BigDecimal cellDecimal(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return new BigDecimal(s.trim().replace(",", "")); } catch (Exception e) { return null; }
    }
}