package com.hp.house.service;

import com.hp.house.entity.EmploymentInfo;
import com.hp.house.mapper.EmploymentInfoMapper;
import com.hp.house.util.AreaLevelUtil;
import com.hp.house.util.IdCardAgeUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 就业情况分析：把就业台账按「地域层级 / 就业方式 / 行业 / 收入段 / 组别 / 年龄 / 未就业原因」聚合。
 *
 * 地域分级的判定逻辑全在 AreaLevelUtil（纯函数、可单测），本类只负责取数、基准解析和分组计数。
 * 基准（本省/本市/本县）优先取配置 house.local-region，留空则退到 household.region 的众数，
 * 结果缓存在字段里 —— 众数不会因一条就业记录而变，故只在首次分析时查一次库。
 *
 * 聚合走内存而非 SQL：分级要做中文尾缀归一这种字符串活，塞进 CASE WHEN 会既难读又难测；
 * 就业台账是村/镇级体量（万行以内），一次拉齐再聚合的代价远小于维护一套 SQL 判定逻辑。
 */
@Service
public class EmploymentAnalysisService {

    /**
     * 内置基准：湖南省 / 郴州市 / 永兴县。
     * 绝不能只靠 properties 传中文 —— 该文件按 ISO-8859-1 解码，中文会变乱码导致比较全盘失配；
     * 而 @Value 的默认值只在属性缺失时生效，properties 里写了 house.local-region= 拿到的是空串。
     * 所以兜底常量必须留在这里（源文件 UTF-8，编译进 class 不会坏）。
     */
    private static final String BUILTIN_BASELINE = "湖南省/郴州市/永兴县";

    /** 收入区间标签：既用于分桶初始化，也用于告诉 namedBuckets 这批结果别按人数重排 */
    private static final String[] INCOME_ORDER =
        { "2000 以下", "2000-3999", "4000-5999", "6000-7999", "8000 及以上", "未填写" };

    private final EmploymentInfoMapper employmentInfoMapper;
    private final String localRegion;

    private volatile Baseline cachedBaseline;

    public EmploymentAnalysisService(EmploymentInfoMapper employmentInfoMapper,
                                     @Value("${house.local-region:}") String localRegion) {
        this.employmentInfoMapper = employmentInfoMapper;
        this.localRegion = localRegion;
    }

    // ==================== 基准 ====================

    /** 本县基准：省必填，市/县可缺（缺则该级不再细分，退到「待补」档） */
    private static final class Baseline {
        String province = "", city = "", county = "";
        String source = "none";     // config | derived | builtin | none
        String raw = "";

        boolean usable() { return !AreaLevelUtil.isBlank(province); }
        String label() {
            List<String> parts = new ArrayList<>();
            if (!province.isEmpty()) parts.add(province);
            if (!city.isEmpty()) parts.add(city);
            if (!county.isEmpty()) parts.add(county);
            return String.join(" / ", parts);
        }
    }

    private Baseline baseline() {
        Baseline b = cachedBaseline;
        if (b != null) return b;
        b = new Baseline();
        fill(b, localRegion, "config");
        if (!b.usable()) fill(b, employmentInfoMapper.findTopHouseholdRegion(), "derived");
        if (!b.usable()) fill(b, BUILTIN_BASELINE, "builtin");   // 空串配置也落到这一级
        cachedBaseline = b;
        return b;
    }

    private static void fill(Baseline b, String raw, String source) {
        String[] p = AreaLevelUtil.split(raw);
        if (p.length == 0) return;
        b.province = p.length > 0 ? p[0] : "";
        b.city = p.length > 1 ? p[1] : "";
        b.county = p.length > 2 ? p[2] : "";
        b.source = source;
        b.raw = raw == null ? "" : raw.trim();
    }

    /** 跨模块暴露同一基准（医保征缴页按参保地分级必须与就业分析同口径）：省/市/县/来源 四元组 */
    public String[] baselineNames() {
        Baseline b = baseline();
        return new String[]{ b.province, b.city, b.county, b.source };
    }

