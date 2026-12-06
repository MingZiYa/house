// 文件: src/main/java/com/hp/house/service/RoleSyncService.java
package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.mapper.HouseholdMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 「布尔位」身份标签反推同步（特困/高龄补贴/养老待遇 通用；低保因有低保+低边两位单独走 DibaoInfoService）。
 * 提供：单人 sync（返回 diff，供自动同步丢弃 / 手动同步展示）+ 全量对账 recalc。
 */
@Service
public class RoleSyncService {

    @Autowired
    private HouseholdMapper householdMapper;

    /**
     * 「不在册」关键词集（contains 判定）：
     *   停 / 注销 / 终止 / 死亡 / 去世 / 审核 / 空挂
     * 只要 status 里出现这些关键字之一，就视为 inactive。
     */
    private static final String[] PAUSED_KEYWORDS = {"停", "注销", "终止", "死亡", "去世", "审核", "空挂"};

    public boolean isActive(String status) {
        if (status == null) return true;
        String s = status.trim();
        if (s.isEmpty()) return true;
        for (String kw : PAUSED_KEYWORDS) {
            if (s.contains(kw)) return false;
        }
        return true;
    }

    /**
     * 单人：把「是否在册」刷到 household 的 is_xxx 字段 + roles 里的 tagLabel 位。
     * @param flagGetter  Household 上对应 is_xxx 字段的读取（如 Household::getIsTekun）
     * @param flagSetter  Household 上对应 is_xxx 字段的写入（(h,v)->h.setIsTekun(v)）
     * @return diff {idCard,name,from,to,action}；完全无变化返回 null
     */
    @Transactional
    public Map<String, Object> syncBooleanRole(String idCard, String tagLabel, boolean active,
                                               Function<Household, Integer> flagGetter,
                                               BiConsumer<Household, Integer> flagSetter) {
        if (idCard == null || idCard.isEmpty()) return null;
        Household h = householdMapper.findByIdCard(idCard);
        if (h == null) return null;
        int want = active ? 1 : 0;
        int cur = flagGetter.apply(h) == null ? 0 : flagGetter.apply(h);
        boolean hasTag = containsTag(h.getRoles(), tagLabel);
        if (cur == want && hasTag == active) return null;

        List<String> roles = new ArrayList<>();
        for (String r : (h.getRoles() == null ? "" : h.getRoles()).split(",")) {
            String t = r.trim();
            if (t.isEmpty() || t.equals(tagLabel)) continue;
            roles.add(t);
        }
        if (active) roles.add(tagLabel);
        Household patch = new Household();
        patch.setId(h.getId());
        flagSetter.accept(patch, want);
        patch.setRoles(String.join(",", roles));
        householdMapper.update(patch);

        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("idCard", idCard);
        diff.put("name", h.getName() == null ? "" : h.getName());
        diff.put("from", hasTag ? tagLabel : "（无）");
        diff.put("to",   active ? tagLabel : "（无）");
        diff.put("action", !hasTag && active ? "挂标" : (hasTag && !active ? "摘标" : "变更"));
        return diff;
    }

    /**
     * 全量对账：给一个「当前在册身份证集合」，让 household 里所有 tagLabel 位与之完全一致。
     * 内部自动覆盖两类：① activeIds 里的（挂/保持）；② household 里挂了 tagLabel 但不在 activeIds 的孤儿（摘标）。
     */
    @Transactional
    public List<Map<String, Object>> recalcBooleanRole(Set<String> activeIds, String tagLabel,
                                                       Function<Household, Integer> flagGetter,
                                                       BiConsumer<Household, Integer> flagSetter) {
        Set<String> toSync = new LinkedHashSet<>();
        if (activeIds != null) toSync.addAll(activeIds);
        for (Household h : householdMapper.findAll()) {
            String card = h.getIdCard();
            if (card == null || card.isEmpty() || toSync.contains(card)) continue;
            if (containsTag(h.getRoles(), tagLabel)) toSync.add(card);
        }
        List<Map<String, Object>> diffs = new ArrayList<>();
        for (String id : toSync) {
            Map<String, Object> d = syncBooleanRole(id, tagLabel,
                    activeIds != null && activeIds.contains(id), flagGetter, flagSetter);
            if (d != null) diffs.add(d);
        }
        return diffs;
    }

    private boolean containsTag(String roles, String tag) {
        if (roles == null) return false;
        for (String r : roles.split(",")) {
            if (r.trim().equals(tag)) return true;
        }
        return false;
    }

    /* ========== 统一死亡校验：任何业务「新增」前必查（与 isActive 是两码事，见下） ========== */

    /**
     * 生死判定唯一入口。★ 刻意不复用上面的 isActive —— 它判的是台账在册/停发（含「注销」「空挂」「审核」），
     * 户口迁出、待遇暂停的人都会被它误判；生死只认 household.status 的三个专属关键词。
     * 关键词口径来自 MedicalInsuranceService.isDeadStatus（同包直调，无需 import），全项目仅此一处定义。
     * 查无此人 → 一律放行（漏登不等于已故），与医保 insert 同一哲学。
     */
    public boolean isDead(String idCard) {
        if (idCard == null || idCard.trim().isEmpty()) return false;
        Household h = householdMapper.findByIdCard(idCard.trim());
        return h != null && MedicalInsuranceService.isDeadStatus(h.getStatus());
    }

    /**
     * 批量场景（Excel 导入、全量标签对账）专用：一次查库拿到全部死亡人员身份证。
     * 逐行调 isDead(idCard) 在几千行的导入里就是几千次单条查询，而这个集合本来就是
     * 全表扫一次的量 —— 也是养老/特困导入当初没堵上的真正原因：直接套 assertNotDead
     * 会抛异常，被外层 catch(Exception) 包成「Excel 解析失败」，一行死者毁掉整批。
     * 关键词判定仍然只此一处来源，本方法不做任何自己的字符串比较。
     */
    public Set<String> deadIdCards() {
        Set<String> cards = new LinkedHashSet<>();
        for (Household h : householdMapper.findAll()) {
            String card = h.getIdCard();
            if (card == null || card.trim().isEmpty()) continue;
            if (MedicalInsuranceService.isDeadStatus(h.getStatus())) cards.add(card.trim());
        }
        return cards;
    }

    /**
     * 新增前置断言：死亡则抛 IllegalArgumentException，消息里带姓名 + 状态 + 业务名，
     * 由各 Controller 现成的 catch(Exception e) → "新增失败: " + e.getMessage() 原样透出到前端红字。
     * @param biz 业务名，仅用于提示文案，如「养老参保」「高龄补贴」「特困供养」
     */
    public void assertNotDead(String idCard, String biz) {
        if (idCard == null || idCard.trim().isEmpty()) return;
        Household h = householdMapper.findByIdCard(idCard.trim());
        if (h == null || !MedicalInsuranceService.isDeadStatus(h.getStatus())) return;
        String who = h.getName() == null || h.getName().trim().isEmpty() ? idCard.trim() : h.getName().trim();
        throw new IllegalArgumentException("「" + who + "」居民状态为「" + h.getStatus() + "」，死亡人员不允许新增"
                + (biz == null || biz.trim().isEmpty() ? "业务" : biz.trim()));
    }
}
