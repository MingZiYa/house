package com.hp.house.service;

import com.hp.house.entity.*;
import com.hp.house.mapper.*;
import com.hp.house.util.IdCardAgeUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 低保户级业务层。
 * 新代码，与 DibaoInfoService 完全隔离；老 dibao_info 表一行不动。
 */
@Slf4j
@Service
public class DibaoHouseholdService {

    @Autowired private DibaoHouseholdMapper householdMapper;
    @Autowired private DibaoDependentMapper  dependentMapper;
    @Autowired private DibaoElectricMapper   electricMapper;
    @Autowired private DibaoInfoMapper       dibaoInfoMapper;   // 复用老 Mapper 查成员
    @Autowired private DibaoInfoService      dibaoInfoService;  // 标签反推同步（household 表）

    // ========== 户级分页列表（新首页用） ==========

    public Map<String, Object> listPaged(String keyword, String status, int page, int size) {
        int offset = (page - 1) * size;
        List<DibaoHousehold> records = householdMapper.listPaged(keyword, status, offset, size);
        int total = householdMapper.countPaged(keyword, status);
        Map<String, Object> r = new HashMap<>();
        r.put("records", records);
        r.put("total", total);
        r.put("page", page);
        r.put("size", size);
        return r;
    }

    /** 导出专用：全量查，忽略分页 */
    public List<DibaoHousehold> listAllForExport(String keyword, String status) {
        return householdMapper.listAll(keyword, status);
    }

    // ========== 核心：一户完整信息（4 块数据打包返回） ==========

    @Transactional(readOnly = true)
    public Map<String, Object> getFullHousehold(String headIdCard) {
        DibaoHousehold household = householdMapper.findByHeadIdCard(headIdCard);
        if (household == null) return null;

        Long hid = household.getHouseholdId();

        // ① 成员（老 dibao_info，复用老 Mapper 方法）
        List<DibaoInfo> members = dibaoInfoMapper.findByHeads(
            java.util.List.of(headIdCard), false);

        // ② 抚养人
        List<DibaoDependent> dependents = dependentMapper.findByHouseholdId(hid);

        // ③ 电费号（一户一条）
        DibaoElectric electric = electricMapper.findByHouseholdId(hid);

        Map<String, Object> r = new HashMap<>();
        r.put("household", household);
        r.put("members", members);
        r.put("dependents", dependents);
        r.put("electric", electric);   // null 表示还没填
        return r;
    }

    // ========== 户级 CRUD ==========

    @Transactional
    public DibaoHousehold saveHousehold(DibaoHousehold h) {
        boolean isNew = (h.getHouseholdId() == null);
        if (isNew) {
            householdMapper.insert(h);
        } else {
            DibaoHousehold old = householdMapper.findById(h.getHouseholdId());
            if (old != null) {
                String oldSt = old.getDibaoStatus();
                String newSt = h.getDibaoStatus();
                // 🟢 审批通过：审核中/不符合/停保 → 正常（改为正常前必须先填审批日期）
                if (!"正常".equals(oldSt) && "正常".equals(newSt)) {
                    if (h.getApprovalDate() == null) {
                        throw new IllegalArgumentException("审批日期不能为空！请先填写审批日期后再将状态改为正常");
                    }
                    int cnt = dibaoInfoMapper.updateStatusByHeadIdCard(h.getHeadIdCard(), "正常", "审核中");
                    cnt += dibaoInfoMapper.updateStatusByHeadIdCard(h.getHeadIdCard(), "正常", "不符合条件");
                    log.info("🟢 户 {} 审批通过，联动 {} 名成员 → 正常", h.getHeadIdCard(), cnt);
                }
                // 🔴 停保：正常 → 停保
                if ("正常".equals(oldSt) && "停保".equals(newSt)) {
                    int cnt = dibaoInfoMapper.updateStatusByHeadIdCard(h.getHeadIdCard(), "停保", "正常");
                    log.info("🔴 户 {} 停保，联动 {} 名正常成员 → 停保", h.getHeadIdCard(), cnt);
                }
                // ❌ 审批驳回：审核中 → 不符合条件
                if ("审核中".equals(oldSt) && "不符合条件".equals(newSt)) {
                    int cnt = dibaoInfoMapper.updateStatusByHeadIdCard(h.getHeadIdCard(), "不符合条件", "审核中");
                    log.info("❌ 户 {} 审批驳回，联动 {} 名审核中成员 → 不符合条件", h.getHeadIdCard(), cnt);
                }
                // ♻️ 恢复：停保 → 正常
                if ("停保".equals(oldSt) && "正常".equals(newSt)) {
                    int cnt = dibaoInfoMapper.updateStatusByHeadIdCard(h.getHeadIdCard(), "正常", "停保");
                    log.info("♻️ 户 {} 恢复，联动 {} 名停保成员 → 正常", h.getHeadIdCard(), cnt);
                }
            }
            householdMapper.update(h);
        }
        // ★ 无论新建还是更新，只要 dibao_info 成员状态有变动，必须把 household 表的低保/低边标签也刷齐
        syncAllMemberTags(h.getHeadIdCard());
        return householdMapper.findById(h.getHouseholdId());
    }

