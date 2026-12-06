package com.hp.house.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 「当前参保年度」的运行时源头，**仅服务于医保参保业务**。
 *
 * 唯一消费者是 MedicalInsuranceService（当年生效判定、趋势区间、批量同步写入年度、
 * household.insurance_type 重算）。养老保险、高龄补贴、两项补贴各自有独立的年度/月份语义，
 * 不要接这个值 —— 它们的有效时间基准在各自的 Service 里，混用会让一个开关牵动全系统。
 *
 * 两级取值：页面临时覆盖值 > application.properties 的 house.current-year > 系统自然年。
 * 覆盖值只活在内存里，重启即回到配置值 —— 这是刻意的：切换年度只改变「哪一年算当年」这个
 * 认定基准，不是数据迁移，所以没有任何调用方往业务表回写过年度。
 */
@Component
public class BusinessYearHolder {

    /** 配置里的默认年度，启动时固化，页面改不动它 */
    private final int configuredYear;
    /** 页面临时覆盖值；null = 未覆盖 */
    private volatile Integer overrideYear;

    public BusinessYearHolder(@Value("${house.current-year:}") String configured) {
        this.configuredYear = parse(configured);
    }

    /** 配置可能被写成 "2027年度" 或留空：抽 4 位数字，取不到就退回系统自然年 */
    private static int parse(String s) {
        if (s != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{4})").matcher(s.trim());
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return LocalDate.now().getYear();
    }

    public int getYear() {
        Integer o = overrideYear;
        return o != null ? o : configuredYear;
    }

    /** 给 contains / SQL LIKE 用的形态：恒为 4 位数字。
     *  原来直接把注入的原始串丢给 yearStr.contains(currentYear)，配置一写 "2027年度" 就漏匹配。 */
    public String get() {
        return String.valueOf(getYear());
    }

    public int getConfiguredYear() { return configuredYear; }
    public boolean isOverridden()  { return overrideYear != null; }
    public Integer getOverride()   { return overrideYear; }

    /** null 表示清除覆盖、回到配置默认 */
    public void set(Integer year) {
        if (year == null) { overrideYear = null; return; }
        if (year < 1990 || year > 2100) throw new IllegalArgumentException("业务年度必须在 1990~2100 之间");
        overrideYear = year;
    }

    /** 页面候选年：当前年前 3 后 2，并保证配置默认值一定在列表里（否则切远了就一键回不去） */
    public List<String> candidates() {
        int base = getYear();
        List<String> list = new ArrayList<>();
        for (int y = base - 3; y <= base + 2; y++) list.add(String.valueOf(y));
        String cfg = String.valueOf(configuredYear);
        if (!list.contains(cfg)) list.add(cfg);
        Collections.sort(list);
        return list;
    }
}