    // ==================== 聚合 ====================

    public Map<String, Object> analyze(String group) {
        Baseline b = baseline();
        String g = trimToNull(group);
        List<EmploymentInfo> rows = employmentInfoMapper.listForAnalysis(g);

        long employed = 0, unemployed = 0, socialYes = 0, socialNo = 0;
        double incomeSum = 0; int incomeN = 0;

        Map<String, Counter> area = new LinkedHashMap<>();
        for (String code : AreaLevelUtil.ORDER) area.put(code, new Counter());

        Map<String, Map<String, Long>> typeCross = new LinkedHashMap<>();
        Map<String, Counter> industry = new LinkedHashMap<>();
        Map<String, Long> incomeBuckets = new LinkedHashMap<>();
        for (String k : INCOME_ORDER) incomeBuckets.put(k, 0L);
        Map<String, long[]> byGroup = new LinkedHashMap<>();     // [已就业, 县外, 总数]
        Map<String, long[]> byAge = new LinkedHashMap<>();       // [已就业, 县外]
        Map<String, Long> unemployedReasons = new LinkedHashMap<>();

        for (EmploymentInfo e : rows) {
            boolean on = isEmployed(e);
            if (on) employed++; else unemployed++;

            String code = AreaLevelUtil.classify(e.getRegion(), b.province, b.city, b.county);
            boolean out = AreaLevelUtil.OUT_OF_COUNTY.contains(code);

            if (on) {
                area.get(code).add(e, flowKey(code, e.getRegion()));

                String wt = orOther(e.getWorkType(), "未填写就业方式");
                typeCross.computeIfAbsent(wt, k -> new LinkedHashMap<>()).merge(code, 1L, Long::sum);
                industry.computeIfAbsent(orOther(e.getIndustry(), "未填写行业"), k -> new Counter()).add(e, null);

                incomeBuckets.merge(incomeBucket(e.getMonthlyIncome()), 1L, Long::sum);
                if (e.getMonthlyIncome() != null && e.getMonthlyIncome().signum() > 0) {
                    incomeSum += e.getMonthlyIncome().doubleValue(); incomeN++;
                }
                if (e.getSocialSecurity() != null && e.getSocialSecurity() == 1) socialYes++; else socialNo++;

                String gName = orOther(e.getGroupName(), "未分组");
                long[] gc = byGroup.computeIfAbsent(gName, k -> new long[3]);
                gc[0]++; gc[2]++; if (out) gc[1]++;

                String ab = ageBucket(IdCardAgeUtil.age(e.getIdCard()));
                long[] ac = byAge.computeIfAbsent(ab, k -> new long[2]);
                ac[0]++; if (out) ac[1]++;
            } else {
                unemployedReasons.merge(orOther(e.getUnemployedReason(), "未说明原因"), 1L, Long::sum);
            }
        }

        long areaValid = area.get(AreaLevelUtil.IN_COUNTY).count + area.get(AreaLevelUtil.OUT_COUNTY).count
                       + area.get(AreaLevelUtil.IN_CITY).count + area.get(AreaLevelUtil.OUT_CITY).count
                       + area.get(AreaLevelUtil.IN_PROVINCE).count + area.get(AreaLevelUtil.OUT_PROVINCE).count;
        long outOfCounty = area.get(AreaLevelUtil.OUT_COUNTY).count
                         + area.get(AreaLevelUtil.OUT_CITY).count + area.get(AreaLevelUtil.OUT_PROVINCE).count;
        long toFix = area.get(AreaLevelUtil.UNKNOWN).count + area.get(AreaLevelUtil.EMPTY).count;

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("total", rows.size());
        overview.put("employed", employed);
        overview.put("unemployed", unemployed);
        overview.put("areaValid", areaValid);
        overview.put("outOfCounty", outOfCounty);
        overview.put("outRatio", pct(outOfCounty, employed));
        overview.put("inCounty", area.get(AreaLevelUtil.IN_COUNTY).count);
        overview.put("toFix", toFix);
        overview.put("socialYes", socialYes);
        overview.put("socialNo", socialNo);
        overview.put("avgIncome", incomeN == 0 ? 0 : round(incomeSum / incomeN));

        Map<String, Object> baseline = new LinkedHashMap<>();
        baseline.put("province", b.province);
        baseline.put("city", b.city);
        baseline.put("county", b.county);
        baseline.put("label", b.label());
        baseline.put("source", b.source);
        baseline.put("usable", b.usable());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("baseline", baseline);
        data.put("overview", overview);
        data.put("areaDist", areaDist(area, employed));
        data.put("outProvinceFlow", topSubs(area.get(AreaLevelUtil.OUT_PROVINCE).subs, 10));
        data.put("outCityFlow", topSubs(area.get(AreaLevelUtil.OUT_CITY).subs, 10));
        data.put("countyFlow", topSubs(area.get(AreaLevelUtil.OUT_COUNTY).subs, 10));
        data.put("workTypeCross", workTypeCross(typeCross));
        data.put("industryTop", counterToList(industry, 12, employed));
        data.put("incomeBuckets", namedBuckets(incomeBuckets, employed));
        data.put("groupDist", groupDist(byGroup));
        data.put("ageDist", ageDist(byAge));
        data.put("unemployedReasons", namedBuckets(unemployedReasons, unemployed));

        Map<String, Object> governance = new LinkedHashMap<>();
        governance.put("emptyRegion", area.get(AreaLevelUtil.EMPTY).count);
        governance.put("unknownRegion", area.get(AreaLevelUtil.UNKNOWN).count);
        governance.put("baselineSource", b.source);
        data.put("governance", governance);
        return data;
    }

