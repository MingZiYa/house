package com.hp.house.service;

import com.hp.house.entity.EmploymentInfo;
import com.hp.house.entity.Household;
import com.hp.house.entity.StudentInfo;
import com.hp.house.mapper.EmploymentInfoMapper;
import com.hp.house.mapper.StudentInfoMapper;
import com.hp.house.mapper.HouseholdMapper;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class EmploymentInfoService {

    @Autowired private EmploymentInfoMapper employmentInfoMapper;
    @Autowired private RoleSyncService roleSyncService;
    @Autowired private StudentInfoMapper studentInfoMapper;
    @Autowired private HouseholdMapper householdMapper;

    private static final int MIN_AGE = 16, MAX_AGE = 63;

    /** 就业状态二元：仅“已就业”算在册就业（挂标） */
    private boolean isEmployed(String status) { return status != null && status.trim().equals("已就业"); }

    /** 由身份证推算周岁；非法返回 null */
    private static Integer ageFromIdCard(String idCard) {
        if (idCard == null) return null;
        String s = idCard.trim();
        int y, m, d;
        try {
            if (s.length() == 18) { y = Integer.parseInt(s.substring(6, 10)); m = Integer.parseInt(s.substring(10, 12)); d = Integer.parseInt(s.substring(12, 14)); }
            else if (s.length() == 15) { y = 1900 + Integer.parseInt(s.substring(6, 8)); m = Integer.parseInt(s.substring(8, 10)); d = Integer.parseInt(s.substring(10, 12)); }
            else return null;
        } catch (Exception ex) { return null; }
        java.time.LocalDate b;
        try { b = java.time.LocalDate.of(y, m, d); } catch (Exception ex) { return null; }
        java.time.LocalDate now = java.time.LocalDate.now();
        int age = now.getYear() - b.getYear();
        if (now.getMonthValue() < b.getMonthValue()
            || (now.getMonthValue() == b.getMonthValue() && now.getDayOfMonth() < b.getDayOfMonth())) age--;
        return (age >= 0 && age <= 150) ? age : null;
    }

    /** 就业登记范围 16-63 岁 */
    private void checkAge(String idCard) {
        Integer age = ageFromIdCard(idCard);
        if (age != null && (age < MIN_AGE || age > MAX_AGE))
            throw new IllegalArgumentException("就业登记年龄需在 " + MIN_AGE + "-" + MAX_AGE + " 岁之间，当前 " + age + " 岁不符");
    }

    /** 是否存在“在读”大学生学历行 */
    private boolean isInSchoolCollege(String idCard) {
        if (idCard == null || idCard.isEmpty()) return false;
        List<StudentInfo> rows = studentInfoMapper.listByIdCard(idCard);
        if (rows != null) {
            for (StudentInfo s : rows) {
                if (s.getStudyStatus() != null && s.getStudyStatus().trim().equals("在读")) return true;
            }
        }
        return false;
    }

    /** 在读大学生不得登记为“已就业”；并做 16-63 岁校验 */
    private void checkEmploymentRule(String idCard, String status) {
        checkAge(idCard);
        if (isInSchoolCollege(idCard) && status != null && status.trim().equals("已就业"))
            throw new IllegalArgumentException("该人员为在读大学生，只能登记为未就业");
    }

    /** 供前端身份证实时校验：是否在读大学生、推算年龄、按身份证从居民表带出姓名 */
    public Map<String, Object> guard(String idCard) {
        Map<String, Object> r = new HashMap<>();
        r.put("inSchool", isInSchoolCollege(idCard));
        r.put("age", ageFromIdCard(idCard));
        String card = idCard == null ? "" : idCard.trim();
        Household h = card.isEmpty() ? null : householdMapper.findByIdCard(card);
        r.put("found", h != null);
        r.put("name", h != null ? h.getName() : null);
        // 就业表是否已存在该身份证：供新增时实时提示（编辑场景前端用 !form.id 屏蔽，不受影响）
        r.put("exists", !card.isEmpty() && employmentInfoMapper.findByIdCard(card) != null);
        return r;
    }

    /** 在读大学生不得登记就业 */
    private void checkNotStudent(String idCard) {
        if (isInSchoolCollege(idCard))
            throw new IllegalArgumentException("该人员为在读大学生，不能登记就业信息");
    }

    /**
     * 联动「已就业」标签：该人当前就业行状态属已就业集合则挂标，否则摘标。
     * ★ 额外排除死亡人员：居民被标成死亡后，其历史就业行仍然留在台账里（删除走的是另一条路），
     *   若只看 employment_status 就会给死者挂上「已就业」并置 is_employed=1。
     *   这里只影响「标签」，不改动就业台账本身 —— 纠错仍然靠编辑记录，不给死者凭空造数据。
     */
    private void syncEmployedRole(String idCard) {
        if (idCard == null || idCard.isEmpty()) return;
        EmploymentInfo e = employmentInfoMapper.findByIdCard(idCard);
        boolean active = e != null && isEmployed(e.getEmploymentStatus()) && !roleSyncService.isDead(idCard);
        roleSyncService.syncBooleanRole(idCard, "已就业", active,
                Household::getIsEmployed, (h, v) -> h.setIsEmployed(v));
    }

    @Transactional
    public List<Map<String, Object>> recalcRoles() {
        // 一次取全部死者：这里原来是逐行判 isEmployed 就往 active 里塞，
        // 死者只要有历史就业行就会被重新挂标，改上面 syncEmployedRole 也白改。
        Set<String> deadCards = roleSyncService.deadIdCards();
        Set<String> active = new HashSet<>();
        for (EmploymentInfo e : employmentInfoMapper.findAll()) {
            if (e.getIdCard() == null || e.getIdCard().isEmpty()) continue;
            if (deadCards.contains(e.getIdCard().trim())) continue;
            if (isEmployed(e.getEmploymentStatus())) active.add(e.getIdCard());
        }
        return roleSyncService.recalcBooleanRole(active, "已就业",
                Household::getIsEmployed, (h, v) -> h.setIsEmployed(v));
    }

    public EmploymentInfo findByIdCard(String idCard) { return employmentInfoMapper.findByIdCard(idCard); }
    public List<EmploymentInfo> findAll() { return employmentInfoMapper.findAll(); }

    public List<EmploymentInfo> search(String keyword, String status, String workType, String group) {
        boolean blank = isEmpty(keyword) && isEmpty(status) && isEmpty(workType) && isEmpty(group);
        if (blank) return findAll();
        return employmentInfoMapper.findByConditions(keyword, status, workType, group);
    }
    private static boolean isEmpty(String s) { return s == null || s.trim().isEmpty(); }

    public Map<String, Object> paged(String keyword, String status, String workType, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "c.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<EmploymentInfo> data = employmentInfoMapper.findPage(keyword, status, workType, group, sortColumn, sortDir, offset, size);
        long total = employmentInfoMapper.countByConditions(keyword, status, workType, group);
        Map<String, Object> summary = employmentInfoMapper.summaryByConditions(keyword, status, workType, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "startDate": return "c.start_date";
            case "monthlyIncome": return "c.monthly_income";
            case "groupName":  return "h.group_name";
            default:           return null;
        }
    }

    /** 状态归一化：未就业清空明细，已就业清空未就业原因；单位职工强制缴纳社保 */
    private void normalize(EmploymentInfo e) {
        String st = trim(e.getEmploymentStatus());
        if ("未就业".equals(st)) {
            e.setWorkType(null); e.setWorkArea(null); e.setIndustry(null); e.setEmployer(null);
            e.setOccupation(null); e.setRegion(null); e.setStartDate(null); e.setEndDate(null);
            e.setMonthlyIncome(null); e.setSocialSecurity(null);
        } else if ("已就业".equals(st)) {
            e.setUnemployedReason(null);
            if ("单位职工".equals(trim(e.getWorkType()))) e.setSocialSecurity(1);
        }
    }

    @Transactional
    public int insert(EmploymentInfo e) {
        roleSyncService.assertNotDead(e.getIdCard(), "就业登记");   // 死亡优先于年龄报错：死者不该先看到「16-63 岁不符」
        if (employmentInfoMapper.findByIdCard(e.getIdCard()) != null)
            throw new IllegalArgumentException("该身份证已登记过就业信息，不能重复新增，请直接在列表中修改原记录");
        checkEmploymentRule(e.getIdCard(), e.getEmploymentStatus());
        normalize(e);
        int r = employmentInfoMapper.insert(e);
        if (r > 0) syncEmployedRole(e.getIdCard());
        return r;
    }

    @Transactional
    public int updateById(EmploymentInfo e) {
        String idCard = e.getIdCard();
        if (idCard == null || idCard.isEmpty()) {
            EmploymentInfo db = employmentInfoMapper.findById(e.getId());
            if (db != null) idCard = db.getIdCard();
        }
        checkEmploymentRule(idCard, e.getEmploymentStatus());
        normalize(e);
        int r = employmentInfoMapper.updateById(e);
        if (r > 0) syncEmployedRole(idCard);
        return r;
    }

    @Transactional
    public int deleteById(Long id) {
        EmploymentInfo rec = employmentInfoMapper.findById(id);
        int r = employmentInfoMapper.deleteById(id);
        if (r > 0 && rec != null) syncEmployedRole(rec.getIdCard());
        return r;
    }

    /** 导入：一人一行 upsert。身份证已存在→覆盖；否则新增。返回 added/updated 与各跳过计数 */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        int count = 0, added = 0, updated = 0, deadSkipped = 0, ageSkipped = 0, studentSkipped = 0;
        final Set<String> deadCards = roleSyncService.deadIdCards();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) return importResult(0, 0, 0, 0, 0, 0);
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) col.put(name.trim(), i);
            }
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                idCard = idCard.trim();
                // 死亡优先于年龄判定，与 insert 的 assertNotDead 同口径：死者不该先看到「16-63 岁不符」
                if (deadCards.contains(idCard)) { deadSkipped++; continue; }
                Integer age = ageFromIdCard(idCard);
                if (age != null && (age < MIN_AGE || age > MAX_AGE)) { ageSkipped++; continue; }

                EmploymentInfo e = new EmploymentInfo();
                e.setIdCard(idCard);
                e.setEmploymentStatus(cellString(row.getCell(intOrNeg(col.get("就业状态")))));
                e.setUnemployedReason(cellString(row.getCell(intOrNeg(col.get("未就业原因")))));
                e.setWorkType(cellString(row.getCell(intOrNeg(col.get("就业方式")))));
                e.setWorkArea(cellString(row.getCell(intOrNeg(col.get("就业区域")))));
                e.setIndustry(cellString(row.getCell(intOrNeg(col.get("行业")))));
                e.setEmployer(cellString(row.getCell(intOrNeg(col.get("工作单位")))));
                e.setOccupation(cellString(row.getCell(intOrNeg(col.get("职业岗位")))));
                e.setRegion(cellString(row.getCell(intOrNeg(col.get("就业地点")))));
                e.setStartDate(cellDate(row.getCell(intOrNeg(col.get("起始日期")))));
                e.setEndDate(cellDate(row.getCell(intOrNeg(col.get("结束日期")))));
                BigDecimal income = cellDecimal(row.getCell(intOrNeg(col.get("月收入"))));
                e.setMonthlyIncome(income);
                e.setSocialSecurity(cellYesNo(row.getCell(intOrNeg(col.get("是否缴纳社保")))));
                e.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));

                String st = trim(e.getEmploymentStatus());
                if ("已就业".equals(st) && isInSchoolCollege(idCard)) { studentSkipped++; continue; }   // 在读大学生不得已就业

                EmploymentInfo exists = employmentInfoMapper.findByIdCard(idCard);
                normalize(e);
                if (exists != null) {
                    e.setId(exists.getId());
                    employmentInfoMapper.updateById(e);
                    updated++;
                } else {
                    employmentInfoMapper.insert(e);
                    added++;
                }
                syncEmployedRole(idCard);
                count++;
            }
        } catch (Exception ex) {
            throw new IOException("Excel 解析失败: " + ex.getMessage(), ex);
        }
        return importResult(count, added, updated, deadSkipped, ageSkipped, studentSkipped);
    }

    private int intOrNeg(Integer idx) { return idx == null ? -1 : idx; }

    /**
     * 导入结果统一装配：所有计数只从这里出去。
     * 之所以抽出来 —— 上一轮把返回类型由 int 改成 Map 时，漏改了「空表早退」那一处
     * `return 0`，编译直接挂在方法体中间。结构收成一个出口，今后加字段不会再漏。
     * Controller 侧（EmploymentController:489）读的也是这些 key，命名不要改。
     */
    private static Map<String, Object> importResult(int count, int added, int updated,
                                                    int deadSkipped, int ageSkipped, int studentSkipped) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("count", count); r.put("added", added); r.put("updated", updated);
        r.put("deadSkipped", deadSkipped); r.put("ageSkipped", ageSkipped); r.put("studentSkipped", studentSkipped);
        r.put("ageRange", MIN_AGE + "-" + MAX_AGE);
        return r;
    }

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

    /** 兼容 Excel 里的日期单元格（数值型日期 or 文本 yyyy-MM-dd / yyyy/MM/dd） */
    private LocalDate cellDate(Cell cell) {
        if (cell == null) return null;
        try {
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell))
                return cell.getLocalDateTimeCellValue().toLocalDate();
        } catch (Exception ex) { /* 走字符串分支 */ }
        String s = cellString(cell);
        if (s == null) return null;
        s = s.trim().replace('/', '-');
        if (s.isEmpty()) return null;
        if (s.length() > 10) s = s.substring(0, 10);          // 丢弃时间部分
        try { return LocalDate.parse(s); } catch (Exception ex) { return null; }
    }

    private BigDecimal cellDecimal(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return new BigDecimal(s.trim().replace(",", "")); } catch (Exception e) { return null; }
    }

    private Integer cellYesNo(Cell cell) {
        String s = cellString(cell);
        if (s == null) return null;
        s = s.trim().toLowerCase();
        if (s.isEmpty()) return null;
        return (s.equals("是") || s.equals("1") || s.equals("√") || s.equals("y")
                || s.equals("yes") || s.equals("true") || s.equals("有")) ? 1 : 0;
    }

    /** null-safe trim（normalize/checkEmploymentRule 使用） */
    private static String trim(String s) { return s == null ? null : s.trim(); }
}
