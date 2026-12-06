package com.hp.house.service;

import com.hp.house.entity.EmploymentInfo;
import com.hp.house.entity.Household;
import com.hp.house.entity.MedicalInsurance;
import com.hp.house.entity.PensionInsurance;
import com.hp.house.config.BusinessYearHolder;
import com.hp.house.mapper.EmploymentInfoMapper;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.MedicalInsuranceMapper;
import com.hp.house.mapper.PensionInsuranceMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 职工医保同步：就业台账（正向准入 / 反向停保）与养老「职工待遇享受医保」标记（单人 / 批量，退休口径）。
 * 从 MedicalInsuranceService 拆出，冲突哲学与联动重算口径保持完全一致；
 * 依赖 MedicalInsuranceService 的 public recompute* 与 public static isDeadStatus。
 *
 * @author house
 * @since 1.0.0
 */
@Service
public class WorkerMedicalSyncService {

    @Autowired
    private MedicalInsuranceMapper medicalInsuranceMapper;

    @Autowired
    private HouseholdMapper householdMapper;

    @Autowired
    private EmploymentInfoMapper employmentInfoMapper;

    @Autowired
    private PensionInsuranceMapper pensionInsuranceMapper;

    @Autowired
    private BusinessYearHolder businessYear;

    @Autowired
    private MedicalInsuranceService medicalInsuranceService;

    /** 就业方式里对应「个人职工医保」的三类；与前端 MedicalView 的 WORKER_WORK_TYPES 必须同步维护 */
    private static final Set<String> WORKER_WORK_TYPES = Set.of("单位职工", "灵活就业", "经商个体");