    /** 明细穿透：area 见 AreaLevelUtil 常量，sub 为省名或市名；上限 5000：页面上的名单穿透只会传 300，导出会传满这个数取全量。
     * 原先写死 1000 时，导出「人员明细」会在超出后被静默截断且不报错，
     * 台账几千人的规模下这份名单就是残缺的 —— 宁可放宽也不要静默少给。
     */
    public List<Map<String, Object>> people(String area, String group, String sub, Integer limit) {
        Baseline b = baseline();
        String g = trimToNull(group), wantArea = trimToNull(area), wantSub = trimToNull(sub);
        List<EmploymentInfo> rows = employmentInfoMapper.listForAnalysis(g);
        List<Map<String, Object>> out = new ArrayList<>();

        for (EmploymentInfo e : rows) {
            if (!isEmployed(e)) continue;
            String code = AreaLevelUtil.classify(e.getRegion(), b.province, b.city, b.county);
            if (wantArea != null && !wantArea.equals(code)) continue;
            if (wantSub != null && !wantSub.equals(flowKey(code, e.getRegion()))) continue;
            out.add(personRow(e, code));
        }
        out.sort(Comparator.comparing(
                (Map<String, Object> m) -> m.get("monthlyIncome") == null
                        ? -1d : ((Number) m.get("monthlyIncome")).doubleValue()).reversed());

        int max = (limit == null || limit <= 0) ? 300 : Math.min(limit, 5000);
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    private Map<String, Object> personRow(EmploymentInfo e, String code) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("name", e.getHouseholdName());
        m.put("idCard", e.getIdCard());
        m.put("groupName", e.getGroupName());
        m.put("householdNo", e.getHouseholdNo());
        m.put("workType", e.getWorkType());
        m.put("industry", e.getIndustry());
        m.put("employer", e.getEmployer());
        m.put("region", e.getRegion());
        m.put("areaCode", code);
        m.put("areaLabel", AreaLevelUtil.label(code));
        m.put("monthlyIncome", e.getMonthlyIncome());
        m.put("age", IdCardAgeUtil.age(e.getIdCard()));
        m.put("socialSecurity", e.getSocialSecurity());
        return m;
    }

    // ==================== 组装 ====================

