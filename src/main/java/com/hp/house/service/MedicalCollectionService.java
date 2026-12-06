package com.hp.house.service;

import com.hp.house.config.BusinessYearHolder;
import com.hp.house.entity.Household;
import com.hp.house.entity.MedicalInsurance;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.MedicalInsuranceMapper;
import com.hp.house.util.AreaLevelUtil;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 医保征缴工作台：居民主档（正常在册）× 医保逐年台账 → 每人一行征缴视图。
 * 判定全部在内存聚合（与就业分析同款决策：参保地是中文自由文本，SQL CASE 写不动也没法复用分级器）。
 * 已缴 = 当年存在「正常参保」记录；未缴费优先展示去年信息，今年有异常记录则展示今年的（原始状态同列供核对）。
 */
@Service
public class MedicalCollectionService {

    public static final String PAID_R = "PAID_R", PAID_W = "PAID_W",
                               UNPAID = "UNPAID", LAPSED = "LAPSED", NEVER = "NEVER";

    private static final Pattern YEAR_P = Pattern.compile("(\\d{4})");

    /** 「在村参保」识别词：参保单位或参保地含该词即归入独立的“在村”档。
     *  中文不能放 application.properties（按 ISO-8859-1 解码会乱码致全盘失配，
     *  与 EmploymentAnalysisService.BUILTIN_BASELINE 同理）；村名调整改这里重新打包。 */
    private static final String VILLAGE_KEYWORD = "溪尾村";

    /** 户主关系关键词，与医保台账 SQL 的户主子查询、居民页 HEAD_RELS 同套字面量（改一处需同步核对） */
    private static final Set<String> HEAD_RELS =
            new HashSet<>(Arrays.asList("户主", "本人", "家长", "主人"));

    private final HouseholdMapper householdMapper;
    private final MedicalInsuranceMapper medicalInsuranceMapper;
    private final BusinessYearHolder businessYear;
    private final EmploymentAnalysisService employmentAnalysis;

    public MedicalCollectionService(HouseholdMapper householdMapper,
                                    MedicalInsuranceMapper medicalInsuranceMapper,
                                    BusinessYearHolder businessYear,
                                    EmploymentAnalysisService employmentAnalysis) {
        this.householdMapper = householdMapper;
        this.medicalInsuranceMapper = medicalInsuranceMapper;
        this.businessYear = businessYear;
        this.employmentAnalysis = employmentAnalysis;
    }