    /**
     * 给一户所有成员刷 household 表的低保/低边标签（DibaoInfoService.syncDibaoToHousehold 批量版）。
     * 户级状态变更、新建、删除时都要调，保证首页/户籍列表标签实时同步。
     */
    private void syncAllMemberTags(String headIdCard) {
        if (headIdCard == null || headIdCard.isEmpty()) return;
        List<String> cards = dibaoInfoMapper.listMemberIdCards(headIdCard);
        // 户主自己也可能在 household 表有记录
        cards.add(headIdCard);
        for (String card : cards) {
            dibaoInfoService.syncDibaoToHousehold(card);
        }
    }

    /**
     * 🆕 批量创建：一个事务写 household + 批量 dibao_info 成员
     */
    @Transactional
    public DibaoHousehold batchCreate(Map<String, Object> hMap, List<Map<String, Object>> mList) {
        // 1. 建 household
        DibaoHousehold h = mapToHousehold(hMap);
        householdMapper.insert(h);

        // 2. 批量建 dibao_info
        String headIdCard = h.getHeadIdCard();
        if (mList != null && !mList.isEmpty()) {
            // 先查已存在的（防重复）
            List<DibaoInfo> existing = dibaoInfoMapper.findByHeads(List.of(headIdCard), false);
            Set<String> existingCards = new HashSet<>();
            for (DibaoInfo e : existing) existingCards.add(e.getIdCard());

            for (Map<String, Object> m : mList) {
            String idCard = (String) m.get("idCard");
            if (idCard == null || existingCards.contains(idCard)) continue;
            DibaoInfo di = mapToDibaoInfo(m, h);
            dibaoInfoMapper.insert(di);
        }
        }
        // ★ 新建户如果户级状态是"正常"，也要立刻把 household 标签挂上
        if ("正常".equals(h.getDibaoStatus())) {
            syncAllMemberTags(headIdCard);
        }
        return householdMapper.findById(h.getHouseholdId());
    }

    private DibaoHousehold mapToHousehold(Map<String, Object> m) {
        DibaoHousehold h = new DibaoHousehold();
        h.setHeadIdCard((String) m.get("headIdCard"));
        h.setHeadName((String) m.get("headName"));
        h.setDibaoNo((String) m.get("dibaoNo"));
        h.setDibaoType((String) m.get("dibaoType"));
        h.setDibaoCategory((String) m.get("dibaoCategory"));
        h.setDibaoStatus((String) m.getOrDefault("dibaoStatus", "审核中"));
        String ad = (String) m.get("approvalDate"); if (ad != null && !ad.isBlank()) h.setApprovalDate(LocalDate.parse(ad));
        String ed = (String) m.get("endDate"); if (ed != null && !ed.isBlank()) h.setEndDate(LocalDate.parse(ed));
        h.setMonthlyAmount(toBigDecimal(m.get("monthlyAmount")));
        h.setAnnualAmount(toBigDecimal(m.get("annualAmount")));
        h.setPaymentMethod((String) m.get("paymentMethod"));
        h.setBankAccount((String) m.get("bankAccount"));
        h.setBankName((String) m.get("bankName"));
        h.setApplyReason((String) m.get("applyReason"));
        h.setHouseholdSize(toInt(m.get("householdSize")));
        h.setAddress((String) m.get("address"));
        h.setWorkerName((String) m.get("workerName"));
        h.setWorkerPhone((String) m.get("workerPhone"));
        h.setRemark((String) m.get("remark"));
        return h;
    }

    private DibaoInfo mapToDibaoInfo(Map<String, Object> m, DibaoHousehold h) {
        DibaoInfo di = new DibaoInfo();
        di.setDibaoHeadIdCard(h.getHeadIdCard());
        di.setIdCard((String) m.get("idCard"));
        di.setHouseholdName((String) m.get("householdName"));
        di.setRelationToHead((String) m.get("relationToHead"));
        di.setDibaoType(h.getDibaoType());
        // 成员自己选的保障类型优先，没选才继承户级
        String mCat = (String) m.get("dibaoCategory");
        di.setDibaoCategory((mCat != null && !mCat.isBlank()) ? mCat : h.getDibaoCategory());
        // 成员状态跟户级走：补录历史户（户级=正常）→ 成员直接正常；新建申请（户级=审核中）→ 成员审核中
        di.setDibaoStatus("正常".equals(h.getDibaoStatus()) ? "正常" : "审核中");
        if (h.getApprovalDate() != null) di.setApprovalDate(h.getApprovalDate());
        di.setMonthlyAmount(toBigDecimal(m.get("monthlyAmount")));
        di.setAnnualAmount(toBigDecimal(m.get("annualAmount")));
        di.setHouseholdSize(h.getHouseholdSize());
        di.setBankAccount(h.getBankAccount());
        di.setBankName(h.getBankName());
        di.setPaymentMethod(h.getPaymentMethod());
        di.setAddress(h.getAddress());
        return di;
    }

