package com.hp.house.controller;

import com.hp.house.entity.*;
import com.hp.house.mapper.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 一证通查：按身份证聚合查询所有救助模块的在保状态与关键信息
 */
@RestController
@RequestMapping("/api/person")
public class PersonOverviewController {

    private final HouseholdMapper householdMapper;
    private final DibaoInfoMapper dibaoMapper;
    private final TekunInfoMapper tekunMapper;
    private final GaolingInfoMapper gaolingMapper;
    private final SubsidyInfoMapper subsidyMapper;
    private final DisabilityInfoMapper disabilityMapper;
    private final EmploymentInfoMapper employmentMapper;
    private final PensionInsuranceMapper pensionMapper;
    private final ChildInfoMapper childMapper;

    public PersonOverviewController(HouseholdMapper householdMapper,
                                    DibaoInfoMapper dibaoMapper,
                                    TekunInfoMapper tekunMapper,
                                    GaolingInfoMapper gaolingMapper,
                                    SubsidyInfoMapper subsidyMapper,
                                    DisabilityInfoMapper disabilityMapper,
                                    EmploymentInfoMapper employmentMapper,
                                    PensionInsuranceMapper pensionMapper,
                                    ChildInfoMapper childMapper) {
        this.householdMapper = householdMapper;
        this.dibaoMapper = dibaoMapper;
        this.tekunMapper = tekunMapper;
        this.gaolingMapper = gaolingMapper;
        this.subsidyMapper = subsidyMapper;
        this.disabilityMapper = disabilityMapper;
        this.employmentMapper = employmentMapper;
        this.pensionMapper = pensionMapper;
        this.childMapper = childMapper;
    }

    /** 按姓名/身份证/手机号搜索候选，重名时前端让用户选 */
    @GetMapping("/search")
    public List<Map<String, Object>> search(@RequestParam String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) return new ArrayList<>();
        // 先收集所有户号，批量查户主映射（避免 N+1 查询）
        Set<String> nos = new LinkedHashSet<>();
        List<Household> list = householdMapper.findByNameOrIdCard(kw);
        for (Household h : list) {
            if (h.getHouseholdNo() != null) nos.add(h.getHouseholdNo());
        }
        Map<String, String> headMap = new HashMap<>();
        if (!nos.isEmpty()) {
            List<String> headKeys = Arrays.asList("户主", "本人", "家长", "主人");
            List<Household> heads = householdMapper.findHeadMembersByNos(new ArrayList<>(nos), headKeys);
            if (heads != null) {
                for (Household hd : heads) {
                    if (hd.getHouseholdNo() != null) {
                        headMap.put(hd.getHouseholdNo(), hd.getName());
                    }
                }
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Household h : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("idCard", h.getIdCard());
            m.put("name", h.getName());
            m.put("gender", h.getGender());
            m.put("age", h.getAge());
            m.put("relation", h.getRelation());
            m.put("householdNo", h.getHouseholdNo());
            m.put("group", h.getGroup());
            m.put("phone", h.getPhone());
            m.put("fullAddress", h.getFullAddress());
            m.put("roles", h.getRoles());
            String headName = h.getHouseholdNo() != null ? headMap.getOrDefault(h.getHouseholdNo(), h.getName()) : h.getName();
            m.put("householdHeadName", headName);
            out.add(m);
        }
        return out;
    }