    /** 年度归一：抽 4 位数字，解析不出记 0（与医保页 Year_Num_Of 口径一致） */
    private static int yearNum(String y) {
        if (y == null) return 0;
        Matcher m = YEAR_P.matcher(y);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static boolean isNormal(MedicalInsurance m) {
        return m.getInsuranceStatus() != null && "正常参保".equals(m.getInsuranceStatus().trim());
    }

    private Map<String, List<MedicalInsurance>> recordsByCard() {
        Map<String, List<MedicalInsurance>> map = new HashMap<>();
        for (MedicalInsurance m : medicalInsuranceMapper.findAll()) {
            if (m.getIdCard() == null) continue;
            map.computeIfAbsent(m.getIdCard().trim(), k -> new ArrayList<>()).add(m);
        }
        return map;
    }

    /** 按关键词/组别圈定基础人群（统计卡与表格共用这份底数），每行含全部征缴视图字段 */
    public List<Map<String, Object>> baseRows(String keyword, String group) {
        int curYear = businessYear.getYear();
        String[] b = employmentAnalysis.baselineNames();   // {省, 市, 县, 来源}
        Map<String, List<MedicalInsurance>> byCard = recordsByCard();
        String kw = keyword == null ? "" : keyword.trim();
        String grp = group == null || group.isEmpty() ? null : group;

        // 户主索引先扫全量建立：户主本人可能已死亡/迁出而不在应缴池，但每行仍要显示他
        Map<String, String> headByNo = new HashMap<>();
        for (Household h : householdMapper.findAll()) {
            String no = h.getHouseholdNo() == null ? "" : h.getHouseholdNo().trim();
            String rel = h.getRelation() == null ? "" : h.getRelation().trim();
            if (!no.isEmpty() && HEAD_RELS.contains(rel) && h.getName() != null) {
                headByNo.putIfAbsent(no, h.getName());
            }
        }

        LinkedHashMap<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Household h : householdMapper.findAll()) {
            // 应缴池 = 除死亡外的全部在册居民（11 个标准枚举值，只排除「死亡」）。
            // 外嫁、迁出、空挂户、注销、户口异常等状态的人也可能实际在我村缴费，
            // 必须出现在名单里（户籍状态单列供人工识别），真实缴没缴由医保台账判定。
            String st = h.getStatus() == null ? "正常" : h.getStatus().trim();
            if ("死亡".equals(st)) continue;
            String card = h.getIdCard() == null ? "" : h.getIdCard().trim();
            if (card.isEmpty() || rows.containsKey(card)) continue;      // 重号只留一行
            if (grp != null && !grp.equals(h.getGroup())) continue;
            if (!kw.isEmpty() && !contains(h.getName(), kw) && !contains(card, kw) && !contains(h.getPhone(), kw)) continue;

            List<MedicalInsurance> recs = byCard.get(card);
            MedicalInsurance rep = null;
            String payCode, payLabel;
            int lapse = 0;
            String curAbnormal = "";

            if (recs == null || recs.isEmpty()) {
                payCode = NEVER; payLabel = "从未参保";
            } else {
                MedicalInsurance curOk = null, latestOk = null, latestAny = null;
                int yearOk = 0, yearAny = 0;
                for (MedicalInsurance m : recs) {
                    int yn = yearNum(m.getInsuranceYear());
                    boolean normal = isNormal(m);
                    if (yn == curYear) {
                        if (normal) { if (curOk == null) curOk = m; }
                        else if (curAbnormal.isEmpty() && m.getInsuranceStatus() != null) {
                            curAbnormal = m.getInsuranceStatus().trim();
                        }
                    }
                    // 并列年度取 id 更大者，与医保列表折叠口径一致
                    if (normal && (latestOk == null || yn > yearOk || (yn == yearOk && biggerId(m, latestOk)))) {
                        latestOk = m; yearOk = yn;
                    }
                    if (latestAny == null || yn > yearAny || (yn == yearAny && biggerId(m, latestAny))) {
                        latestAny = m; yearAny = yn;
                    }
                }
                if (curOk != null) {
                    rep = curOk;
                    boolean worker = curOk.getInsuranceType() != null && curOk.getInsuranceType().contains("职工");
                    payCode = worker ? PAID_W : PAID_R;
                    payLabel = worker ? "职工医保" : "居民医保";
                } else {
                    // 展示跟随「最近一次正常参保」；今年那条暂停/注销记录不许把它顶掉
                    rep = latestOk != null ? latestOk : latestAny;
                    int repYear = latestOk != null ? yearOk : yearAny;
                    lapse = Math.max(0, curYear - repYear);
                    payCode = lapse <= 1 ? UNPAID : LAPSED;
                    // 显示层统一「未参保」，断缴年限由前端小字提示；payCode 仍分 UNPAID/LAPSED 供统计细分
                    payLabel = "未参保";
                }
            }

            String addr = rep == null ? null : rep.getInsuranceAddress();
            String areaCode = addr == null ? AreaLevelUtil.EMPTY
                    : AreaLevelUtil.classify(addr, b[0], b[1], b[2]);
            // 在村参保优先于地域分档：命中即占「village」桶，县内人数不再包含这批人（避免双计）
            // addr 可能为 null（从未参保），判 contains 前必须短路，否则 NPE
            boolean inVillage = (addr != null && addr.contains(VILLAGE_KEYWORD))
                    || (rep != null && rep.getInsuranceCompany() != null
                        && rep.getInsuranceCompany().contains(VILLAGE_KEYWORD));

            String hno = h.getHouseholdNo() == null ? "" : h.getHouseholdNo().trim();
            String rel = h.getRelation() == null ? "" : h.getRelation().trim();
            String headName = (HEAD_RELS.contains(rel) && h.getName() != null)
                    ? h.getName() : headByNo.getOrDefault(hno, "");

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", h.getName());
            row.put("headName", headName);
            row.put("relation", rel);
            row.put("idCard", card);
            row.put("groupName", h.getGroup());
            row.put("status", st);
            row.put("phone", h.getPhone());
            row.put("householdNo", h.getHouseholdNo());
            row.put("payCode", payCode);
            row.put("payLabel", payLabel);
            row.put("insuranceType", rep == null ? "" : rep.getInsuranceType());
            row.put("insuranceYear", rep == null ? "" : rep.getInsuranceYear());
            row.put("insuranceDate", rep == null ? null : rep.getInsuranceDate());
            row.put("insuranceAddress", rep == null ? "" : rep.getInsuranceAddress());
            row.put("insuranceCompany", rep == null ? "" : rep.getInsuranceCompany());
            row.put("rawStatus", rep == null ? "" : rep.getInsuranceStatus());
            row.put("lapseYears", lapse);
            row.put("areaCode", areaCode);
            row.put("areaLabel", areaLabel(areaCode));
            row.put("curAbnormal", curAbnormal);
            row.put("inVillage", inVillage);
            row.put("areaBucket", inVillage ? "village" : bucket(areaCode));
            rows.put(card, row);
        }
        // 默认按组别聚集，组内同户相邻、户主置顶，方便按组打印名单入户走访
        List<Map<String, Object>> out = new ArrayList<>(rows.values());
        out.sort(Comparator.comparing((Map<String, Object> r) -> sv(r.get("groupName")))
                .thenComparing(r -> sv(r.get("householdNo")))
                .thenComparing(r -> sv(r.get("headName")).equals(sv(r.get("name"))) ? 0 : 1)
                .thenComparing(r -> sv(r.get("name"))));
        return out;
    }

