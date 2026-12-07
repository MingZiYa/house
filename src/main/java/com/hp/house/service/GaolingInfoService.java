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
    @Autowired private com.hp.house.mapper.FamilyRelationMapper familyRelationMapper;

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

    /** 按身份证取户籍档案（family-candidates 接口用） */
    public Household findHouseholdByIdCard(String idCard) {
        return householdMapper.findByIdCard(idCard);
    }

    /** 按户号取整户成员（family-candidates 接口用） */
    public java.util.List<Household> findHouseholdByNo(String householdNo) {
        if (householdNo == null || householdNo.isBlank()) return java.util.Collections.emptyList();
        return householdMapper.findByHouseholdNo(householdNo);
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

    // ========== 高龄补贴申领表 Word 填充 ==========

    /**
     * 组装高龄补贴申领表 docx 模板需要的所有字段。
     * 返回 Map 对应模板里的 {{xxx}} 占位符：
     *   name, gender, birthYear, birthMonth, birthDay,
     *   groupName, bankAccount, address, phone,
     *   familyName, familyRelation  （单个家庭成员：同户排除本人后取第一位非户主）
     */
    public Map<String, Object> buildApplicationData(String idCard) {
        Map<String, Object> data = new HashMap<>();
        GaolingInfo g = gaolingInfoMapper.findByIdCard(idCard);
        if (g == null) {
            throw new IllegalArgumentException("未找到该高龄补贴记录：" + idCard);
        }
        // 户籍档案（兜底 gender / fullAddress）
        Household hh = householdMapper.findByIdCard(idCard);

        // ---- 基础字段 ----
        data.put("name", nvl(g.getHouseholdName()));
        // gender：户籍档案优先，兜底身份证推算
        String gender = (hh != null && hh.getGender() != null && !hh.getGender().isBlank())
                ? hh.getGender() : sexOfIdCard(idCard);
        data.put("gender", gender);

        // 出生年月日拆分
        LocalDate bd = g.getBirthDate();
        if (bd == null) bd = birthOfIdCard(idCard);
        if (bd != null) {
            data.put("birthYear", String.valueOf(bd.getYear()));
            data.put("birthMonth", String.format("%02d", bd.getMonthValue()));
            data.put("birthDay", String.format("%02d", bd.getDayOfMonth()));
        } else {
            data.put("birthYear", ""); data.put("birthMonth", ""); data.put("birthDay", "");
        }

        data.put("groupName", nvl(g.getGroupName()));
        data.put("bankAccount", nvl(g.getBankAccount()));
        data.put("bankName", nvl(g.getBankName()));

        // 住址：高龄表已有值优先，否则兜底户籍档案的 fullAddress
        String addr = nvl(g.getAddress());
        if (addr.isEmpty() && hh != null) addr = nvl(hh.getFullAddress());
        data.put("address", addr);

        // ---- 家庭成员联系人 ----
        // 1) 优先用高龄表上已保存的值（经办人手动选过的）
        String familyName = nvl(g.getFamilyMemberName());
        String familyRelation = nvl(g.getFamilyMemberRelation());
        // 2) 自动匹配：同户 → family_relation 跨户亲属
        if (familyName.isEmpty()) {
            String[] picked = autoPickFamily(idCard, g);
            familyName = picked[0];
            familyRelation = picked[1];
        }
        data.put("familyName", familyName);
        data.put("familyRelation", familyRelation);

        // 电话：申请人高龄表 → 申请人户籍档案 → 联系人（按身份证精确查）
        String phone = nvl(g.getContactPhone());
        if (phone.isEmpty() && hh != null) phone = nvl(hh.getPhone());
        if (phone.isEmpty()) {
            // 优先用已存的联系人身份证（精确），没有再按姓名模糊搜
            String contactId = nvl(g.getFamilyMemberIdCard());
            if (!contactId.isEmpty()) {
                Household contact = householdMapper.findByIdCard(contactId);
                if (contact != null) phone = nvl(contact.getPhone());
            }
            if (phone.isEmpty() && !familyName.isEmpty()) {
                Household contact = householdMapper.findByNameOrIdCard(familyName)
                        .stream().filter(c -> c.getPhone() != null && !c.getPhone().isBlank())
                        .findFirst().orElse(null);
                if (contact != null) phone = contact.getPhone().trim();
            }
        }
        data.put("phone", phone);

        // ---- 审批日期拆分（没填就用今天） ----
        LocalDate ad = g.getApprovalDate() != null ? g.getApprovalDate() : LocalDate.now();
        data.put("approvalYear", String.valueOf(ad.getYear()));
        data.put("approvalMonth", String.format("%02d", ad.getMonthValue()));
        data.put("approvalDay", String.format("%02d", ad.getDayOfMonth()));

        return data;
    }

    /**
     * 自动挑选一个家庭成员联系人。
     * 优先级：①同户其他成员 → ②同村组直系亲属（户口不在同户但有关系的）
     * @return String[0]=姓名, String[1]=与申请人关系；都找不到则返回 {"", ""}
     */
    private String[] autoPickFamily(String idCard, GaolingInfo g) {
        // ① 同户号其他成员（排除死亡的）
        String householdNo = g.getHouseholdNo();
        if (householdNo != null && !householdNo.isBlank()) {
            List<Household> members = householdMapper.findByHouseholdNo(householdNo);
            for (Household m : members) {
                if (idCard.equals(m.getIdCard())) continue;
                if (m.getName() == null || m.getName().isBlank()) continue;
                if (isDead(m.getDeathDate(), m.getStatus())) continue;
                return new String[]{m.getName(), nvl(m.getRelation())};
            }
        }
        // ② family_relation 表：跨户亲属（双向匹配，排除死亡）
        List<Map<String, Object>> rels = familyRelationMapper.findByCard(idCard);
        for (Map<String, Object> r : rels) {
            boolean isASelf = idCard.equals(r.get("aIdCard"));
            String otherName = isASelf ? (String) r.get("bName") : (String) r.get("aName");
            if (otherName == null || otherName.isBlank()) continue;
            // 取另一方的死亡指标
            Object deathDate = isASelf ? r.get("bDeathDate") : r.get("aDeathDate");
            String status = nvl(isASelf ? (String) r.get("bStatus") : (String) r.get("aStatus"));
            if (isDead(deathDate, status)) continue;
            // 关键：本人是 A 侧直接用 rel，本人是 B 侧要 reverseOf 反转
            String rawRel = nvl((String) r.get("rel"));
            String rel;
            if (isASelf) {
                rel = rawRel;  // B 是 A(本人) 的 rawRel
            } else {
                rel = com.hp.house.service.FamilyRelationService.reverseOf(
                        rawRel,
                        nvl((String) r.get("aGender")),
                        (String) r.get("aIdCard")
                );
            }
            return new String[]{otherName, rel};
        }
        return new String[]{"", ""};
    }

    /** family-candidates 接口用：查 family_relation 表的跨户亲属列表（排除死亡 + 关系反转） */
    public java.util.List<java.util.Map<String, String>> findFamilyRelatives(String idCard) {
        java.util.List<java.util.Map<String, String>> out = new java.util.ArrayList<>();
        if (idCard == null || idCard.length() < 15) return out;
        List<Map<String, Object>> rels = familyRelationMapper.findByCard(idCard);
        for (Map<String, Object> r : rels) {
            boolean isASelf = idCard.equals(r.get("aIdCard"));
            String otherId = isASelf ? (String) r.get("bIdCard") : (String) r.get("aIdCard");
            String otherName = isASelf ? (String) r.get("bName") : (String) r.get("aName");
            if (otherName == null || otherName.isBlank()) continue;
            Object deathDate = isASelf ? r.get("bDeathDate") : r.get("aDeathDate");
            String status = nvl(isASelf ? (String) r.get("bStatus") : (String) r.get("aStatus"));
            if (isDead(deathDate, status)) continue;
            // 关系反转
            String rawRel = nvl((String) r.get("rel"));
            String rel = isASelf ? rawRel : com.hp.house.service.FamilyRelationService.reverseOf(
                    rawRel, nvl((String) r.get("aGender")), (String) r.get("aIdCard"));
            java.util.Map<String, String> item = new java.util.HashMap<>();
            item.put("name", otherName);
            item.put("relation", rel);
            item.put("idCard", otherId == null ? "" : otherId);
            out.add(item);
        }
        return out;
    }

    /** 判断是否已死亡：deathDate 不为空 OR status 含死亡字样 */
    private static boolean isDead(Object deathDate, String status) {
        if (deathDate != null) return true;
        if (status != null && status.contains("死亡")) return true;
        return false;
    }

    private static String nvl(String s) { return s == null ? "" : s.trim(); }

    private static String sexOfIdCard(String id) {
        if (id == null) return "";
        String v = id.trim();
        int g;
        try {
            if (v.length() == 18)      g = Character.getNumericValue(v.charAt(16));
            else if (v.length() == 15) g = Character.getNumericValue(v.charAt(14));
            else return "";
        } catch (Exception e) { return ""; }
        return g % 2 == 1 ? "男" : "女";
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
        GaolingInfo old = gaolingInfoMapper.findByIdCard(gaolingInfo.getIdCard());

        String st = gaolingInfo.getGaolingStatus();
        if ("停发".equals(st) && gaolingInfo.getEndDate() == null) {
            gaolingInfo.setEndDate(LocalDate.now());
        }
        if ("正常".equals(st) && gaolingInfo.getApprovalDate() == null) {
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