    @GetMapping("/lookup")
    public Map<String, Object> lookup(@RequestParam String idCard) {
        String card = idCard == null ? "" : idCard.trim();
        Map<String, Object> result = new LinkedHashMap<>();

        // 1. 基础住户信息
        Household h = householdMapper.findByIdCard(card);
        Map<String, Object> base = new LinkedHashMap<>();
        if (h != null) {
            base.put("name", h.getName());
            base.put("idCard", h.getIdCard());
            base.put("gender", h.getGender());
            base.put("age", h.getAge());
            base.put("householdNo", h.getHouseholdNo());
            base.put("relation", h.getRelation());
            base.put("group", h.getGroup());
            base.put("phone", h.getPhone());
            base.put("fullAddress", h.getFullAddress());
            base.put("status", h.getStatus());
        } else {
            base.put("name", null);
            base.put("idCard", card);
        }
        result.put("base", base);

        // 2. 家庭成员（同 household_no 的所有人）
        List<Map<String, Object>> family = new ArrayList<>();
        if (h != null && h.getHouseholdNo() != null) {
            List<Household> members = householdMapper.findByNo(h.getHouseholdNo());
            for (Household m : members) {
                Map<String, Object> fm = new LinkedHashMap<>();
                fm.put("name", m.getName());
                fm.put("relation", m.getRelation());
                fm.put("gender", m.getGender());
                fm.put("age", m.getAge());
                fm.put("idCard", m.getIdCard());
                fm.put("roles", m.getRoles());
                family.add(fm);
            }
        }
        result.put("family", family);

        // ===== 3. 低保 =====
        boolean dibaoActive = false;
        Map<String, Object> dibao = new LinkedHashMap<>();
        DibaoInfo d = dibaoMapper.findByIdCard(card);
        if (d != null) {
            boolean funded = d.getMonthlyAmount() != null && d.getMonthlyAmount().doubleValue() > 0;
            boolean notPaused = !"停保".equals(d.getDibaoStatus());
            dibaoActive = notPaused && funded;
            dibao.put("exists", true);
            dibao.put("active", dibaoActive);
            dibao.put("category", d.getDibaoCategory());
            dibao.put("status", d.getDibaoStatus());
            dibao.put("monthlyAmount", d.getMonthlyAmount());
            dibao.put("dibaoHeadIdCard", d.getDibaoHeadIdCard());
            dibao.put("relationToHead", d.getRelationToHead());
            dibao.put("isHead", card.equals(d.getDibaoHeadIdCard()));
            dibao.put("approvalDate", d.getApprovalDate());
            dibao.put("householdSize", d.getHouseholdSize());
            dibao.put("bankAccount", d.getBankAccount());
        } else {
            dibao.put("exists", false);
            dibao.put("active", false);
        }
        result.put("dibao", dibao);

        // ===== 4. 特困 =====
        boolean tekunActive = false;
        Map<String, Object> tekun = new LinkedHashMap<>();
        TekunInfo t = tekunMapper.findByIdCard(card);
        if (t != null) {
            tekunActive = !"停保".equals(t.getTekunStatus());
            tekun.put("exists", true);
            tekun.put("active", tekunActive);
            tekun.put("tekunType", t.getTekunType());
            tekun.put("careLevel", t.getCareLevel());
            tekun.put("status", t.getTekunStatus());
            tekun.put("monthlyAmount", t.getMonthlyAmount());
            tekun.put("careAmount", t.getCareAmount());
            tekun.put("approvalDate", t.getApprovalDate());
        } else {
            tekun.put("exists", false);
            tekun.put("active", false);
        }
        result.put("tekun", tekun);

        // ===== 5. 高龄 =====
        boolean gaolingActive = false;
        Map<String, Object> gaoling = new LinkedHashMap<>();
        GaolingInfo g = gaolingMapper.findByIdCard(card);
        if (g != null) {
            gaolingActive = !"停发".equals(g.getGaolingStatus()) && !"停保".equals(g.getGaolingStatus());
            gaoling.put("exists", true);
            gaoling.put("active", gaolingActive);
            gaoling.put("ageCategory", g.getAgeCategory());
            gaoling.put("age", g.getAge());
            gaoling.put("birthDate", g.getBirthDate());
            gaoling.put("status", g.getGaolingStatus());
            gaoling.put("monthlyAmount", g.getMonthlyAmount());
            gaoling.put("approvalDate", g.getApprovalDate());
        } else {
            gaoling.put("exists", false);
            gaoling.put("active", false);
        }
        result.put("gaoling", gaoling);

        // ===== 6. 两项补贴 =====
        boolean livingActive = false, nursingActive = false;
        Map<String, Object> subsidy = new LinkedHashMap<>();
        SubsidyInfo s = subsidyMapper.findByIdCard(card);
        if (s != null) {
            livingActive = "正常".equals(s.getLivingStatus());
            nursingActive = "正常".equals(s.getNursingStatus());
            subsidy.put("exists", true);
            subsidy.put("livingAmount", s.getLivingAmount());
            subsidy.put("livingStatus", s.getLivingStatus());
            subsidy.put("nursingAmount", s.getNursingAmount());
            subsidy.put("nursingStatus", s.getNursingStatus());
            subsidy.put("disabilityCategory", s.getDisabilityCategory());
            subsidy.put("disabilityLevel", s.getDisabilityLevel());
        } else {
            subsidy.put("exists", false);
        }
        result.put("subsidy", subsidy);

        // ===== 7. 残疾证 =====
        Map<String, Object> disability = new LinkedHashMap<>();
        DisabilityInfo dis = disabilityMapper.findByIdCard(card);
        if (dis != null) {
            disability.put("exists", true);
            disability.put("disabilityNo", dis.getDisabilityNo());
            disability.put("category", dis.getDisabilityCategory());
            disability.put("level", dis.getDisabilityLevel());
            disability.put("validityEnd", dis.getValidityEnd());
            if (dis.getValidityEnd() != null) {
                long days = ChronoUnit.DAYS.between(LocalDate.now(), dis.getValidityEnd());
                disability.put("daysToExpire", days);
                disability.put("expireSoon", days >= 0 && days <= 90);
                disability.put("expired", days < 0);
            }
        } else {
            disability.put("exists", false);
        }
        result.put("disability", disability);

        // ===== 8. 就业 =====
        boolean employed = false;
        Map<String, Object> emp = new LinkedHashMap<>();
        EmploymentInfo e = employmentMapper.findByIdCard(card);
        if (e != null) {
            employed = "已就业".equals(e.getEmploymentStatus());
            emp.put("exists", true);
            emp.put("employed", employed);
            emp.put("employmentStatus", e.getEmploymentStatus());
            emp.put("workType", e.getWorkType());
            emp.put("employer", e.getEmployer());
            emp.put("occupation", e.getOccupation());
            emp.put("startDate", e.getStartDate());
            emp.put("monthlyIncome", e.getMonthlyIncome());
        } else {
            emp.put("exists", false);
            emp.put("employed", false);
        }
        result.put("employment", emp);

        // ===== 9. 养老待遇 =====
        boolean pensionActive = false;
        Map<String, Object> pension = new LinkedHashMap<>();
        PensionInsurance p = pensionMapper.findByIdCard(card);
        if (p != null) {
            String status = p.getInsuranceStatus();
            pensionActive = "待遇人员".equals(status) || "职工待遇".equals(status) || "待遇申领".equals(status);
            pension.put("exists", true);
            pension.put("insuranceType", p.getInsuranceType());
            pension.put("insuranceStatus", status);
            pension.put("hasPension", pensionActive);
            pension.put("monthlyAmount", p.getMonthlyAmount());
            pension.put("startDate", p.getStartDate());
        } else {
            pension.put("exists", false);
            pension.put("hasPension", false);
        }
        result.put("pension", pension);

        // ===== 10. 困境儿童 =====
        boolean childActive = false;
        Map<String, Object> child = new LinkedHashMap<>();
        ChildInfo c = childMapper.findByIdCard(card);
        if (c != null) {
            childActive = "正常".equals(c.getSubsidyStatus());
            child.put("exists", true);
            child.put("childCategory", c.getChildCategory());
            child.put("subsidyStatus", c.getSubsidyStatus());
            child.put("subsidyStandard", c.getSubsidyStandard());
        } else {
            child.put("exists", false);
        }
        result.put("child", child);

        // ===== 汇总：在保类型数 =====
        int activeCount = 0;
        if (dibaoActive) activeCount++;
        if (tekunActive) activeCount++;
        if (gaolingActive) activeCount++;
        if (livingActive) activeCount++;
        if (nursingActive) activeCount++;
        if (employed) activeCount++;
        if (pensionActive) activeCount++;
        if (childActive) activeCount++;
        result.put("activeBenefitCount", activeCount);

        return result;
    }
}