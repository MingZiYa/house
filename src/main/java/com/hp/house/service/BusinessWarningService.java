package com.hp.house.service;

import com.hp.house.mapper.BusinessWarningMapper;
import com.hp.house.mapper.DeathWarningMapper;
import com.hp.house.mapper.HouseholdMapper;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 统一待办预警编排：聚合死亡核销（复用 DeathWarningMapper）+ 业务预警（超龄/大学生/过期）。
 * summary 返回有序卡片列表，detail 按类型白名单分发。
 */
@Service
public class BusinessWarningService {

    private final BusinessWarningMapper bizMapper;
    private final DeathWarningMapper deathMapper;
    private final HouseholdMapper householdMapper;

    public BusinessWarningService(BusinessWarningMapper bizMapper, DeathWarningMapper deathMapper,
                                  HouseholdMapper householdMapper) {
        this.bizMapper = bizMapper;
        this.deathMapper = deathMapper;
        this.householdMapper = householdMapper;
    }

    private static final String[][] CARD_DEFS = {
        {"newborn_household_incomplete", "新生儿档案待完善", "household 表中 status=新生儿，需完善居民信息", "info"},
        {"death_pending",          "死亡未核销",      "死者仍有待遇未停发，需去对应模块停保", "danger"},
        {"dup_benefit",            "低保特困重复享",   "一人同时在低保和特困正常发放，政策互斥", "danger"},
        {"gaoling_upcoming",       "高龄到龄提醒",    "提前 2 个月内满 80 岁还未申报高龄补贴", "info"},
        {"disability_expiring",    "残疾证到期提醒",  "30 天内有效期届满，需提醒换证", "warning"},
        {"benefit_expiring_soon",  "待遇即将到期",    "30 天内审批截止，提前准备停保", "warning"},
        {"dup_household",          "一人多户档案",    "同一身份证在多户档案中出现", "warning"},
        {"gaoling_underage",       "超龄享高龄",      "年龄未满 80 岁但高龄补贴仍正常发放", "warning"},
        {"student_employed",       "大学生误登记就业", "在读大学生同时有已就业记录", "warning"},
        {"expired_benefits",       "待遇过期未停",    "审批/保障截止日期已过但状态未停发", "danger"},
    };

    private static final Set<String> ALLOWED_TYPES = Set.of(
        "dup_benefit", "gaoling_underage", "student_employed", "expired_benefits",
        "gaoling_upcoming", "disability_expiring", "benefit_expiring_soon", "dup_household");

    public List<Map<String, Object>> summary() {
        long deathCount = countDeathPending();
        Map<String, Object> raw = bizMapper.summary();

        List<Map<String, Object>> list = new ArrayList<>();
        for (String[] def : CARD_DEFS) {
            long count;
            if ("death_pending".equals(def[0])) {
                count = deathCount;
            } else if ("newborn_household_incomplete".equals(def[0])) {
                count = householdMapper.countNewbornIncomplete();
            } else {
                count = toLong(raw == null ? null : raw.get(camelKey(def[0])));
            }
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

    public Map<String, Object> detail(String type) {
        Map<String, Object> result = new LinkedHashMap<>();
        if ("death_pending".equals(type)) {
            result.put("death", true);
            result.putAll(deathDetail());
        } else if ("newborn_household_incomplete".equals(type)) {
            result.put("death", false);
            result.put("data", householdMapper.findNewbornIncomplete());
        } else if (ALLOWED_TYPES.contains(type)) {
            result.put("death", false);
            result.put("data", bizMapper.findDetail(type));
        } else {
            result.put("death", false);
            result.put("data", new ArrayList<>());
        }
        return result;
    }

    /** 死亡预警走 DeathWarningMapper，返回总条数 */
    public Map<String, Object> deathDetail() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dibao", deathMapper.findDeadDibao());
        result.put("tekun", deathMapper.findDeadTekun());
        result.put("disability", deathMapper.findDeadDisability());
        result.put("subsidy", deathMapper.findDeadSubsidy());
        result.put("gaoling", deathMapper.findDeadGaoling());
        result.put("pension", deathMapper.findDeadPension());
        return result;
    }

    private long countDeathPending() {
        long total = 0;
        total += deathMapper.findDeadDibao().size();
        total += deathMapper.findDeadTekun().size();
        total += deathMapper.findDeadDisability().size();
        total += deathMapper.findDeadSubsidy().size();
        total += deathMapper.findDeadGaoling().size();
        total += deathMapper.findDeadPension().size();
        return total;
    }

    private static String camelKey(String snake) {
        String[] parts = snake.split("_");
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++)
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        return sb.toString();
    }

    private static long toLong(Object v) { return v == null ? 0L : ((Number) v).longValue(); }
}