    private List<Map<String, Object>> areaDist(Map<String, Counter> area, long employed) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String code : AreaLevelUtil.ORDER) {
            Counter c = area.get(code);
            if (c.count == 0) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", code);
            m.put("label", AreaLevelUtil.label(code));
            m.put("count", c.count);
            m.put("pct", pct(c.count, employed));
            m.put("avgIncome", c.avgIncome());
            List<Map<String, Object>> top = topSubs(c.subs, 5);
            m.put("top", top);
            m.put("topKind", flowKind(code));
            out.add(m);
        }
        return out;
    }

    private List<Map<String, Object>> workTypeCross(Map<String, Map<String, Long>> typeCross) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, Long>> en : typeCross.entrySet()) {
            Map<String, Long> m = en.getValue();
            long total = m.values().stream().mapToLong(Long::longValue).sum();
            long inCounty   = m.getOrDefault(AreaLevelUtil.IN_COUNTY, 0L);
            long outCounty  = m.getOrDefault(AreaLevelUtil.OUT_COUNTY, 0L);
            long outCity    = m.getOrDefault(AreaLevelUtil.OUT_CITY, 0L);
            long outProv    = m.getOrDefault(AreaLevelUtil.OUT_PROVINCE, 0L);
            long pending    = m.getOrDefault(AreaLevelUtil.IN_CITY, 0L) + m.getOrDefault(AreaLevelUtil.IN_PROVINCE, 0L);
            long bad        = m.getOrDefault(AreaLevelUtil.UNKNOWN, 0L) + m.getOrDefault(AreaLevelUtil.EMPTY, 0L);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", en.getKey());
            row.put("total", total);
            row.put("inCounty", inCounty);
            row.put("outCounty", outCounty);
            row.put("outCity", outCity);
            row.put("outProvince", outProv);
            row.put("pending", pending);
            row.put("unknown", bad);
            row.put("outRatio", pct(outCounty + outCity + outProv, total));
            out.add(row);
        }
        out.sort(Comparator.comparingLong((Map<String, Object> r) -> -((Number) r.get("total")).longValue()));
        return out;
    }

    private List<Map<String, Object>> counterToList(Map<String, Counter> src, int topN, long base) {
        List<Map<String, Object>> out = new ArrayList<>();
        src.entrySet().stream()
           .sorted(Comparator.comparingLong((Map.Entry<String, Counter> e) -> e.getValue().count).reversed())
           .limit(topN)
           .forEach(en -> {
               Map<String, Object> m = new LinkedHashMap<>();
               m.put("name", en.getKey());
               m.put("count", en.getValue().count);
               m.put("pct", pct(en.getValue().count, base));
               m.put("avgIncome", en.getValue().avgIncome());
               out.add(m);
           });
        return out;
    }

    private List<Map<String, Object>> namedBuckets(Map<String, Long> src, long base) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, Long> en : src.entrySet()) {
            if (en.getValue() == 0) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", en.getKey());
            m.put("count", en.getValue());
            m.put("pct", pct(en.getValue(), base));
            out.add(m);
        }
        // 收入区间要保持由低到高的区间序，其余（未就业原因）按人数降序
        boolean isIncomeAxis = out.stream().allMatch(r -> {
            for (String k : INCOME_ORDER) if (k.equals(r.get("name"))) return true;
            return false;
        });
        if (!isIncomeAxis && !out.isEmpty()) {
            out.sort(Comparator.comparingLong((Map<String, Object> r) -> -((Number) r.get("count")).longValue()));
        }
        return out;
    }

    private List<Map<String, Object>> groupDist(Map<String, long[]> src) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, long[]> en : src.entrySet()) {
            long[] v = en.getValue();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", en.getKey());
            m.put("employed", v[0]);
            m.put("outOfCounty", v[1]);
            m.put("pct", pct(v[0], v[2]));      // 该组劳动力登记率
            m.put("outRatio", pct(v[1], v[0])); // 其中的跨县外出占比
            out.add(m);
        }
        out.sort(Comparator.comparingLong(r -> -((Number) r.get("employed")).longValue()));
        return out;
    }

    private List<Map<String, Object>> ageDist(Map<String, long[]> src) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String k : new String[]{"16-24 岁", "25-34 岁", "35-44 岁", "45-54 岁", "55-63 岁", "身份证未登记"}) {
            long[] v = src.get(k);
            if (v == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", k);
            m.put("count", v[0]);
            m.put("outOfCounty", v[1]);
            m.put("outRatio", pct(v[1], v[0]));
            out.add(m);
        }
        return out;
    }

    private static final class Counter {
        long count;
        double incomeSum;
        int incomeN;
        final Map<String, Long> subs = new LinkedHashMap<>();

        void add(EmploymentInfo e, String sub) {
            count++;
            BigDecimal bi = e.getMonthlyIncome();
            if (bi != null && bi.signum() > 0) { incomeSum += bi.doubleValue(); incomeN++; }
            if (!AreaLevelUtil.isBlank(sub)) subs.merge(sub, 1L, Long::sum);
        }

        Object avgIncome() { return incomeN == 0 ? 0 : round(incomeSum / incomeN); }
    }

    private static List<Map<String, Object>> topSubs(Map<String, Long> subs, int n) {
        List<Map<String, Object>> out = new ArrayList<>();
        subs.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(n)
            .forEach(en -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", en.getKey());
                m.put("count", en.getValue());
                out.add(m);
            });
        return out;
    }

    /**
     * 流向键：取区划串里「第一个与本县不同的层级」。省外→看省份，市外省内→看城市，
     * 市内县外→看区县（这一档此前错取了市名，导致整个郴州市只聚成一条，卡片失去意义）。
     * 县内、层级待补、地点待规范一律返回空：这些档位没有有效的"流向"可言，
     * 宁可让卡片显示暂无，也不要拿"郴州市"这种全档同名的值去冒充分布。
     */
    private static String flowKey(String code, String region) {
        if (AreaLevelUtil.OUT_PROVINCE.equals(code)) return AreaLevelUtil.provinceOf(region);
        if (AreaLevelUtil.OUT_CITY.equals(code))     return AreaLevelUtil.cityOf(region);
        if (AreaLevelUtil.OUT_COUNTY.equals(code))   return AreaLevelUtil.countyOf(region);
        return "";
    }

    /** 与 flowKey 一一对应的层级名，供前端悬浮提示和导出表头复用 */
    private static String flowKind(String code) {
        if (AreaLevelUtil.OUT_PROVINCE.equals(code)) return "省份";
        if (AreaLevelUtil.OUT_CITY.equals(code))     return "城市";
        if (AreaLevelUtil.OUT_COUNTY.equals(code))   return "区县";
        return "";
    }

    private static String incomeBucket(BigDecimal v) {
        if (v == null || v.signum() <= 0) return "未填写";
        double d = v.doubleValue();
        if (d < 2000) return "2000 以下";
        if (d < 4000) return "2000-3999";
        if (d < 6000) return "4000-5999";
        if (d < 8000) return "6000-7999";
        return "8000 及以上";
    }

    private static String ageBucket(Integer a) {
        if (a == null) return "身份证未登记";
        if (a <= 24) return "16-24 岁";
        if (a <= 34) return "25-34 岁";
        if (a <= 44) return "35-44 岁";
        if (a <= 54) return "45-54 岁";
        return "55-63 岁";
    }

    private static boolean isEmployed(EmploymentInfo e) {
        return e.getEmploymentStatus() != null && "已就业".equals(e.getEmploymentStatus().trim());
    }

    private static String orOther(String s, String dft) {
        String t = trimToNull(s);
        return t == null ? dft : t;
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** 占比百分数，保留 1 位；分母为 0 返回 0 而不是 NaN */
    private static double pct(long part, long total) {
        if (total <= 0) return 0d;
        return round(part * 100d / total);
    }

    private static double round(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
