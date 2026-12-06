package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.PensionInsurance;
import com.hp.house.mapper.PensionInsuranceMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PensionInsuranceService {

    @Autowired
    private PensionInsuranceMapper pensionInsuranceMapper;

    @Autowired private RoleSyncService roleSyncService;
    // 死亡校验用：养老新增须先确认本人健在（全限定名写法，与 GaolingInfoService 一致，避免漏 import）
    @Autowired private com.hp.house.mapper.HouseholdMapper householdMapper;

    /* ========== 列头/字段映射（导入导出共用，顺序必须一致） ========== */
    public static final String[] PENSION_HEADERS = {
        "身份证号", "姓名", "组别", "参保年度", "养老类型", "社保卡号", "参保状态",
        "缴费金额", "已缴费年限", "累计缴费",
        "基本金额", "个人金额", "月待遇金额",       // ← 三列新序，前两个录入、第三个自动算
        "领取开始日期", "已领取年限",
        "缴费基数", "个人账户余额", "参保地址", "参保单位", "是否贫困户", "是否低保户",
        "政府补贴金额", "备注"
    };

    /** 月待遇金额 = 基本 + 个人（任一非空即重算；都为空则保留原 monthly） */
    private void recomputeMonthlyAmount(PensionInsurance p) {
        java.math.BigDecimal b = p.getBasicAmount();
        java.math.BigDecimal s = p.getPersonalAmount();
        if (b != null || s != null) {
            java.math.BigDecimal nb = (b == null ? java.math.BigDecimal.ZERO : b);
            java.math.BigDecimal ns = (s == null ? java.math.BigDecimal.ZERO : s);
            p.setMonthlyAmount(nb.add(ns));
        }
    }

    /** 账户余额 = 本金 + 利息（任一非空即重算；都为空则保留原 personalAccount） */
    private void recomputePersonalAccount(PensionInsurance p) {
        java.math.BigDecimal pri = p.getAccountPrincipal();
        java.math.BigDecimal ite = p.getAccountInterest();
        if (pri != null || ite != null) {
            p.setPersonalAccount(nz(pri).add(nz(ite)));
        }
    }

    /** 60 岁领取城乡居民养老待遇的国标计发月数 */
    public static final int PERSONAL_DIVISOR = 139;

    /** 个人账户养老金 = 个人账户储存额 ÷ 139，保留 2 位（四舍五入） */
    public static java.math.BigDecimal suggestPersonalAmount(java.math.BigDecimal account) {
        if (account == null || account.signum() <= 0) return java.math.BigDecimal.ZERO;
        return account.divide(java.math.BigDecimal.valueOf(PERSONAL_DIVISOR), 2, java.math.RoundingMode.HALF_UP);
    }

    private static java.math.BigDecimal nz(java.math.BigDecimal v) {
        return v == null ? java.math.BigDecimal.ZERO : v;
    }

    /**
     * 养老在册白名单：仅这些 status 值视为「正在领养老金」。
     *   待遇人员：正在领（= 已完成「待遇申领」并点击「发放」）
     *   已退休：  历史值，向后兼容（等同"待遇人员"）
     * ★「待遇申领」= 已申请但未发放，属流程中间态，一律不享受待遇、不挂标签。
     * 其余（正常缴费 / 暂停缴费 / 暂停待遇 / NULL / 空）一律视为「不在册」。
     */
    private static final java.util.Set<String> YANGlAO_ACTIVE_WHITELIST =
            new java.util.HashSet<>(java.util.Arrays.asList("待遇人员", "已退休"));

    /* ========== 类型 / 状态 常量与归一 ========== */
    public static final String TYPE_EMPLOYEE = "城镇职工养老保险";
    public static final String TYPE_RESIDENT = "城乡居民养老保险";
    public static final String ST_PAYING   = "正常缴费";
    public static final String ST_APPLYING = "待遇申领";
    public static final String ST_BENEFIT  = "待遇人员";
    /** 人工标记类状态：不经年限校验，直接可置 */
    private static final java.util.Set<String> MARK_STATUSES =
            new java.util.HashSet<>(java.util.Arrays.asList("外地已领", "异地领取", "职工待遇", "暂停缴费", "暂停待遇"));

    /* ========== 申领手工核查：允许值（NULL=未核查，一律不予申领） ========== */
    public static final String VERIFY_OUTSIDE_OK = "未参保";
    public static final String VERIFY_CARD_OK    = "正常";
    private static final java.util.Set<String> VERIFY_OUTSIDE_VALUES =
            new java.util.HashSet<>(java.util.Arrays.asList(VERIFY_OUTSIDE_OK, "已参保"));
    private static final java.util.Set<String> VERIFY_CARD_VALUES =
            new java.util.HashSet<>(java.util.Arrays.asList(VERIFY_CARD_OK, "异常", "未办理"));

    /** 手工核查标记落库；返回可读结论，并提示是否已具备申领条件 */
    @Transactional
    public String saveVerify(Long id, String outside, String card) {
        if (id == null) throw new IllegalArgumentException("缺少记录 ID");
        outside = outside == null ? "" : outside.trim();
        card = card == null ? "" : card.trim();
        if (!VERIFY_OUTSIDE_VALUES.contains(outside)) throw new IllegalArgumentException("外地参保核查标记取值非法：" + outside);
        if (!VERIFY_CARD_VALUES.contains(card)) throw new IllegalArgumentException("社保卡核查标记取值非法：" + card);
        Map<String, Object> cur = pensionInsuranceMapper.findApplyCheck(id);
        if (cur == null) throw new IllegalArgumentException("未找到该养老记录");
        pensionInsuranceMapper.updateVerifyById(id, outside, card);
        boolean pass = VERIFY_OUTSIDE_OK.equals(outside) && VERIFY_CARD_OK.equals(card);
        String who = str(cur.get("name")) + "（" + str(cur.get("insuranceYear")) + "年度）";
        if (!pass) {
            syncYanglaoRole(str(cur.get("idCard")));
            return who + " 核查已标记为「外地：" + outside + " / 社保卡：" + card + "」，不符合申领条件";
        }
        Integer months = num(cur.get("monthsLater"));
        int req = num(cur.get("requiredYears")) == null ? 15 : num(cur.get("requiredYears"));
        int paid = num(cur.get("paidYears")) == null ? 0 : num(cur.get("paidYears"));
        List<String> pending = new ArrayList<>();
        if (months == null) pending.add("出生日期无法解析");
        else if (months > 0) pending.add("需到 " + cur.get("turn60Month") + " 满60当月申领");
        if (paid < req) pending.add("缴费年限 " + paid + "/" + req + " 年不足");
        syncYanglaoRole(str(cur.get("idCard")));
        return who + " 手工核查通过" + (pending.isEmpty() ? "，可提交待遇申领" : "；仍待办：" + String.join("；", pending));
    }

    /** 参保类型为空 → 默认城乡居民养老保险；简称自动补全为全称，保持与库中数据/静态页一致 */
    public static String normalizeType(String type) {
        String t = type == null ? "" : type.trim();
        if (t.isEmpty()) return TYPE_RESIDENT;
        if (t.contains("城乡居民") || "城乡居民".equals(t) || "居民".equals(t)) return TYPE_RESIDENT;
        if (t.contains("城镇职工") || "城镇职工".equals(t) || "职工".equals(t)) return TYPE_EMPLOYEE;
        return t;
    }

    private void applyTypeDefault(PensionInsurance p) {
        p.setInsuranceType(normalizeType(p.getInsuranceType()));
    }

    /** 当前基础养老金标准（发放弹窗默认值）；调标接口执行后由数据体现，这里仅作录入便利 */
    public static final java.math.BigDecimal BASIC_STANDARD = new java.math.BigDecimal("181");

    /** 状态流转（不带金额）：仅适用于申领/撤回/标记类，发放必须走带金额重载 */
    public String transition(Long id, String to) { return transition(id, to, null); }

    /**
     * 状态流转（按主键 id 精确更新一条年度记录，不影响同人其他年度）：
     *   正常缴费/暂停缴费 → 待遇申领   ：须城乡居民类型 + 手工核查通过 + 缴满最低年限 + 已到满60当月
     *   待遇申领         → 待遇人员   ：即「发放」，★必须录入基本金额 + 个人金额
     *   待遇申领         → 正常缴费   ：撤回申领
     *   任意             → 标记类状态 ：外地已领 / 异地领取 / 职工待遇 / 暂停*
     */
    @Transactional
    public String transition(Long id, String to, PensionInsurance amounts) {
        if (id == null) throw new IllegalArgumentException("缺少记录 ID");
        if (to == null || to.trim().isEmpty()) throw new IllegalArgumentException("缺少目标状态");
        to = to.trim();

        Map<String, Object> cur = pensionInsuranceMapper.findApplyCheck(id);
        if (cur == null) throw new IllegalArgumentException("未找到该养老记录");
        String from = str(cur.get("insuranceStatus"));
        String idCard = str(cur.get("idCard"));
        String who = str(cur.get("name")) + "（" + str(cur.get("insuranceYear")) + "年度 · " + str(cur.get("insuranceType")) + "）";

        switch (to) {
            case ST_APPLYING: {
                if (ST_APPLYING.equals(from)) throw new IllegalArgumentException(who + " 已在申领中，请等待发放");
                if (ST_BENEFIT.equals(from)) throw new IllegalArgumentException(who + " 已发放，无需重复申领");
                if (!TYPE_RESIDENT.equals(normalizeType(str(cur.get("insuranceType")))))
                    throw new IllegalArgumentException(who + " 非城乡居民养老保险，城镇职工养老待遇不走本申领流程");
                // ★ 手工核查：未标记 / 标记为不符合 → 一律不予申领
                String vOut = str(cur.get("verifyOutside"));
                String vCard = str(cur.get("verifyCard"));
                if (vOut.isEmpty()) throw new IllegalArgumentException(who + " 未完成「外地参保情况」手工标记，不可申领");
                if (!VERIFY_OUTSIDE_OK.equals(vOut))
                    throw new IllegalArgumentException(who + " 外地参保核查标记为「" + vOut + "」，已在外地参保不予本地申领");
                if (vCard.isEmpty()) throw new IllegalArgumentException(who + " 未完成「社保卡状态」手工标记，不可申领");
                if (!VERIFY_CARD_OK.equals(vCard))
                    throw new IllegalArgumentException(who + " 社保卡核查标记为「" + vCard + "」，须为正常才可申领");
                Integer excluded = num(cur.get("excludedCnt"));
                if (excluded != null && excluded > 0)
                    throw new IllegalArgumentException(who + " 台账中已存在「外地已领/异地领取/职工待遇」标记记录，不予重复申领");
                Integer months = num(cur.get("monthsLater"));
                if (months == null) throw new IllegalArgumentException(who + " 身份证出生日期无法解析，请先修正户籍信息");
                if (months > 0) throw new IllegalArgumentException(who + " 将于 " + cur.get("turn60Month") + " 才满 60 岁，需到龄当月方可申领");
                int req = num(cur.get("requiredYears")) == null ? 15 : num(cur.get("requiredYears"));
                int paid = num(cur.get("paidYears")) == null ? 0 : num(cur.get("paidYears"));
                if (paid < req) throw new IllegalArgumentException(who + " 已缴 " + paid + " 年，未达最低缴费年限 " + req + " 年，请先补缴 " + (req - paid) + " 年再申领");
                pensionInsuranceMapper.updateStatusById(id, ST_APPLYING, null);
                syncYanglaoRole(idCard);
                return who + " 待遇申领已受理（待发放），申领期间不享受待遇";
            }
            case ST_BENEFIT: {
                if (!ST_APPLYING.equals(from))
                    throw new IllegalArgumentException(who + " 当前状态为「" + (from.isEmpty() ? "空" : from) + "」，须先完成待遇申领，再点击发放");
                java.math.BigDecimal basic = amounts == null ? null : amounts.getBasicAmount();
                java.math.BigDecimal person = amounts == null ? null : amounts.getPersonalAmount();
                java.math.BigDecimal principal = amounts == null ? null : amounts.getAccountPrincipal();
                java.math.BigDecimal interest = amounts == null ? null : amounts.getAccountInterest();

                // 录了本金/利息 → 余额自动相加；未手工给个人金额时，按 余额 ÷ 139 推导
                java.math.BigDecimal account = null;
                if (principal != null || interest != null) {
                    account = nz(principal).add(nz(interest));
                    if (person == null) person = suggestPersonalAmount(account);
                }
                if (basic == null || person == null)
                    throw new IllegalArgumentException(who + " 发放须录入「基本金额」，并提供「账户本金/利息」或直接给出「个人金额」");
                if (basic.signum() < 0 || person.signum() < 0 || nz(principal).signum() < 0 || nz(interest).signum() < 0)
                    throw new IllegalArgumentException("金额不能为负数");
                if (basic.signum() == 0) throw new IllegalArgumentException("基本金额不能为 0，请核对当年度基础养老金标准");

                java.time.LocalDate start = asLocalDate(cur.get("startDate"));
                boolean firstTime = start == null;
                if (firstTime) start = java.time.LocalDate.now().withDayOfMonth(1);

                PensionInsurance rec = new PensionInsurance();
                rec.setBasicAmount(basic);
                rec.setPersonalAmount(person);
                rec.setMonthlyAmount(basic.add(person));   // 月待遇恒等式：基本 + 个人
                rec.setAccountPrincipal(principal);
                rec.setAccountInterest(interest);
                rec.setPersonalAccount(account);           // 余额恒等式：本金 + 利息

                String effectiveMonth = start.getYear() + "-" + String.format("%02d", start.getMonthValue());
                pensionInsuranceMapper.payOutById(id, ST_BENEFIT, rec, firstTime ? start : null, effectiveMonth);
                syncYanglaoRole(idCard);
                String accTip = account == null ? ""
                        : "，账户余额 " + account + "（本金 " + nz(principal) + " + 利息 " + nz(interest) + "）÷ "
                          + PERSONAL_DIVISOR + " ≈ 个人金额 " + person;
                return who + " 已发放，基本 " + basic + " + 个人 " + person + " = 月待遇 " + rec.getMonthlyAmount()
                        + accTip + "，待遇起始 " + effectiveMonth;
            }
            case ST_PAYING: {
                if (!ST_APPLYING.equals(from)) throw new IllegalArgumentException(who + " 当前不是申领中，无需撤回");
                pensionInsuranceMapper.updateStatusById(id, ST_PAYING, null);
                syncYanglaoRole(idCard);
                return who + " 已撤回到「正常缴费」";
            }
            default: {
                if (!MARK_STATUSES.contains(to)) throw new IllegalArgumentException("不支持的目标状态：" + to);
                pensionInsuranceMapper.updateStatusById(id, to, null);
                syncYanglaoRole(idCard);
                return who + " 已标记为「" + to + "」";
            }
        }
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }
    private static Integer num(Object o) { return (o instanceof Number) ? ((Number) o).intValue() : null; }

    public boolean isYanglaoActiveStatus(String status) {
        if (status == null) return false;
        String s = status.trim();
        if (s.isEmpty()) return false;
        return YANGlAO_ACTIVE_WHITELIST.contains(s);
    }

    /** 多年度取「任一」白名单命中 → 在册（例如：2024 正常缴费 + 2026 待遇人员 → 已领养老金 → 挂标） */
    private boolean hasActivePension(String idCard) {
        if (idCard == null || idCard.isEmpty()) return false;
        for (PensionInsurance p : pensionInsuranceMapper.findAll()) {
            if (idCard.equals(p.getIdCard()) && isYanglaoActiveStatus(p.getInsuranceStatus())) return true;
        }
        return false;
    }

    /** 单人：养老台账 → household.is_yanglao / roles 「养老待遇」同步（自动被 CRUD 调用） */
    public void syncYanglaoRole(String idCard) {
        boolean active = hasActivePension(idCard);
        roleSyncService.syncBooleanRole(idCard, "养老待遇", active,
                Household::getIsYanglao, (h, v) -> h.setIsYanglao(v));
    }

    @Transactional
    public java.util.List<java.util.Map<String, Object>> recalcRoles() {
        java.util.Set<String> active = new java.util.HashSet<>();
        for (PensionInsurance p : pensionInsuranceMapper.findAll()) {
            if (p.getIdCard() != null && isYanglaoActiveStatus(p.getInsuranceStatus())) {
                active.add(p.getIdCard());
            }
        }
        return roleSyncService.recalcBooleanRole(active, "养老待遇",
                Household::getIsYanglao, (h, v) -> h.setIsYanglao(v));
    }

    /* ========== 常规 CRUD：写路径末尾自动 sync ========== */
    public PensionInsurance findByIdCard(String idCard) { return pensionInsuranceMapper.findByIdCard(idCard); }
    public List<PensionInsurance> findAll() { return pensionInsuranceMapper.findAll(); }

    /** 前端「未核查」哨兵值 → SQL 比较用的空串；未选择 → null（不参与筛选） */
    private static String normalizeVerify(String v) {
        String s = v == null ? "" : v.trim();
        if (s.isEmpty()) return null;
        return "未核查".equals(s) ? "" : s;
    }

    /** 全称类型 → 简称，兼容尚未迁移的历史数据；非全称返回 null 表示不需要兜底 */
    private static String shortType(String type) {
        String t = type == null ? "" : type.trim();
        return t.endsWith("养老保险") ? t.substring(0, t.length() - 4) : null;
    }

    public List<PensionInsurance> search(String keyword, String year, String type, String status, String group,
                                         String verifyOutside, String verifyCard) {
        String vo = normalizeVerify(verifyOutside);
        String vc = normalizeVerify(verifyCard);
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasYear = year != null && !year.isEmpty();
        boolean hasType = type != null && !type.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        // ★ 核查条件也必须参与短路，否则「只按核查筛选」会被 findAll 吞掉
        if (!hasKeyword && !hasYear && !hasType && !hasStatus && !hasGroup && vo == null && vc == null) {
            return findAll();
        }
        return pensionInsuranceMapper.findByConditions(keyword, year, type, shortType(type), status, group, vo, vc);
    }

    /** DB 真分页 + SQL 聚合统计；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String year, String type, String status, String group,
                                     String verifyOutside, String verifyCard,
                                     String sortField, String sortOrder, int page, int size) {
        String vo = normalizeVerify(verifyOutside);
        String vc = normalizeVerify(verifyCard);
        String ts = shortType(type);
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "p.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        java.util.List<PensionInsurance> data = pensionInsuranceMapper.findPage(
                keyword, year, type, ts, status, group, vo, vc, sortColumn, sortDir, offset, size);
        long total = pensionInsuranceMapper.countByConditions(keyword, year, type, ts, status, group, vo, vc);
        Map<String, Object> summary = pensionInsuranceMapper.summaryByConditions(keyword, year, type, ts, status, group, vo, vc);
        Map<String, Object> r = new java.util.HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "basicAmount":    return "p.basic_amount";
            case "personalAmount": return "p.personal_amount";
            case "monthlyAmount":  return "p.monthly_amount";
            case "groupName":      return "h.group_name";
            default:               return null;
        }
    }

    @Transactional
    public int insert(PensionInsurance p) {
        roleSyncService.assertNotDead(p.getIdCard(), "养老参保");   // 统一死亡校验，见 RoleSyncService
        applyTypeDefault(p);
        recomputePersonalAccount(p);
        recomputeMonthlyAmount(p);
        normalizeReceiveYears(p);
        applyDefaults(p);                     // 新增：参保单位/地址缺省为本村口径
        p.setUpdateTime(LocalDateTime.now());
        int r = pensionInsuranceMapper.insert(p);
        if (r != 0) syncYanglaoRole(p.getIdCard());
        return r;
    }

    @Transactional
    public int update(PensionInsurance p) {
        applyTypeDefault(p);
        recomputePersonalAccount(p);
        recomputeMonthlyAmount(p);
        normalizeReceiveYears(p);
        // ★ update 故意不调 applyDefaults：否则经办人无法把这两列清空
        p.setUpdateTime(LocalDateTime.now());
        int r = pensionInsuranceMapper.update(p);
        if (r != 0) syncYanglaoRole(p.getIdCard());
        return r;
    }

    @Transactional
    public int deleteByIdCard(String idCard) {
        int r = pensionInsuranceMapper.deleteByIdCard(idCard);
        if (r != 0) syncYanglaoRole(idCard);
        return r;
    }

    /* ========== Excel 导出：携带当前查询条件（含手工核查筛选） ========== */
    public byte[] exportToExcel(String keyword, String year, String type, String status, String group,
                                String verifyOutside, String verifyCard) throws Exception {
        List<PensionInsurance> data = search(keyword, year, type, status, group, verifyOutside, verifyCard);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("养老保险");
            Row head = sheet.createRow(0);
            CellStyle headStyle = wb.createCellStyle();
            Font font = wb.createFont(); font.setBold(true); headStyle.setFont(font);
            for (int i = 0; i < PENSION_HEADERS.length; i++) {
                Cell c = head.createCell(i); c.setCellValue(PENSION_HEADERS[i]); c.setCellStyle(headStyle);
            }
            int rn = 1;
            for (PensionInsurance p : data) {
                Row row = sheet.createRow(rn++);
                int c = 0;
                row.createCell(c++).setCellValue(nz(p.getIdCard()));
                row.createCell(c++).setCellValue(nz(p.getHouseholdName()));
                row.createCell(c++).setCellValue(nz(p.getGroupName()));
                row.createCell(c++).setCellValue(nz(p.getInsuranceYear()));
                row.createCell(c++).setCellValue(nz(p.getInsuranceType()));
                row.createCell(c++).setCellValue(nz(p.getInsuranceNo()));
                row.createCell(c++).setCellValue(nz(p.getInsuranceStatus()));
                row.createCell(c++).setCellValue(p.getPaymentAmount() == null ? "" : p.getPaymentAmount().toPlainString());
                row.createCell(c++).setCellValue(p.getPaymentYears() == null ? "" : String.valueOf(p.getPaymentYears()));
                row.createCell(c++).setCellValue(p.getTotalPayment() == null ? "" : p.getTotalPayment().toPlainString());
                row.createCell(c++).setCellValue(p.getBasicAmount() == null ? "" : p.getBasicAmount().toPlainString());
                row.createCell(c++).setCellValue(p.getPersonalAmount() == null ? "" : p.getPersonalAmount().toPlainString());
                row.createCell(c++).setCellValue(p.getMonthlyAmount() == null ? "" : p.getMonthlyAmount().toPlainString());
                row.createCell(c++).setCellValue(p.getStartDate() == null ? "" : p.getStartDate().toString());
                row.createCell(c++).setCellValue(p.getReceiveYears() == null ? "" : String.valueOf(p.getReceiveYears()));
                row.createCell(c++).setCellValue(p.getBasePayment() == null ? "" : p.getBasePayment().toPlainString());
                row.createCell(c++).setCellValue(p.getPersonalAccount() == null ? "" : p.getPersonalAccount().toPlainString());
                row.createCell(c++).setCellValue(nz(p.getInsuranceAddress()));
                row.createCell(c++).setCellValue(nz(p.getInsuranceCompany()));
                row.createCell(c++).setCellValue(nz(p.getIsPoverty()));
                row.createCell(c++).setCellValue(nz(p.getIsLowIncome()));
                row.createCell(c++).setCellValue(p.getSubsidyAmount() == null ? "" : p.getSubsidyAmount().toPlainString());
                row.createCell(c).setCellValue(nz(p.getRemark()));
            }
            for (int i = 0; i < PENSION_HEADERS.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            return out.toByteArray();
        }
    }

    /* ========== Excel 导入：按 (身份证 + 参保年度) 匹配 → 有则更新，无则新增 ========== */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws Exception {
        int inserted = 0, updated = 0, skipped = 0;
        List<String> touchedIdCards = new ArrayList<>();
        try (InputStream is = file.getInputStream(); Workbook wb = WorkbookFactory.create(is)) {
            Sheet sheet = wb.getSheetAt(0);
            // 一次性拉全表建索引，避免每行查库
            Map<String, PensionInsurance> index = new java.util.HashMap<>();
            for (PensionInsurance p : pensionInsuranceMapper.findAll()) {
                index.put(key(p.getIdCard(), p.getInsuranceYear()), p);
            }
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;
                String idCard = trim(cellStr(row, 0));
                if (idCard.length() != 18) { skipped++; continue; }
                String year = trim(cellStr(row, 3));
                PensionInsurance p = index.get(key(idCard, year));
                boolean isNew = (p == null);
                if (isNew) { p = new PensionInsurance(); p.setIdCard(idCard); p.setInsuranceYear(year); }
                p.setInsuranceType(normalizeType(trim(cellStr(row, 4))));
                p.setInsuranceNo(    trim(cellStr(row, 5)));
                // 兼容旧值：若 Excel 里写的是「已退休」，自动迁移为「待遇人员」
                String st = trim(cellStr(row, 6));
                if ("已退休".equals(st)) st = ST_BENEFIT;
                p.setInsuranceStatus(st);
                p.setPaymentAmount(   cellDec(row, 7));
                p.setPaymentYears(    cellInt(row, 8));
                p.setTotalPayment(    cellDec(row, 9));
                p.setBasicAmount(     cellDec(row, 10));
                p.setPersonalAmount(  cellDec(row, 11));
                // 第 12 列 monthly 不读入，由 recomputeMonthlyAmount 覆盖；若都为空则用 Excel 里的老 monthly 兜底
                p.setMonthlyAmount(   cellDec(row, 12));
                p.setStartDate(       cellDate(row, 13));
                p.setReceiveYears(    cellInt(row, 14));
                p.setBasePayment(     cellDec(row, 15));
                p.setPersonalAccount( cellDec(row, 16));
                p.setInsuranceAddress(trim(cellStr(row, 17)));
                p.setInsuranceCompany(trim(cellStr(row, 18)));
                p.setIsPoverty(       trim(cellStr(row, 19)));
                p.setIsLowIncome(     trim(cellStr(row, 20)));
                p.setSubsidyAmount(   cellDec(row, 21));
                p.setRemark(          trim(cellStr(row, 22)));
                // ★ 关键：导入也走重算，保证两个恒等式成立
                recomputePersonalAccount(p);
                recomputeMonthlyAmount(p);
                normalizeReceiveYears(p);
                applyDefaults(p);
                p.setUpdateTime(LocalDateTime.now());
                if (isNew) {
                    p.setCreateTime(LocalDateTime.now());
                    pensionInsuranceMapper.insert(p);
                    index.put(key(idCard, year), p);   // 回填索引：同文件内后续重复行可命中并转 update
                    inserted++;
                } else {
                    pensionInsuranceMapper.update(p);
                    updated++;
                }
                touchedIdCards.add(idCard);
            }
        }
        // ★ 导入完成 → 批量刷标签（同一 idCard 只 sync 一次）
        for (String id : new java.util.LinkedHashSet<>(touchedIdCards)) syncYanglaoRole(id);
        Map<String, Object> r = new java.util.HashMap<>();
        r.put("inserted", inserted);
        r.put("updated", updated);
        r.put("skipped", skipped);
        return r;
    }

    /** 空模板：仅表头 */
    public byte[] createTemplate() throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("养老保险导入模板");
            Row h = s.createRow(0);
            CellStyle st = wb.createCellStyle(); Font f = wb.createFont(); f.setBold(true); st.setFont(f);
            for (int i = 0; i < PENSION_HEADERS.length; i++) { Cell c = h.createCell(i); c.setCellValue(PENSION_HEADERS[i]); c.setCellStyle(st); }
            wb.write(out); return out.toByteArray();
        }
    }

    /** 养老待遇申领预警窗口（月）：当月 + 未来 N 个月，超期未办一并预警 */
    private static final int WARNING_HORIZON_MONTHS = 2;

    /** 养老待遇申领预警：满 60 岁「月份」落在窗口内（含超期未办）；按月判定，与具体生日无关 */
    public Map<String, Object> upcoming60() {
        List<Map<String, Object>> list = pensionInsuranceMapper.findUpcoming60Birthday(WARNING_HORIZON_MONTHS);
        for (Map<String, Object> row : list) {
            int req  = ((Number) row.getOrDefault("requiredYears", 0)).intValue();
            int paid = ((Number) row.getOrDefault("paidYears", 0)).intValue();
            row.put("shortfallYears", Math.max(0, req - paid));
            row.put("meetRequirement", paid >= req);
        }
        java.time.YearMonth cur = java.time.YearMonth.now();
        Map<String, Object> window = new HashMap<>();
        window.put("currentMonth",  cur.toString());
        window.put("startMonth",    cur.toString());
        window.put("endMonth",      cur.plusMonths(WARNING_HORIZON_MONTHS).toString());
        window.put("horizonMonths", WARNING_HORIZON_MONTHS);
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("list", list);
        r.put("count", list.size());
        r.put("window", window);
        return r;
    }

    /** 单条申领校验取数：核查弹窗从主表进入时补拉到龄月份与缴费年限（口径与 upcoming60 一致） */
    public Map<String, Object> applyCheck(Long id) {
        Map<String, Object> row = pensionInsuranceMapper.findApplyCheck(id);
        if (row == null) return null;
        int req  = row.get("requiredYears") == null ? 15 : ((Number) row.get("requiredYears")).intValue();
        int paid = row.get("paidYears") == null ? 0 : ((Number) row.get("paidYears")).intValue();
        row.put("shortfallYears", Math.max(0, req - paid));
        row.put("meetRequirement", paid >= req);
        return row;
    }

    /* ========== 小工具 ========== */
    private static String key(String idCard, String year) { return (idCard == null ? "" : idCard) + "|" + (year == null ? "" : year); }
    private static String nz(String s) { return s == null ? "" : s; }
    private static String trim(String s) { return s == null ? "" : s.trim(); }
    private static String cellStr(Row r, int i) { Cell c = r.getCell(i); return c == null ? "" : c.toString(); }
    private static BigDecimal cellDec(Row r, int i) {
        String s = trim(cellStr(r, i)); if (s.isEmpty()) return null;
        try { return new BigDecimal(s.replace(",", "")); } catch (Exception e) { return null; }
    }
    private static Integer cellInt(Row r, int i) {
        String s = trim(cellStr(r, i)); if (s.isEmpty()) return null;
        try { return Integer.valueOf(s.contains(".") ? s.substring(0, s.indexOf('.')) : s); } catch (Exception e) { return null; }
    }
    private static java.time.LocalDate cellDate(Row r, int i) {
        if (r == null) return null;
        return ExcelDateUtil.fromCell(r.getCell(i));
    }

    /** JDBC 对 DATE 列可能返回 java.sql.Date 或 LocalDate，统一转换 */
    private static java.time.LocalDate asLocalDate(Object v) {
        if (v instanceof java.time.LocalDate d) return d;
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        return null;
    }

    /**
     * 基础养老金调标：批量更新已领取人员的基本金额，个人金额保持不变。
     * preview=true 只返回影响面，不落库，供经办人先核对。
     */
    @Transactional
    public Map<String, Object> adjustBasicAmount(java.math.BigDecimal basic, String effectiveMonth,
                                                 String group, boolean allYears, boolean preview) {
        if (basic == null) throw new IllegalArgumentException("缺少新标准金额");
        if (basic.signum() <= 0) throw new IllegalArgumentException("基础养老金标准必须大于 0");
        if (effectiveMonth != null && !effectiveMonth.isEmpty()
                && !effectiveMonth.matches("^\\d{4}-\\d{2}$"))
            throw new IllegalArgumentException("生效年月格式应为 yyyy-MM，如 2027-01");

        Map<String, Object> s = pensionInsuranceMapper.summaryAdjustBasic(basic, group, allYears);
        Map<String, Object> r = new java.util.LinkedHashMap<>();
        r.put("preview", preview);
        r.put("affectedRows", s.get("affectedRows"));
        r.put("affectedPersons", s.get("affectedPersons"));
        r.put("beforeMonthly", s.get("beforeMonthly"));
        r.put("afterMonthly", s.get("afterMonthly"));
        r.put("monthlyDelta", ((Number) s.getOrDefault("afterMonthly", java.math.BigDecimal.ZERO))
                .doubleValue() - ((Number) s.getOrDefault("beforeMonthly", java.math.BigDecimal.ZERO)).doubleValue());
        r.put("scope", allYears ? "该人全部年度记录" : "每人最新年度记录");
        if (preview) {
            r.put("message", "预览：将影响 " + s.get("affectedPersons") + " 人 / " + s.get("affectedRows")
                    + " 条记录，月待遇合计变动 " + r.get("monthlyDelta") + " 元（范围：" + r.get("scope") + "）");
            return r;
        }
        int n = pensionInsuranceMapper.adjustBasicAmount(basic, effectiveMonth, group, allYears);
        r.put("updated", n);
        // 金额变化不影响状态，但月待遇合计进了首页统计，刷新一次保证口径一致
        r.put("message", "调标完成：更新 " + n + " 条记录，基本金额统一为 " + basic
                + (effectiveMonth == null || effectiveMonth.isEmpty() ? "" : "，生效年月 " + effectiveMonth));
        return r;
    }

    /** 允许手工核定基本金额的状态：已在领取 + 申领待发放；缴费/排除类状态无待遇金额可言 */
    private static final java.util.Set<String> BASIC_MARK_STATUSES =
            new java.util.HashSet<>(java.util.Arrays.asList(ST_BENEFIT, "已退休", ST_APPLYING));

    /**
     * 手工核定（逐条）：用于高龄加发、转入按不同标准、调标漏网、暂停待遇恢复等批量调标覆盖不了的情形。
     * 个人金额保持不变，月待遇 = 新基本金额 + 个人金额。
     */
    @Transactional
    public String markBasicAmount(Long id, java.math.BigDecimal basic, String effectiveMonth) {
        if (id == null) throw new IllegalArgumentException("缺少记录 ID");
        if (basic == null) throw new IllegalArgumentException("请填写基本金额");
        if (basic.signum() <= 0) throw new IllegalArgumentException("基本金额必须大于 0");
        String em = effectiveMonth == null ? "" : effectiveMonth.trim();
        if (!em.matches("^\\d{4}-(0[1-9]|1[0-2])$"))
            throw new IllegalArgumentException("标准生效月格式应为 yyyy-MM，如 2027-01");

        Map<String, Object> cur = pensionInsuranceMapper.findApplyCheck(id);
        if (cur == null) throw new IllegalArgumentException("未找到该养老记录");
        String status = str(cur.get("insuranceStatus"));
        String who = str(cur.get("name")) + "（" + str(cur.get("insuranceYear")) + "年度）";
        if (!BASIC_MARK_STATUSES.contains(status))
            throw new IllegalArgumentException(who + " 当前状态为「" + (status.isEmpty() ? "空" : status)
                    + "」，仅待遇申领/待遇人员可手工核定基本金额");

        java.math.BigDecimal oldBasic = toDecimal(cur.get("basicAmount"));
        java.math.BigDecimal person = toDecimal(cur.get("personalAmount"));
        java.math.BigDecimal oldMonthly = oldBasic.add(person);
        java.math.BigDecimal newMonthly = basic.add(person);

        String trace = "手工核定基本金额 " + oldBasic + "→" + basic + " 元（适用 " + em + "），个人金额 " + person + " 元不变";
        pensionInsuranceMapper.markBasicById(id, basic, em, trace);

        return who + " 核定完成：月待遇 " + oldMonthly + " → " + newMonthly + " 元/月，适用标准月 " + em;
    }

    /** DECIMAL 列在 resultType=Map 下通常为 BigDecimal，此处统一兜底为 BigDecimal */
    private static java.math.BigDecimal toDecimal(Object v) {
        if (v == null) return java.math.BigDecimal.ZERO;
        if (v instanceof java.math.BigDecimal d) return d;
        if (v instanceof Number n) return new java.math.BigDecimal(n.toString());
        try { return new java.math.BigDecimal(v.toString().trim()); } catch (Exception e) { return java.math.BigDecimal.ZERO; }
    }

    /** 本村台账默认口径：参保单位 / 参保地址（与前端 DEFAULT_COMPANY、DEFAULT_ADDRESS 一致） */
    public static final String DEFAULT_COMPANY = "溪尾村";
    public static final String DEFAULT_ADDRESS = "湖南省郴州市永兴县";

    /** 新增与导入时补齐默认值；空串也算未填，避免导入带进空列 */
    private static void applyDefaults(PensionInsurance p) {
        if (p.getInsuranceCompany() == null || p.getInsuranceCompany().trim().isEmpty())
            p.setInsuranceCompany(DEFAULT_COMPANY);
        if (p.getInsuranceAddress() == null || p.getInsuranceAddress().trim().isEmpty())
            p.setInsuranceAddress(DEFAULT_ADDRESS);
    }

    /** 已领取年限：若未填写，自动从领取开始日期推算 */
    private static void normalizeReceiveYears(PensionInsurance p) {
        if (p.getReceiveYears() == null && p.getStartDate() != null) {
            p.setReceiveYears((int) java.time.temporal.ChronoUnit.YEARS.between(p.getStartDate(), java.time.LocalDate.now()));
        }
    }
}