    private BigDecimal toBigDecimal(Object v) {
        if (v == null) return BigDecimal.ZERO;
        if (v instanceof BigDecimal) return (BigDecimal) v;
        return new BigDecimal(v.toString());
    }
    private int toInt(Object v) {
        if (v == null) return 1;
        if (v instanceof Number) return ((Number) v).intValue();
        return Integer.parseInt(v.toString());
    }

    @Transactional
    public boolean deleteHousehold(Long householdId) {
        DibaoHousehold h = householdMapper.findById(householdId);
        if (h == null) return false;

        // 🛡️ 状态校验：正在保（正常）的户禁止删除，防止误删
        if ("正常".equals(h.getDibaoStatus())) {
            throw new IllegalArgumentException(
                "户「" + h.getHeadName() + "」当前状态为【正常】（正在保障中），禁止删除！"
              + " 如需移除，请先将状态改为「停保」或「不符合条件」后再操作。"
            );
        }

        // ★ 先把 household 表里所有人的低保/低边标签摘掉（删 dibao_info 前先记身份证号）
        List<String> memberCards = dibaoInfoMapper.listMemberIdCards(h.getHeadIdCard());
        List<String> allCards = new ArrayList<>(memberCards);
        allCards.add(h.getHeadIdCard());

        // 🆕 级联清理 dibao_info（成员全删，防止孤儿记录）
        dibaoInfoMapper.deleteByIdCard(h.getHeadIdCard());  // 户主行
        for (String card : memberCards) dibaoInfoMapper.deleteByIdCard(card);

        // ★ 关键：dibao_info 清空后，household 表里所有人的低保/低边标签必须全部摘掉
        // （RoleSyncService 会基于最新的 dibao_info 状态做反推，此时查不到 → 摘标）
        for (String card : allCards) {
            try { dibaoInfoService.syncDibaoToHousehold(card); } catch (Exception ex) {
                log.warn("摘标签失败 {}: {}", card, ex.getMessage());
            }
        }

        // 级联清理抚养人、电费号
        dependentMapper.deleteByHouseholdId(householdId);
        DibaoElectric e = electricMapper.findByHouseholdId(householdId);
        if (e != null) electricMapper.deleteById(e.getId());

        int row = householdMapper.deleteById(householdId);
        log.info("🗑️ 删除低保户 {}（身份证 {}），清理 dibao_info {} 条",
            h.getHeadName(), h.getHeadIdCard(), memberCards.size() + 1);
        return row > 0;
    }

    // ========== 抚养人 CRUD ==========

    @Transactional
    public DibaoDependent addDependent(Long householdId, DibaoDependent d) {
        validateDependent(d);
        d.setHouseholdId(householdId);
        dependentMapper.insert(d);
        return dependentMapper.findById(d.getId());
    }

    @Transactional
    public DibaoDependent updateDependent(DibaoDependent d) {
        validateDependent(d);
        dependentMapper.update(d);
        return dependentMapper.findById(d.getId());
    }

    /** 抚养人/赡养人身份证校验：非空 + 格式合法 + 不能跟户主重复（防止误录） */
    private void validateDependent(DibaoDependent d) {
        if (d == null) throw new IllegalArgumentException("抚养人数据为空");
        // 姓名必填
        if (d.getName() == null || d.getName().trim().isEmpty())
            throw new IllegalArgumentException("抚养人姓名不能为空");
        // 身份证必填
        if (d.getIdCard() == null || d.getIdCard().trim().isEmpty())
            throw new IllegalArgumentException("抚养人身份证号不能为空");
        String card = d.getIdCard().trim();
        // 格式校验：IdCardAgeUtil 返回 null = 非法
        Integer age = IdCardAgeUtil.age(card);
        if (age == null) {
            // 再给具体错误：长度不对还是生日不对
            if (card.length() != 15 && card.length() != 18)
                throw new IllegalArgumentException("抚养人身份证号格式错误：应为 15 或 18 位，当前 " + card.length() + " 位");
            throw new IllegalArgumentException("抚养人身份证号无效：出生日期不合法或校验码错误");
        }
        // 跟户主身份证不能相同（用 householdId 反查户主）
        if (d.getHouseholdId() != null) {
            DibaoHousehold h = householdMapper.findById(d.getHouseholdId());
            if (h != null && card.equals(h.getHeadIdCard()))
                throw new IllegalArgumentException("抚养人身份证号与户主相同，请填写其他家庭成员");
        }
    }

    @Transactional
    public boolean deleteDependent(Long id) {
        return dependentMapper.deleteById(id) > 0;
    }

    // ========== 电费号 upsert（一户一条） ==========

    @Transactional
    public DibaoElectric saveElectric(Long householdId, DibaoElectric e) {
        DibaoElectric exist = electricMapper.findByHouseholdId(householdId);
        if (exist != null) {
            e.setId(exist.getId());
            electricMapper.update(e);
        } else {
            e.setHouseholdId(householdId);
            electricMapper.insert(e);
        }
        return electricMapper.findByHouseholdId(householdId);
    }

    @Transactional
    public boolean deleteElectric(Long id) {
        return electricMapper.deleteById(id) > 0;
    }
}