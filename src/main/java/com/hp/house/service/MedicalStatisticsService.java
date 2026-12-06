package com.hp.house.service;

import com.hp.house.config.BusinessYearHolder;
import com.hp.house.mapper.MedicalInsuranceMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 医保统计：单年度缴费分布曲线（月/日粒度）。
 * 只读聚合，不写库、不做参保类型联动；annualSummary / trend 仍在 MedicalInsuranceService。
 */
@Service
public class MedicalStatisticsService {

    @Autowired
    private MedicalInsuranceMapper medicalInsuranceMapper;

    @Autowired
    private BusinessYearHolder businessYear;

    /**
     * 单年度内的缴费分布曲线。
     * grain=month 固定 12 格补全；grain=day 补全首末有数据日之间的空缺（跨度过大则退化为只画有数据的天）。
     * 年度用 insurance_year 圈定「哪一年的费」，横轴用 insurance_date 回答「什么时候缴的」。
     */
    public Map<String, Object> trendSeries(String grain, String year, String by, String type, String status, String group) {
        String axis = "fee".equals(by) ? "fee" : "date";
        // by=date 问的是「这一年的缴费动作」，缺省用自然年；by=fee 问的是「这一年度的费」，缺省用业务年度
        String y = (year == null || year.trim().isEmpty())
                ? (axis.equals("date") ? String.valueOf(LocalDate.now().getYear()) : businessYear.get())
                : year.trim();
        boolean monthly = "month".equals(grain);
        List<Map<String, Object>> raw = monthly
                ? medicalInsuranceMapper.trendByMonth(y, axis, type, status, group)
                : medicalInsuranceMapper.trendByDay(y, axis, type, status, group);

        long noDateCount = 0;
        TreeMap<Integer, Map<String, Object>> byMonth = new TreeMap<>();
        TreeMap<LocalDate, Map<String, Object>> byDay = new TreeMap<>();
        if (raw != null) {
            for (Map<String, Object> r : raw) {
                if (monthly) {
                    Object k = r.get("statMonth");
                    if (k == null) { noDateCount = toLong(r, "recordCount"); continue; }
                    byMonth.put(((Number) k).intValue(), r);
                } else {
                    Object k = r.get("statDate");
                    if (k == null) { noDateCount = toLong(r, "recordCount"); continue; }
                    LocalDate d = toLocalDate(k);
                    if (d == null) { noDateCount += toLong(r, "recordCount"); continue; }
                    byDay.put(d, r);
                }
            }
        }

        List<Map<String, Object>> points = new ArrayList<>();
        long filled = 0;
        if (monthly) {
            Map<Integer, List<Map<String, Object>>> dayBucket = monthDayDetail(y, axis, type, status, group);
            for (int m = 1; m <= 12; m++) {
                Map<String, Object> src = byMonth.get(m);
                if (src == null) filled++;
                Map<String, Object> p = seriesPoint(m + "月", src);
                p.put("days", dayBucket.getOrDefault(m, Collections.emptyList()));
                points.add(p);
            }
        } else if (!byDay.isEmpty()) {
            LocalDate first = byDay.firstKey();
            LocalDate last = byDay.lastKey();
            if (java.time.temporal.ChronoUnit.DAYS.between(first, last) > 400) {
                // 脏日期把轴撑开（比如混进 1970/2100）时只画真实有记录的天，不补零
                for (Map.Entry<LocalDate, Map<String, Object>> e : byDay.entrySet()) {
                    points.add(seriesPoint(e.getKey().format(MD), e.getValue()));
                }
            } else {
                for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
                    Map<String, Object> src = byDay.get(d);
                    if (src == null) filled++;
                    points.add(seriesPoint(d.format(MD), src));
                }
            }
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("grain", monthly ? "month" : "day");
        r.put("by", axis);
        r.put("year", y);
        r.put("points", points);
        r.put("filledSlots", filled);
        r.put("noDateCount", noDateCount);
        r.put("slots", points.size());
        r.put("peakLabel", peakLabel(points));
        return r;
    }

    private static final java.time.format.DateTimeFormatter MD =
            java.time.format.DateTimeFormatter.ofPattern("MM-dd");

    /** MySQL DATE 驱动返回类型不固定（java.sql.Date / LocalDate 都可能），逐个兜住 */
    private static LocalDate toLocalDate(Object v) {
        if (v instanceof LocalDate ld) return ld;
        if (v instanceof LocalDateTime ldt) return ldt.toLocalDate();
        if (v instanceof java.sql.Date sd) return sd.toLocalDate();
        if (v instanceof java.util.Date ud) return new java.sql.Timestamp(ud.getTime()).toLocalDateTime().toLocalDate();
        if (v instanceof java.time.temporal.TemporalAccessor ta) {
            try { return LocalDate.from(ta); } catch (Exception e) { return null; }
        }
        return null;
    }

    /**
     * 每月点上的「每日明细」，供曲线悬浮/点击提示使用。
     * 刻意复用 trendByDay 归月，与月度点的 trendByMonth 同口径。
     */
    private Map<Integer, List<Map<String, Object>>> monthDayDetail(String y, String by, String type, String status, String group) {
        Map<Integer, List<Map<String, Object>>> bucket = new HashMap<>();
        List<Map<String, Object>> dayRaw = medicalInsuranceMapper.trendByDay(y, by, type, status, group);
        if (dayRaw == null) return bucket;
        for (Map<String, Object> d : dayRaw) {
            LocalDate ld = toLocalDate(d.get("statDate"));
            if (ld == null) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", ld.format(MD));
            item.put("personCount", toLong(d, "personCount"));
            item.put("activeCount", toLong(d, "activeCount"));
            item.put("residentCount", toLong(d, "residentCount"));
            item.put("workerCount", toLong(d, "workerCount"));
            item.put("paymentTotal", d.getOrDefault("paymentTotal", 0));
            item.put("subsidyTotal", d.getOrDefault("subsidyTotal", 0));
            bucket.computeIfAbsent(ld.getMonthValue(), k -> new ArrayList<>()).add(item);
        }
        return bucket;
    }

    private static Map<String, Object> seriesPoint(String label, Map<String, Object> src) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("label", label);
        p.put("recordCount", toLong(src, "recordCount"));
        p.put("personCount", toLong(src, "personCount"));
        p.put("activeCount", toLong(src, "activeCount"));
        p.put("residentCount", toLong(src, "residentCount"));
        p.put("workerCount", toLong(src, "workerCount"));
        p.put("paymentTotal", src == null ? 0 : src.getOrDefault("paymentTotal", 0));
        p.put("subsidyTotal", src == null ? 0 : src.getOrDefault("subsidyTotal", 0));
        p.put("noRecord", src == null);
        return p;
    }

    /** 峰值出现在哪一天/哪一月 */
    private static String peakLabel(List<Map<String, Object>> points) {
        String label = null;
        long max = -1;
        for (Map<String, Object> p : points) {
            long v = toLong(p, "personCount");
            if (v > max) { max = v; label = (String) p.get("label"); }
        }
        return label;
    }

    private static long toLong(Map<String, Object> m, String k) {
        if (m == null) return 0L;
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }
}