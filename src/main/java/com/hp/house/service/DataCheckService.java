package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.mapper.DataCheckMapper;
import org.springframework.stereotype.Service;

import java.util.*;

/** 数据体检编排：把 summary 的原始计数整理成有序、带文案的卡片列表，明细按白名单分发。 */
@Service
public class DataCheckService {

    private final DataCheckMapper dataCheckMapper;

    public DataCheckService(DataCheckMapper dataCheckMapper) {
        this.dataCheckMapper = dataCheckMapper;
    }

    /** 体检项定义：key -> {名称, 说明, 严重色(danger/warning)}，顺序即前端展示顺序 */
    private static final String[][] DEFS = {
        // 单表
        {"bad_idcard",       "身份证格式非法", "非 15/18 位或含非法字符", "danger"},
        {"dup_idcard",       "重复身份证",     "同一身份证登记了多条居民", "danger"},
        {"gender_mismatch",  "性别与身份证不符", "身份证第 17 位奇偶与性别矛盾", "warning"},
        {"no_head",          "户内缺户主",     "该户在册成员无人标记为户主", "warning"},
        {"no_household_no",  "在册缺户号",     "正常状态居民未填户号", "warning"},
        {"no_phone",         "在册缺手机号",   "正常状态居民未填手机号", "warning"},
        // 跨表：死者仍享受待遇
        {"dead_dibao",       "死者仍享低保",   "死亡居民低保状态未停保", "danger"},
        {"dead_tekun",       "死者仍享特困",   "死亡居民特困状态未停发", "danger"},
        {"dead_gaoling",     "死者仍享高龄补贴", "死亡居民高龄补贴未停发", "danger"},
        {"dead_subsidy",     "死者仍享两项补贴", "死亡居民生活/护理补贴未停发", "danger"},
        {"dead_pension",     "死者仍领养老金", "死亡居民养老待遇仍在发放", "danger"},
        {"dead_medical",     "死者仍在参保",   "死亡居民医保状态仍为正常参保", "warning"},
        {"dead_disability",  "死者仍持证",     "死亡居民残疾人证未注销", "warning"},
    };

    private static final String[] SUMMARY_KEYS = {
        "badIdCard", "dupIdCard", "genderMismatch", "noHead", "noHouseholdNo", "noPhone",
        "deadDibao", "deadTekun", "deadGaoling", "deadSubsidy", "deadPension", "deadMedical", "deadDisability"
    };

    private static final Set<String> HOUSEHOLD_CHECKS = Set.of(
        "bad_idcard", "dup_idcard", "gender_mismatch", "no_head", "no_household_no", "no_phone");

    private static final Set<String> CROSS_CHECKS = Set.of(
        "dead_dibao", "dead_tekun", "dead_gaoling", "dead_subsidy", "dead_pension", "dead_medical", "dead_disability");

    private static final Set<String> ALLOWED = new HashSet<>();
    static { ALLOWED.addAll(HOUSEHOLD_CHECKS); ALLOWED.addAll(CROSS_CHECKS); }

    public List<Map<String, Object>> summary() {
        Map<String, Object> raw = dataCheckMapper.summary();
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < DEFS.length; i++) {
            String[] def = DEFS[i];
            long count = toLong(raw == null ? null : raw.get(SUMMARY_KEYS[i]));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", def[0]);
            item.put("label", def[1]);
            item.put("desc", def[2]);
            item.put("tone", def[3]);
            item.put("count", count);
            list.add(item);
        }
        return list;
    }

    public boolean isCross(String check) {
        return check != null && CROSS_CHECKS.contains(check);
    }

    /** 非白名单 key 一律空列表，防注入/乱传 */
    public List<Household> detail(String check) {
        if (check == null || !HOUSEHOLD_CHECKS.contains(check)) return new ArrayList<>();
        return dataCheckMapper.findDetail(check);
    }

    /** 跨表明细（死者仍享受待遇） */
    public List<Map<String, Object>> crossDetail(String check) {
        if (check == null || !CROSS_CHECKS.contains(check)) return new ArrayList<>();
        return dataCheckMapper.findCrossDetail(check);
    }

    private static long toLong(Object v) { return v == null ? 0L : ((Number) v).longValue(); }
}
