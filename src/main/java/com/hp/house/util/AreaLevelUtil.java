package com.hp.house.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 就业地点的「地域层级」判定：把 employment_info.region（省/市/县，'/' 分隔，见 RegionCascader）
 * 相对本县基准分成 县内 / 市内县外 / 市外省内 / 省外 等档，供就业分析页统计。
 *
 * 只用中文名比较，不依赖 adcode —— region 存的就是级联中文名，且历史数据可能是手输自由文本。
 * 名称比较做了行政尾缀归一 + 前缀兜底；任何一端缺层级就退到「待补」档而不是猜，
 * 原则是宁可少判不可错判：错判会让外出务工统计口径失真，补录提示反而能推动数据治理。
 */
public final class AreaLevelUtil {

    /** 县内就业（基准县内） */
    public static final String IN_COUNTY = "IN_COUNTY";
    /** 市内县外：同市不同县 */
    public static final String OUT_COUNTY = "OUT_COUNTY";
    /** 同市，但记录没填到县 */
    public static final String IN_CITY = "IN_CITY";
    /** 市外省内 */
    public static final String OUT_CITY = "OUT_CITY";
    /** 同省，但记录没填到市 */
    public static final String IN_PROVINCE = "IN_PROVINCE";
    /** 省外就业 */
    public static final String OUT_PROVINCE = "OUT_PROVINCE";
    /** 未填就业地点 */
    public static final String EMPTY = "EMPTY";
    /** 有值但对不上区划（自由文本 / 无分隔符），需补录 */
    public static final String UNKNOWN = "UNKNOWN";

    /** 由近及远的固定展示顺序，两类待治理数据垫底 */
    public static final List<String> ORDER = Arrays.asList(
            IN_COUNTY, OUT_COUNTY, IN_CITY, OUT_CITY, IN_PROVINCE, OUT_PROVINCE, UNKNOWN, EMPTY);

    /** 算「跨县外出」的三档：待补档不计入，避免把数据缺口当成外出人数 */
    public static final List<String> OUT_OF_COUNTY =
            Arrays.asList(OUT_COUNTY, OUT_CITY, OUT_PROVINCE);

    private AreaLevelUtil() {}

    public static String label(String code) {
        if (code == null) return "";
        switch (code) {
            case IN_COUNTY:    return "县内就业";
            case OUT_COUNTY:   return "市内县外";
            case IN_CITY:      return "市内·县待补";
            case OUT_CITY:     return "市外省内";
            case IN_PROVINCE:  return "省内·市待补";
            case OUT_PROVINCE: return "省外就业";
            case UNKNOWN:      return "地点待规范";
            case EMPTY:        return "未填就业地点";
            default:           return code;
        }
    }

    /** 兼容 '/'、','、'，'、'、' 与空白分隔；最多取三级，多余丢弃 */
    public static String[] split(String region) {
        if (region == null) return new String[0];
        String[] raw = region.trim().split("[/,，、\\s]+");
        List<String> out = new ArrayList<>(3);
        for (String p : raw) {
            String t = p.trim();
            if (t.isEmpty()) continue;
            out.add(t);
            if (out.size() == 3) break;
        }
        return out.toArray(new String[0]);
    }

    public static String provinceOf(String region) {
        String[] p = split(region);
        return p.length > 0 ? p[0] : "";
    }

    public static String cityOf(String region) {
        String[] p = split(region);
        return p.length > 1 ? p[1] : "";
    }

    /** 第三段（县/区/县级市）：市内县外这一档只有按它聚合才有区分度 */
    public static String countyOf(String region) {
        String[] p = split(region);
        return p.length > 2 ? p[2] : "";
    }

    /** 「湘西土家族苗族自治州」「长沙市」「长沙县」「浏阳市」都归一到主体名 */
    private static final String[] SUFFIXES = {
        "特别行政区", "自治区", "自治州", "自治县", "地区", "盟", "省", "市", "区", "县", "旗"
    };

    static String norm(String name) {
        if (name == null) return "";
        String s = name.trim().replaceAll("[\\s　·.\\-_]", "");
        boolean changed = true;
        while (changed && s.length() > 2) {
            changed = false;
            for (String suf : SUFFIXES) {
                if (s.endsWith(suf) && s.length() - suf.length() >= 2) {
                    s = s.substring(0, s.length() - suf.length());
                    changed = true;
                    break;
                }
            }
        }
        return s;
    }

    /** 任一端为空即返回 false：缺层级由 classify 走「待补」，不在这里当成不同地区 */
    public static boolean sameArea(String a, String b) {
        if (isBlank(a) || isBlank(b)) return false;
        String x = norm(a), y = norm(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;
        return x.length() >= 2 && y.length() >= 2 && (x.startsWith(y) || y.startsWith(x));
    }

    /**
     * 分级主入口。bp/bc/bk = 基准的省/市/县名，允许只填到省或市（缺的那级不再细分）。
     * 无基准（既没配置也推导不出）时，凡有 region 一律 UNKNOWN —— 不编造结论。
     *
     * 只有一段的串（无分隔符的自由文本，如「郴州永兴」「湖南省」「广东东莞」）走 classifyFlat：
     * 按「县 → 市 → 省」的顺序做包含匹配，全都不中就 UNKNOWN。
     * 早先这里写的是「同省路径要求至少填到市，否则 UNKNOWN」，结果是「湖南省」这种明确的省内
     * 数据被踢进待治理档，而「郴州永兴」这种没写省的县内数据被误判成省外 —— 两头都错。
     */
    public static String classify(String region, String bp, String bc, String bk) {
        if (isBlank(region)) return EMPTY;
        String[] p = split(region);
        if (p.length == 0) return EMPTY;
        if (isBlank(bp)) return UNKNOWN;
        if (p.length == 1) return classifyFlat(p[0], bp, bc, bk);

        String prov = p[0];
        String city = p.length > 1 ? p[1] : "";
        String cty  = p.length > 2 ? p[2] : "";

        if (!sameArea(prov, bp)) return OUT_PROVINCE;
        if (isBlank(bc) || isBlank(city)) return IN_PROVINCE;
        if (!sameArea(city, bc)) return OUT_CITY;
        if (isBlank(bk) || isBlank(cty)) return IN_CITY;
        return sameArea(cty, bk) ? IN_COUNTY : OUT_COUNTY;
    }

    /** 无分隔符整串的兜底判定：先县、再市、再省，都不中才算待规范 */
    private static String classifyFlat(String one, String bp, String bc, String bk) {
        String s = norm(one);
        if (s.isEmpty()) return UNKNOWN;
        String k = norm(bk);
        if (!k.isEmpty() && s.contains(k)) return IN_COUNTY;
        String c = norm(bc);
        if (!c.isEmpty() && s.contains(c)) return OUT_COUNTY;
        if (s.contains(norm(bp))) return IN_PROVINCE;
        return UNKNOWN;
    }

    public static boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }
}