    private static String sv(Object v) { return v == null ? "" : String.valueOf(v); }

    /** 年度并列时的次级比较：id 大者为新 */
    private static boolean biggerId(MedicalInsurance a, MedicalInsurance b) {
        return a.getId() != null && b.getId() != null && a.getId() > b.getId();
    }

    /** 分类落地标签：医保场景措辞（就业的 label() 是「XX就业」，这里不混用） */
    private static String areaLabel(String code) {
        switch (code) {
            case AreaLevelUtil.IN_COUNTY:    return "县内参保";
            case AreaLevelUtil.OUT_COUNTY:   return "县外市内";
            case AreaLevelUtil.IN_CITY:      return "市内·县待补";
            case AreaLevelUtil.OUT_CITY:     return "市外省内";
            case AreaLevelUtil.IN_PROVINCE:  return "省内·市待补";
            case AreaLevelUtil.OUT_PROVINCE: return "省外参保";
            case AreaLevelUtil.UNKNOWN:      return "地点待规范";
            default:                         return "未填参保地";
        }
    }

    /** 筛选归桶：市/县待补含义是「可能在县内却没填全」，与 UNKNOWN/EMPTY 一起归待补录，不错判远近 */
    private static String bucket(String areaCode) {
        switch (areaCode) {
            case AreaLevelUtil.IN_COUNTY:    return "county";
            case AreaLevelUtil.OUT_COUNTY:   return "outCounty";
            case AreaLevelUtil.OUT_CITY:     return "outCity";
            case AreaLevelUtil.OUT_PROVINCE: return "outProvince";
            default:                         return "fix";
        }
    }

    private static boolean contains(String src, String kw) {
        return src != null && src.contains(kw);
    }