    /**
     * 批量同步职工医保，只作用于当前业务年度，不改以前年度、不删任何记录。
     * 正向：已就业 + 就业方式属单位职工/灵活就业/经商个体 + 已缴社保 → 当年无记录则新增职工医保；
     *       当年已是职工医保则把状态恢复为正常参保，并补全空着的参保单位/参保地。
     * 反向：当年是「职工医保 + 正常参保」但该人在就业台账里明确不满足条件 → 状态改「暂停参保」。
     *       台账查无此人时不暂停（漏登不等于没参保），只在结果里单列为「未处理」。
     * 一年一人只能有一种参保类型：当年已是其他类型的一律报「冲突」交人工，绝不自动改类型。
     */
    @Transactional
    public Map<String, Object> syncWorkerInsuranceFromEmployment() {
        String cy = businessYear.get();   // 与各处判定同源，且恒为 4 位数字，不会再有 "2027年度" 分叉

        // 一次全表读，内存建索引：身份证 → 该人当年的医保记录（历史脏数据可能有多条）
        Map<String, List<MedicalInsurance>> currentByCard = new HashMap<>();
        for (MedicalInsurance m : medicalInsuranceMapper.findAll()) {
            if (m.getIdCard() == null || m.getIdCard().trim().isEmpty()) continue;
            String y = m.getInsuranceYear();
            if (y != null && y.contains(cy)) {
                currentByCard.computeIfAbsent(m.getIdCard().trim(), k -> new ArrayList<>()).add(m);
            }
        }

        Map<String, EmploymentInfo> empByCard = new HashMap<>();
        Set<String> qualified = new HashSet<>();
        Set<String> touched = new LinkedHashSet<>();
        List<Map<String, Object>> details = new ArrayList<>();
        int inserted = 0, restored = 0, patched = 0, paused = 0, converted = 0, dead = 0;
        int conflict = 0, noEmp = 0, multiRow = 0, pensionRetire = 0;

        // 死亡人员集合：循环外一次建好，循环内零查询。正向、反向两条路径都要用它拦，
        // 漏掉反向就会把死者的职工医保自动改成暂停参保 —— 那是"给亡者办业务"。
        Set<String> deadCards = new HashSet<>();
        for (Household h : householdMapper.findAll()) {
            if (h.getIdCard() != null && MedicalInsuranceService.isDeadStatus(h.getStatus())) {
                deadCards.add(h.getIdCard().trim());
            }
        }

        // 养老侧勾选「退休职工医保待遇」的人：他们的职工医保来源是退休免缴、本就不进就业台账，
        // 反向扫描命中「查无此人」时应归为「退休免缴·无需处理」，与真正的「疑似漏登」区分开。
        Set<String> pensionWorkerCards = new HashSet<>();
        for (PensionInsurance p : pensionInsuranceMapper.findAll()) {
            if (Integer.valueOf(1).equals(p.getHasMedical())
                    && p.getIdCard() != null && !p.getIdCard().trim().isEmpty()) {
                pensionWorkerCards.add(p.getIdCard().trim());
            }
        }

        for (EmploymentInfo e : employmentInfoMapper.findAll()) {
            String card = e.getIdCard() == null ? "" : e.getIdCard().trim();
            if (card.isEmpty()) continue;
            empByCard.putIfAbsent(card, e);

            // 「已就业」的语义与 EmploymentInfoService.isEmployed 一致（那边是 private，此处内联，勿再造第三种判据）
            boolean ok = "已就业".equals(workerNvl(e.getEmploymentStatus()))
                    && WORKER_WORK_TYPES.contains(workerNvl(e.getWorkType()))
                    && Integer.valueOf(1).equals(e.getSocialSecurity());
            if (!ok) continue;
            qualified.add(card);

            // 正向：死亡人员一律不新增、不恢复、不改类型。用 e（就业记录）取姓名，此处还没有 rec
            if (deadCards.contains(card)) {
                dead++;
                workerDetail(details, e.getHouseholdName(), card, "死亡",
                        "居民状态为死亡，不新增、不恢复、不改类型（就业台账仍是在册，建议先核销就业记录）");
                continue;
            }

            List<MedicalInsurance> recs = currentByCard.get(card);
            if (recs != null && recs.size() > 1) {
                multiRow++;
                workerDetail(details, e.getHouseholdName(), card, "跳过", "当年有多条参保记录，唯一键已失效，请先人工合并");
                continue;
            }
            if (recs == null || recs.isEmpty()) {
                MedicalInsurance m = new MedicalInsurance();
                m.setIdCard(card);
                m.setInsuranceYear(cy);
                m.setInsuranceType("职工医保");
                m.setInsuranceStatus("正常参保");
                m.setInsuranceCompany(workerBlankToNull(e.getEmployer()));
                m.setInsuranceAddress(workerBlankToNull(e.getRegion()));
                // 参保日期故意留空：批量同步不代表真实缴费动作，写当天会让按月曲线凭空多一个尖峰
                medicalInsuranceMapper.insert(m);
                touched.add(card);
                inserted++;
                workerDetail(details, e.getHouseholdName(), card, "新增",
                        "职工医保 · " + workerNvl(e.getWorkType()) + " · " + (workerBlank(e.getEmployer()) ? "工作单位未填" : e.getEmployer()));
                continue;
            }

            MedicalInsurance rec = recs.get(0);
            String recType = workerNvl(rec.getInsuranceType());
            boolean recActive = "正常参保".equals(workerNvl(rec.getInsuranceStatus()));

            if (!"职工医保".equals(recType)) {
                if (recActive) {
                    // 当年正在享受别的险种（多为居民医保）：一年只能一种，不覆盖、不新增，交人工决定停哪一个
                    conflict++;
                    workerDetail(details, e.getHouseholdName(), card, "跳过",
                            "当年已在参保「" + recType + "」，不重复同步职工医保");
                    continue;
                }
                // 该记录是暂停/已注销 = 实际无参保：原地改写成职工医保，不新增，故不会撞唯一键、仍保持一年一种
                MedicalInsurance switchPatch = new MedicalInsurance();
                switchPatch.setId(rec.getId());
                switchPatch.setInsuranceType("职工医保");
                switchPatch.setInsuranceStatus("正常参保");
                if (workerBlank(rec.getInsuranceCompany()) && !workerBlank(e.getEmployer()))
                    switchPatch.setInsuranceCompany(e.getEmployer());
                if (workerBlank(rec.getInsuranceAddress()) && !workerBlank(e.getRegion()))
                    switchPatch.setInsuranceAddress(e.getRegion());
                medicalInsuranceMapper.updateById(switchPatch);
                touched.add(card);
                converted++;
                workerDetail(details, e.getHouseholdName(), card, "转换",
                        "当年「" + recType + "」状态为" + workerNvl(rec.getInsuranceStatus()) + "，已改写为职工医保·正常参保");
                continue;
            }

            MedicalInsurance patch = new MedicalInsurance();
            patch.setId(rec.getId());
            boolean revived = !"正常参保".equals(workerNvl(rec.getInsuranceStatus()));
            boolean fillCompany = workerBlank(rec.getInsuranceCompany()) && !workerBlank(e.getEmployer());
            boolean fillAddress = workerBlank(rec.getInsuranceAddress()) && !workerBlank(e.getRegion());
            if (revived) patch.setInsuranceStatus("正常参保");
            if (fillCompany) patch.setInsuranceCompany(e.getEmployer());
            if (fillAddress) patch.setInsuranceAddress(e.getRegion());
            if (revived || fillCompany || fillAddress) {
                // 动态 <set> 只写非 null 字段：金额、日期、备注都不会被这次 patch 影响
                medicalInsuranceMapper.updateById(patch);
                touched.add(card);
                if (revived) restored++; else patched++;
                workerDetail(details, e.getHouseholdName(), card, revived ? "恢复" : "补全",
                        revived ? "参保状态改回正常参保" + (fillCompany || fillAddress ? "，并补单位/参保地" : "")
                                : (fillCompany && fillAddress ? "补单位 + 参保地" : (fillCompany ? "补参保单位" : "补参保地")));
            }
        }

        // 反向：只在「就业台账里有这个人、但已不满足条件」时暂停
        for (Map.Entry<String, List<MedicalInsurance>> en : currentByCard.entrySet()) {
            String card = en.getKey();
            if (qualified.contains(card)) continue;
            for (MedicalInsurance rec : en.getValue()) {
                if (!"职工医保".equals(workerNvl(rec.getInsuranceType()))
                        || !"正常参保".equals(workerNvl(rec.getInsuranceStatus()))) continue;
                // 反向：本该停保但不替他动数据 —— 死亡人员的记录交人工核销，只报不做
                if (deadCards.contains(card)) {
                    dead++;
                    workerDetail(details, rec.getHouseholdName(), card, "死亡",
                            "居民状态为死亡，本应停保但不自动处理，请人工将该记录改为「暂停参保」");
                    continue;
                }
                EmploymentInfo e = empByCard.get(card);
                if (e == null) {
                    if (pensionWorkerCards.contains(card)) {
                        pensionRetire++;
                        workerDetail(details, rec.getHouseholdName(), card, "无变化",
                                "职工医保来源为养老退休同步，本就不进就业台账，无需处理");
                    } else {
                        noEmp++;
                        workerDetail(details, rec.getHouseholdName(), card, "未处理",
                                "就业台账查无此人，不自动暂停，请核对是否漏登");
                    }
                    continue;
                }
                MedicalInsurance patch = new MedicalInsurance();
                patch.setId(rec.getId());
                patch.setInsuranceStatus("暂停参保");
                medicalInsuranceMapper.updateById(patch);
                touched.add(card);
                paused++;
                workerDetail(details, rec.getHouseholdName(), card, "暂停",
                        "就业状态「" + workerNvl(e.getEmploymentStatus()) + "」/方式「" + workerNvl(e.getWorkType())
                                + "」/社保「" + (Integer.valueOf(1).equals(e.getSocialSecurity()) ? "是" : "否") + "」，已不满足职工医保条件");
            }
        }

        // 联动：改动少时逐人重算，多时改走一次全量对账（与 Excel 导入同一策略，避免 3N 次往返）
        if (!touched.isEmpty()) {
            if (touched.size() <= 200) {
                for (String card : touched) medicalInsuranceService.recomputeHouseholdInsuranceType(card);
            } else {
                medicalInsuranceService.recomputeAllInsuranceTypes();
            }
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("year", cy);
        r.put("inserted", inserted);
        r.put("restored", restored);
        r.put("patched", patched);
        r.put("converted", converted);
        r.put("paused", paused);
        r.put("dead", dead);
        r.put("conflict", conflict);
        r.put("noEmployment", noEmp);
        r.put("pensionRetire", pensionRetire);
        r.put("multiRow", multiRow);
        r.put("details", details);
        r.put("message", String.format("%s 年度：新增 %d、转换 %d、恢复 %d、补全 %d、暂停 %d、死亡待人工 %d、已有其他险种 %d、疑似漏登 %d、退休免缴 %d、当年多条 %d",
                cy, inserted, converted, restored, patched, paused, dead, conflict, noEmp, pensionRetire, multiRow));
        return r;
    }

    /**
     * 单人：按养老「职工待遇享受医保」标记，把当前业务年度医保登记为职工医保·正常参保。
     * 与批量同步同一冲突哲学，只是范围收敛到一个人、由经办人在养老窗口主动点「同步医保」触发：
     *   当年无记录            → 新增职工医保·正常参保
     *   当年已是职工医保      → 状态恢复为正常参保（已在保则提示无变化）
     *   当年是其他险种且正常参保 → 不覆盖（居民医保涉及已缴费/退费），交医保页人工处理
     *   当年是其他险种但暂停/注销 → 视为实际无参保，原地改写为职工医保（不新增，不撞 uk_card_year）
     *   死亡人员              → 一律不处理
     * 写入后联动重算 household.insurance_type；参保日期留空，与批量同步一致（同步 ≠ 真实缴费动作）。
     */
    @Transactional
    public Map<String, Object> syncWorkerMedicalFromPension(String idCard) {
        Map<String, Object> r = new LinkedHashMap<>();
        String card = idCard == null ? "" : idCard.trim();
        if (card.isEmpty()) { r.put("success", false); r.put("message", "缺少身份证号，无法同步医保"); return r; }

        Household h = householdMapper.findByIdCard(card);
        String name = h == null ? card : (h.getName() == null ? card : h.getName());
        if (h != null && MedicalInsuranceService.isDeadStatus(h.getStatus())) {
            r.put("success", false); r.put("action", "死亡");
            r.put("message", "「" + name + "」居民状态为「" + h.getStatus() + "」，死亡人员不允许同步职工医保");
            return r;
        }

        String cy = businessYear.get();   // 恒为 4 位数字年，与各处判定同源
        List<MedicalInsurance> current = new ArrayList<>();
        List<MedicalInsurance> list = medicalInsuranceMapper.listByIdCard(card);
        if (list != null) {
            for (MedicalInsurance m : list) {
                String y = m.getInsuranceYear();
                if (y != null && y.contains(cy)) current.add(m);
            }
        }

        if (current.isEmpty()) {
            MedicalInsurance m = new MedicalInsurance();
            m.setIdCard(card);
            m.setInsuranceYear(cy);
            m.setInsuranceType("职工医保");
            m.setInsuranceStatus("正常参保");
            medicalInsuranceMapper.insert(m);
            medicalInsuranceService.recomputeHouseholdInsuranceType(card);
            r.put("success", true); r.put("action", "新增");
            r.put("message", "已为「" + name + "」登记 " + cy + " 年度职工医保·正常参保");
            return r;
        }
        if (current.size() > 1) {
            r.put("success", false); r.put("action", "跳过");
            r.put("message", "「" + name + "」当年有多条医保记录，唯一键已失效，请先在医保页人工合并后再同步");
            return r;
        }

        MedicalInsurance rec = current.get(0);
        String recType = rec.getInsuranceType() == null ? "" : rec.getInsuranceType().trim();
        String recStatus = rec.getInsuranceStatus() == null ? "" : rec.getInsuranceStatus().trim();
        boolean recActive = "正常参保".equals(recStatus);

        if ("职工医保".equals(recType)) {
            if (recActive) {
                r.put("success", true); r.put("action", "无变化");
                r.put("message", "「" + name + "」当年已是职工医保·正常参保，无需重复同步");
                return r;
            }
            MedicalInsurance patch = new MedicalInsurance();
            patch.setId(rec.getId());
            patch.setInsuranceStatus("正常参保");
            medicalInsuranceMapper.updateById(patch);
            medicalInsuranceService.recomputeHouseholdInsuranceType(card);
            r.put("success", true); r.put("action", "恢复");
            r.put("message", "已将「" + name + "」当年职工医保状态恢复为正常参保");
            return r;
        }

        if (recActive) {
            r.put("success", false); r.put("action", "冲突");
            r.put("message", "「" + name + "」当年正在参保「" + recType + "」，一年只能一种，请到医保页人工处理后再同步");
            return r;
        }
        MedicalInsurance switchPatch = new MedicalInsurance();
        switchPatch.setId(rec.getId());
        switchPatch.setInsuranceType("职工医保");
        switchPatch.setInsuranceStatus("正常参保");
        medicalInsuranceMapper.updateById(switchPatch);
        medicalInsuranceService.recomputeHouseholdInsuranceType(card);
        r.put("success", true); r.put("action", "转换");
        r.put("message", "「" + name + "」当年「" + recType + "·" + recStatus + "」已改写为职工医保·正常参保");
        return r;
    }

    /** 批量：养老台账勾选 has_medical=1 的人员，按当前业务年度同步进职工医保（退休口径，与就业解耦） */
    @Transactional
    public Map<String, Object> syncWorkerMedicalFromPensionBatch() {
        String cy = businessYear.get();
        Map<String, List<MedicalInsurance>> currentByCard = new HashMap<>();
        for (MedicalInsurance m : medicalInsuranceMapper.findAll()) {
            if (m.getIdCard() == null || m.getIdCard().trim().isEmpty()) continue;
            String y = m.getInsuranceYear();
            if (y != null && y.contains(cy)) {
                currentByCard.computeIfAbsent(m.getIdCard().trim(), k -> new ArrayList<>()).add(m);
            }
        }
        Set<String> deadCards = new HashSet<>();
        Map<String, String> nameByCard = new HashMap<>();
        for (Household h : householdMapper.findAll()) {
            if (h.getIdCard() == null || h.getIdCard().trim().isEmpty()) continue;
            String card = h.getIdCard().trim();
            if (MedicalInsuranceService.isDeadStatus(h.getStatus())) deadCards.add(card);
            if (h.getName() != null) nameByCard.put(card, h.getName());
        }
        // 养老台账里勾了「享受职工医保」的人（按身份证去重，取首条；携带其参保单位/参保地址带入医保）
        Map<String, PensionInsurance> applicants = new LinkedHashMap<>();
        for (PensionInsurance p : pensionInsuranceMapper.findAll()) {
            if (Integer.valueOf(1).equals(p.getHasMedical())
                    && p.getIdCard() != null && !p.getIdCard().trim().isEmpty()) {
                applicants.putIfAbsent(p.getIdCard().trim(), p);
            }
        }
        Set<String> touched = new LinkedHashSet<>();
        List<Map<String, Object>> details = new ArrayList<>();
        int inserted = 0, restored = 0, converted = 0, unchanged = 0, dead = 0, conflict = 0, multiRow = 0;
        for (Map.Entry<String, PensionInsurance> en : applicants.entrySet()) {
            String card = en.getKey();
            PensionInsurance pen = en.getValue();
            String penCompany = workerBlankToNull(pen.getInsuranceCompany());
            String penAddress = workerBlankToNull(pen.getInsuranceAddress());
            String name = nameByCard.getOrDefault(card, card);
            if (deadCards.contains(card)) {
                dead++;
                workerDetail(details, name, card, "死亡", "居民状态为死亡，不登记职工医保，请先核销养老标记");
                continue;
            }
            List<MedicalInsurance> recs = currentByCard.get(card);
            if (recs != null && recs.size() > 1) {
                multiRow++;
                workerDetail(details, name, card, "跳过", "当年有多条参保记录，唯一键已失效，请先人工合并");
                continue;
            }
            if (recs == null || recs.isEmpty()) {
                MedicalInsurance m = new MedicalInsurance();
                m.setIdCard(card);
                m.setInsuranceYear(cy);
                m.setInsuranceType("职工医保");
                m.setInsuranceStatus("正常参保");
                // 带入养老台账的参保单位 / 参保地址（空则留 null，不覆盖成空串）
                m.setInsuranceCompany(penCompany);
                m.setInsuranceAddress(penAddress);
                medicalInsuranceMapper.insert(m);
                touched.add(card);
                inserted++;
                workerDetail(details, name, card, "新增", cy + " 年度职工医保·正常参保");
                continue;
            }
            MedicalInsurance rec = recs.get(0);
            String recType = workerNvl(rec.getInsuranceType());
            boolean recActive = "正常参保".equals(workerNvl(rec.getInsuranceStatus()));
            boolean fillCompany = penCompany != null && workerBlank(rec.getInsuranceCompany());
            boolean fillAddress = penAddress != null && workerBlank(rec.getInsuranceAddress());
            if ("职工医保".equals(recType)) {
                if (recActive) {
                    if (!fillCompany && !fillAddress) {
                        unchanged++;
                        workerDetail(details, name, card, "无变化", "当年已是职工医保·正常参保");
                        continue;
                    }
                    // 已在保且是职工医保，只是单位/参保地空着：用只带目标字段的 patch 补全，不动状态
                    MedicalInsurance fill = new MedicalInsurance();
                    fill.setId(rec.getId());
                    if (fillCompany) fill.setInsuranceCompany(penCompany);
                    if (fillAddress) fill.setInsuranceAddress(penAddress);
                    medicalInsuranceMapper.updateById(fill);
                    touched.add(card);
                    unchanged++;
                    workerDetail(details, name, card, "补全", "当年职工医保已在保，补全空着的参保单位/参保地");
                    continue;
                }
                MedicalInsurance patch = new MedicalInsurance();
                patch.setId(rec.getId());
                patch.setInsuranceStatus("正常参保");
                if (fillCompany) patch.setInsuranceCompany(penCompany);
                if (fillAddress) patch.setInsuranceAddress(penAddress);
                medicalInsuranceMapper.updateById(patch);
                touched.add(card);
                restored++;
                workerDetail(details, name, card, "恢复", "当年职工医保状态改回正常参保");
                continue;
            }
            if (recActive) {
                conflict++;
                workerDetail(details, name, card, "跳过",
                        "当年正在参保「" + recType + "」，一年只能一种，请到医保页人工处理");
                continue;
            }
            MedicalInsurance switchPatch = new MedicalInsurance();
            switchPatch.setId(rec.getId());
            switchPatch.setInsuranceType("职工医保");
            switchPatch.setInsuranceStatus("正常参保");
            if (fillCompany) switchPatch.setInsuranceCompany(penCompany);
            if (fillAddress) switchPatch.setInsuranceAddress(penAddress);
            medicalInsuranceMapper.updateById(switchPatch);
            touched.add(card);
            converted++;
            workerDetail(details, name, card, "转换",
                    "当年「" + recType + "·" + workerNvl(rec.getInsuranceStatus()) + "」已改写为职工医保·正常参保");
        }
        if (!touched.isEmpty()) {
            if (touched.size() <= 200) {
                for (String c : touched) medicalInsuranceService.recomputeHouseholdInsuranceType(c);
            } else {
                medicalInsuranceService.recomputeAllInsuranceTypes();
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("year", cy);
        r.put("applicants", applicants.size());
        r.put("inserted", inserted);
        r.put("restored", restored);
        r.put("converted", converted);
        r.put("unchanged", unchanged);
        r.put("dead", dead);
        r.put("conflict", conflict);
        r.put("multiRow", multiRow);
        r.put("details", details);
        r.put("message", String.format(
                "%s 年度职工退休医保同步：新增 %d、转换 %d、恢复 %d、已在职 %d、死亡待人工 %d、已有其他险种 %d、当年多条 %d",
                cy, inserted, converted, restored, unchanged, dead, conflict, multiRow));
        return r;
    }

    /** 仅供本类同步方法使用的私有工具 */
    private static String workerNvl(String s) { return s == null ? "" : s.trim(); }

    private static boolean workerBlank(String s) { return s == null || s.trim().isEmpty(); }

    private static String workerBlankToNull(String s) { return workerBlank(s) ? null : s.trim(); }

    private static void workerDetail(List<Map<String, Object>> list, String name, String card, String action, String reason) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("name", name == null ? "" : name);
        d.put("idCard", card);
        d.put("action", action);
        d.put("reason", reason);
        list.add(d);
    }
}