    /** pay/area/status 在基础人群上二次过滤（空=不过滤；status 与户籍状态精确相等） */
    public List<Map<String, Object>> applyFilters(List<Map<String, Object>> base,
                                                  String pay, String area, String status) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : base) {
            if (pay != null && !pay.isEmpty()) {
                String code = String.valueOf(r.get("payCode"));
                // 筛选「未参保」涵盖断缴：展示口径里两者同类，断缴只是断得久一点
                boolean hit = UNPAID.equals(pay) ? (UNPAID.equals(code) || LAPSED.equals(code)) : pay.equals(code);
                if (!hit) continue;
            }
            if (area != null && !area.isEmpty() && !area.equals(r.get("areaBucket"))) continue;
            if (status != null && !status.isEmpty() && !status.equals(r.get("status"))) continue;
            out.add(r);
        }
        return out;
    }

    /** 地区页签分面计数：village 打头，其余六桶兜底（与前端 AREAS 键序一致） */
    private static Map<String, Long> areaDist(List<Map<String, Object>> rows) {
        Map<String, Long> area = new LinkedHashMap<>();
        for (String k : new String[]{ "village", "county", "outCounty", "outCity", "outProvince", "fix" }) {
            area.put(k, 0L);
        }
        for (Map<String, Object> r : rows) {
            area.merge(String.valueOf(r.get("areaBucket")), 1L, Long::sum);
        }
        return area;
    }

    /** 统计底数 = 关键词/组别过滤后、pay/area 过滤前（不然点哪个档其它数字全掉光，失去对照意义） */
    public Map<String, Object> summary(List<Map<String, Object>> base) {
        long paidR = 0, paidW = 0, unpaid = 0, lapsed = 0, never = 0;
        for (Map<String, Object> r : base) {
            switch ((String) r.get("payCode")) {
                case PAID_R: paidR++; break;
                case PAID_W: paidW++; break;
                case UNPAID: unpaid++; break;
                case LAPSED: lapsed++; break;
                default:     never++; break;
            }
        }
        long total = base.size(), paid = paidR + paidW;
        String[] b = employmentAnalysis.baselineNames();
        List<String> parts = new ArrayList<>();
        if (!b[0].isEmpty()) parts.add(b[0]);
        if (!b[1].isEmpty()) parts.add(b[1]);
        if (!b[2].isEmpty()) parts.add(b[2]);

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("curYear", businessYear.getYear());
        s.put("baseline", String.join(" / ", parts));
        s.put("baselineSource", b[3]);
        s.put("total", total);
        s.put("paidR", paidR); s.put("paidW", paidW);
        s.put("unpaid", unpaid); s.put("lapsed", lapsed); s.put("never", never);
        s.put("paidRate", total == 0 ? 0 : Math.round(paid * 1000.0 / total) / 10.0);
        s.put("area", areaDist(base));
        return s;
    }

    public Map<String, Object> paged(String keyword, String group, String pay, String area,
                                     String status, int page, int size) {
        List<Map<String, Object>> base = baseRows(keyword, group);
        Map<String, Object> summary = summary(base);
        // 页签人数实时联动：跟随 关键词/组别/缴费状态/户籍状态，唯独排除地区自身
        // （选了“未缴费”后各档显示未缴费人数；选“县内”也不会把其它页签打成 0）
        summary.put("area", areaDist(applyFilters(base, pay, "", status)));
        List<Map<String, Object>> view = applyFilters(base, pay, area, status);
        int total = view.size();
        int from = Math.max(0, (page - 1) * size);
        int to = Math.min(total, from + size);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("data", from >= total ? Collections.emptyList() : view.subList(from, to));
        r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil(total / (double) size));
        r.put("summary", summary);
        return r;
    }

    /** 导出用全量（不分页，同筛选条件） */
    public List<Map<String, Object>> filtered(String keyword, String group, String pay, String area, String status) {
        return applyFilters(baseRows(keyword, group), pay, area, status);
    }
}