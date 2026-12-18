package com.hp.house.service;

import com.hp.house.config.BusinessYearHolder;
import com.hp.house.entity.MedicalInsurance;
import com.hp.house.entity.Household;
import com.hp.house.mapper.MedicalInsuranceMapper;
import com.hp.house.mapper.HouseholdMapper;

import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 医保信息服务类
 *
 * @author house
 * @since 1.0.0
 */
@Service
public class MedicalInsuranceService {

    @Autowired
    private MedicalInsuranceMapper medicalInsuranceMapper;

    @Autowired
    private HouseholdMapper householdMapper;

    @Autowired
    private BusinessYearHolder businessYear;

    /** 按身份证取一条（兼容旧接口，前端已改用 listRecordsByIdCard 展开历年记录） */
    public MedicalInsurance findByIdCard(String idCard) {
        if (idCard == null || idCard.trim().isEmpty()) return null;
        return medicalInsuranceMapper.findByIdCard(idCard);
    }

    public List<MedicalInsurance> findAll() {
        List<MedicalInsurance> list = medicalInsuranceMapper.findAll();
        return list == null ? new ArrayList<>() : list;
    }

    /** 条件查询（支持关键词 + 年度 + 险种 + 参保状态 + 人群筛选） */
    public List<MedicalInsurance> search(String keyword, String year, String type, String status, String group) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasYear = year != null && !year.isEmpty();
        boolean hasType = type != null && !type.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        if (!hasKeyword && !hasYear && !hasType && !hasStatus && !hasGroup) {
            return findAll();
        }
        // Find_Where 现在被 findByConditions 共用,片段里有 <if test="latestOnly...">,必须显式传值,
        // 否则 ParamMap 缺 key 会抛 BindingException。导出保持"全量逐年台账"故传 false。
        return medicalInsuranceMapper.findByConditions(keyword, year, type, status, group, false);
    }

    /** DB 真分页 + SQL 聚合统计；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String year, String type, String status, String group,
                                     boolean latestOnly, String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        // sortColumn 为 null = 前端没点表头，由 XML 的 <otherwise> 给出「年度倒序 + 日期倒序」默认序
        String sortDir = sortColumn == null ? "DESC"
                : (com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC");
        List<MedicalInsurance> data = medicalInsuranceMapper.findPage(
                keyword, year, type, status, group, latestOnly, sortColumn, sortDir, offset, size);
        long total = medicalInsuranceMapper.countByConditions(keyword, year, type, status, group, latestOnly);
        Map<String, Object> summary = medicalInsuranceMapper.summaryByConditions(keyword, year, type, status, group, latestOnly);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            // 哨兵值：文本列不能直排，XML 里换成归一化数字年表达式
            case "insuranceYear": return "statYear";
            case "paymentAmount": return "m.payment_amount";
            case "insuranceDate": return "m.insurance_date";
            case "groupName":     return "h.group_name";
            case "createTime":    return "m.create_time";
            default:              return null;
        }
    }

    /** 某年度参保概览：统计 + 参保率（year 为空则用当前业务年度） */
    public Map<String, Object> annualSummary(String year) {
        String y = (year == null || year.trim().isEmpty()) ? businessYear.get() : year.trim();
        Map<String, Object> row = medicalInsuranceMapper.summaryByYear(y);
        if (row == null) row = new HashMap<>();
        long population = toLong(row, "population");
        long active = toLong(row, "activeCount");
        double rate = population > 0 ? (active * 100.0 / population) : 0;

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("year", y);
        r.put("recordCount", toLong(row, "recordCount"));
        r.put("personCount", toLong(row, "personCount"));
        r.put("activeCount", active);
        r.put("pausedCount", toLong(row, "pausedCount"));
        r.put("cancelledCount", toLong(row, "cancelledCount"));
        r.put("workerCount", toLong(row, "workerCount"));
        r.put("residentCount", toLong(row, "residentCount"));
        r.put("paymentTotal", row.getOrDefault("paymentTotal", 0));
        r.put("subsidyTotal", row.getOrDefault("subsidyTotal", 0));
        r.put("population", population);
        r.put("coverageRate", Math.round(rate * 10) / 10.0);
        return r;
    }

    private static long toLong(Map<String, Object> m, String k) {
        Object v = m == null ? null : m.get(k);
        return v == null ? 0 : ((Number) v).longValue();
    }

    /**
     * 参保趋势曲线：按年聚合后补全空档年份（稀疏存储下缺行 ≠ 0 人，必须显式补 0）。
     *
     * @param dim   year=按参保年度（默认）；payDate=按参保/缴费日期所在年份
     * @param span  统计多少个年度（含当前年），2~20，缺省 6
     */
    public Map<String, Object> trend(String dim, String type, String status, String group, Integer span) {
        int end = businessYear.getYear();
        int n = (span == null || span < 2) ? 6 : Math.min(span, 20);
        int start = end - n + 1;
        String d = "payDate".equals(dim) ? "payDate" : "year";

        List<Map<String, Object>> raw =
                medicalInsuranceMapper.trendByYear(d, start, end, type, status, group);
        Map<Integer, Map<String, Object>> idx = new HashMap<>();
        if (raw != null) {
            for (Map<String, Object> r : raw) {
                Object y = r.get("statYear");
                if (y instanceof Number) idx.put(((Number) y).intValue(), r);
            }
        }

        List<Map<String, Object>> points = new ArrayList<>();
        long maxActive = 0, lastYearWithData = 0;
        for (int y = start; y <= end; y++) {
            Map<String, Object> src = idx.get(y);
            long act = toLong(src, "activeCount");

            Map<String, Object> p = new LinkedHashMap<>();
            p.put("year", String.valueOf(y));
            p.put("recordCount", toLong(src, "recordCount"));
            p.put("personCount", toLong(src, "personCount"));
            p.put("activeCount", act);
            p.put("residentCount", toLong(src, "residentCount"));
            p.put("workerCount", toLong(src, "workerCount"));
            p.put("paymentTotal", src == null ? 0 : src.getOrDefault("paymentTotal", 0));
            p.put("subsidyTotal", src == null ? 0 : src.getOrDefault("subsidyTotal", 0));
            p.put("noRecord", src == null);   // 该年台账无记录：前端画空心点，与真实的 0 区分
            points.add(p);

            if (act > maxActive) maxActive = act;
            if (src != null) lastYearWithData = y;
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("dim", d);
        r.put("startYear", String.valueOf(start));
        r.put("endYear", String.valueOf(end));
        r.put("points", points);
        r.put("filledYears", n - idx.size());
        r.put("maxActive", maxActive);
        r.put("lastYearWithData", lastYearWithData == 0 ? null : String.valueOf(lastYearWithData));
        return r;
    }

    /**
     * 参保分析综合接口：一次性返回多块统计数据，前端一个请求即可渲染完整分析页。
     * 避免页面打开时串行打 3-4 个独立接口。
     */
    public Map<String, Object> analysis(String year) {
        String y = (year == null || year.trim().isEmpty()) ? businessYear.get() : year.trim();
        int end = businessYear.getYear();
        int start = end - 5;  // 默认近 6 年

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("overview", annualSummary(y));

        // 组别排行：加参保率、人均缴费、补贴占比衍生字段
        List<Map<String, Object>> groups = medicalInsuranceMapper.summaryByGroup(y);
        if (groups != null) {
            for (Map<String, Object> g : groups) {
                long pop = toLong(g, "population");
                long ins = toLong(g, "insuredCount");
                double rate = pop > 0 ? Math.round(ins * 1000.0 / pop) / 10.0 : 0;
                g.put("coverageRate", rate);

                long pay = ((Number) g.getOrDefault("paymentTotal", 0)).longValue();
                g.put("avgPayment", ins > 0 ? Math.round(pay * 100.0 / ins) / 100.0 : 0);

                long sub = ((Number) g.getOrDefault("subsidyTotal", 0)).longValue();
                g.put("subsidyRatio", pay > 0 ? Math.round(sub * 1000.0 / pay) / 10.0 : 0);
            }
        }
        r.put("groups", groups == null ? new ArrayList<>() : groups);

        // 参保单位（insurance_company）维度统计
        List<Map<String, Object>> companies = medicalInsuranceMapper.summaryByCompany(y);
        long totalPopulation = 0;
        Object ov = r.get("overview");
        if (ov instanceof Map) {
            Object pop = ((Map<?, ?>) ov).get("population");
            if (pop instanceof Number) totalPopulation = ((Number) pop).longValue();
        }
        long totalInsured = 0;
        if (companies != null) {
            for (Map<String, Object> c : companies) {
                long ins = toLong(c, "insuredCount");
                totalInsured += ins;
                c.put("coverageRate", ins > 0 && totalPopulation > 0
                        ? Math.round(ins * 1000.0 / totalPopulation) / 10.0 : 0);
                long pay = ((Number) c.getOrDefault("paymentTotal", 0)).longValue();
                c.put("avgPayment", ins > 0 ? Math.round(pay * 100.0 / ins) / 100.0 : 0);
                long sub = ((Number) c.getOrDefault("subsidyTotal", 0)).longValue();
                c.put("subsidyRatio", pay > 0 ? Math.round(sub * 1000.0 / pay) / 10.0 : 0);
            }
        }
        r.put("companies", companies == null ? new ArrayList<>() : companies);

        // 年度×险种交叉：补全空档年份
        List<Map<String, Object>> raw = medicalInsuranceMapper.yearTypeCross(start, end);
        Map<Integer, Map<String, Object>> idx = new HashMap<>();
        if (raw != null) {
            for (Map<String, Object> row : raw) {
                Object sy = row.get("statYear");
                if (sy instanceof Number) idx.put(((Number) sy).intValue(), row);
            }
        }
        List<Map<String, Object>> cross = new ArrayList<>();
        for (int y2 = start; y2 <= end; y2++) {
            Map<String, Object> src = idx.get(y2);
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("year", String.valueOf(y2));
            p.put("workerActive", toLong(src, "workerActive"));
            p.put("residentActive", toLong(src, "residentActive"));
            p.put("paymentTotal", src == null ? 0 : src.getOrDefault("paymentTotal", 0));
            cross.add(p);
        }
        r.put("yearTypeCross", cross);

        // ===== 居民参保 YoY 对比（今年 vs 去年） =====
        int curYearNum = yearDigits(y);
        if (curYearNum <= 0) curYearNum = businessYear.getYear();
        int lastYearNum = curYearNum - 1;
        String curY = String.valueOf(curYearNum);
        String lastY = String.valueOf(lastYearNum);

        List<Map<String, Object>> curList = medicalInsuranceMapper.findResidentParticipants(curY);
        List<Map<String, Object>> lastList = medicalInsuranceMapper.findResidentParticipants(lastY);
        curList = curList == null ? new ArrayList<>() : curList;
        lastList = lastList == null ? new ArrayList<>() : lastList;

        // 建索引：idCard → 记录
        Map<String, Map<String, Object>> curIdx = new HashMap<>();
        Map<String, Map<String, Object>> lastIdx = new HashMap<>();
        for (Map<String, Object> row : curList) {
            String c = String.valueOf(row.getOrDefault("idCard", "")).trim();
            if (!c.isEmpty()) curIdx.put(c, row);
        }
        for (Map<String, Object> row : lastList) {
            String c = String.valueOf(row.getOrDefault("idCard", "")).trim();
            if (!c.isEmpty()) lastIdx.put(c, row);
        }

        // 集合运算
        Set<String> curSet = new HashSet<>(curIdx.keySet());
        Set<String> lastSet = new HashSet<>(lastIdx.keySet());

        List<Map<String, Object>> added = new ArrayList<>();   // 新增：今年有 去年没有
        List<Map<String, Object>> lapsed = new ArrayList<>();  // 断保：去年有 今年没有
        for (String card : curSet) {
            if (!lastSet.contains(card)) added.add(curIdx.get(card));
        }
        for (String card : lastSet) {
            if (!curSet.contains(card)) lapsed.add(lastIdx.get(card));
        }

        // 今年 vs 去年 汇总指标
        long curCount = curIdx.size();
        long lastCount = lastIdx.size();
        long curPay = 0, lastPay = 0;
        for (Map<String, Object> row : curIdx.values()) {
            Object pa = row.get("paymentAmount");
            if (pa instanceof Number) curPay += ((Number) pa).longValue();
        }
        for (Map<String, Object> row : lastIdx.values()) {
            Object pa = row.get("paymentAmount");
            if (pa instanceof Number) lastPay += ((Number) pa).longValue();
        }
        double curAvg = curCount > 0 ? Math.round(curPay * 100.0 / curCount) / 100.0 : 0;
        double lastAvg = lastCount > 0 ? Math.round(lastPay * 100.0 / lastCount) / 100.0 : 0;

        Map<String, Object> yoy = new LinkedHashMap<>();
        yoy.put("curYear", curY);
        yoy.put("lastYear", lastY);
        yoy.put("curCount", curCount);
        yoy.put("lastCount", lastCount);
        yoy.put("deltaCount", curCount - lastCount);
        yoy.put("curPayment", curPay);
        yoy.put("lastPayment", lastPay);
        yoy.put("deltaPayment", curPay - lastPay);
        yoy.put("curAvg", curAvg);
        yoy.put("lastAvg", lastAvg);
        yoy.put("deltaAvg", Math.round((curAvg - lastAvg) * 100.0) / 100.0);

        // 截断名单（前端只展示前 50 条 + 总数）
        yoy.put("addedTotal", added.size());
        yoy.put("addedList", added.size() > 50 ? added.subList(0, 50) : added);
        yoy.put("lapsedTotal", lapsed.size());
        yoy.put("lapsedList", lapsed.size() > 50 ? lapsed.subList(0, 50) : lapsed);

        // ===== 按组别拆分 YoY =====
        // 每个组: lastCount(去年本组参保) / curCount(今年本组参保) / entered(新增入组) / left(离组去别处) / movedIn(从别组迁入) / movedOut(迁去别组)
        Map<String, Map<String, Object>> byGroupIdx = new LinkedHashMap<>();
        // 去年各组人数
        for (Map<String, Object> row : lastIdx.values()) {
            String g = String.valueOf(row.getOrDefault("groupName", "未分组"));
            byGroupIdx.computeIfAbsent(g, k -> new LinkedHashMap<>())
                       .merge("lastCount", 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        }
        // 今年各组人数
        for (Map<String, Object> row : curIdx.values()) {
            String g = String.valueOf(row.getOrDefault("groupName", "未分组"));
            byGroupIdx.computeIfAbsent(g, k -> new LinkedHashMap<>())
                       .merge("curCount", 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        }
        // 新增 & 断保 按组分
        for (Map<String, Object> row : added) {
            String g = String.valueOf(row.getOrDefault("groupName", "未分组"));
            byGroupIdx.computeIfAbsent(g, k -> new LinkedHashMap<>())
                       .merge("entered", 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        }
        for (Map<String, Object> row : lapsed) {
            String g = String.valueOf(row.getOrDefault("groupName", "未分组"));
            byGroupIdx.computeIfAbsent(g, k -> new LinkedHashMap<>())
                       .merge("left", 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
        }
        // 跨组转移：card 同时在 cur 和 last 中，但 group 变了
        Map<String, Map<String, Long>> migrateOut = new HashMap<>(); // 出发组 → {到达组 → 人数}
        Map<String, Map<String, Long>> migrateIn  = new HashMap<>(); // 到达组 → {出发组 → 人数}
        List<Map<String, Object>> migrateList = new ArrayList<>();   // 明细
        for (String card : curSet) {
            if (lastSet.contains(card)) {
                Map<String, Object> cRow = curIdx.get(card);
                Map<String, Object> lRow = lastIdx.get(card);
                String cg = String.valueOf(cRow.getOrDefault("groupName", "未分组"));
                String lg = String.valueOf(lRow.getOrDefault("groupName", "未分组"));
                if (!cg.equals(lg)) {
                    migrateOut.computeIfAbsent(lg, k -> new HashMap<>())
                              .merge(cg, 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
                    migrateIn.computeIfAbsent(cg, k -> new HashMap<>())
                             .merge(lg, 1L, (a, b) -> ((Number) a).longValue() + ((Number) b).longValue());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("idCard", card);
                    m.put("name", cRow.getOrDefault("name", lRow.get("name")));
                    m.put("fromGroup", lg);
                    m.put("toGroup", cg);
                    migrateList.add(m);
                }
            }
        }
        // 给 byGroup 填 movedIn / movedOut
        for (Map.Entry<String, Map<String, Long>> e : migrateOut.entrySet()) {
            long total = e.getValue().values().stream().mapToLong(Long::longValue).sum();
            byGroupIdx.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>())
                       .put("movedOut", total);
        }
        for (Map.Entry<String, Map<String, Long>> e : migrateIn.entrySet()) {
            long total = e.getValue().values().stream().mapToLong(Long::longValue).sum();
            byGroupIdx.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>())
                       .put("movedIn", total);
        }
        // 补默认值 0，算净增减
        List<Map<String, Object>> byGroupList = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> e : byGroupIdx.entrySet()) {
            Map<String, Object> v = e.getValue();
            long lc = ((Number) v.getOrDefault("lastCount", 0)).longValue();
            long cc = ((Number) v.getOrDefault("curCount", 0)).longValue();
            long entered = ((Number) v.getOrDefault("entered", 0)).longValue();
            long left    = ((Number) v.getOrDefault("left", 0)).longValue();
            long min     = ((Number) v.getOrDefault("movedIn", 0)).longValue();
            long mout    = ((Number) v.getOrDefault("movedOut", 0)).longValue();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("groupName", e.getKey());
            row.put("lastCount", lc);
            row.put("curCount", cc);
            row.put("delta", cc - lc);
            row.put("entered", entered);     // 纯新增（今年有去年没）
            row.put("left", left);           // 纯断保（去年有今年没）
            row.put("movedIn", min);         // 从别组迁入
            row.put("movedOut", mout);       // 迁去别组
            byGroupList.add(row);
        }
        // 按今年人数排序
        byGroupList.sort((a, b) -> Long.compare(((Number) b.get("curCount")).longValue(),
                                                 ((Number) a.get("curCount")).longValue()));
        yoy.put("byGroup", byGroupList);

        // 跨组转移明细（截断 50）
        yoy.put("migrateTotal", migrateList.size());
        yoy.put("migrateList", migrateList.size() > 50 ? migrateList.subList(0, 50) : migrateList);

        return r;
    }

    /** house.current-year 可能被写成 "2026年度" 或留空：抽 4 位数字，取不到就退回系统当前年 */
    private static int resolveYear(String s) {
        if (s != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{4})").matcher(s);
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return LocalDate.now().getYear();
    }

    /**
     * 新增医保信息（一人可有多条年度记录）。
     * 险种互斥口径（居民优先）：同一个人同一年度，
     *   - 新增「居民」而当年已有「职工·正常参保」 → 原地改写那条为居民（保 id、保金额/补贴/年限，仅换险种并补空字段），不新增、不撞 uk_card_year；
     *   - 新增「职工」而当年已有「居民·正常参保」 → 拒绝，职工不得覆盖居民（涉及已缴费/退费，交人工）。
     * 当年该年度无在保记录、或同险种重复，均走原有 insert 逻辑（撞唯一键由 DB 兜底）。
     */
    @Transactional
    public int insert(MedicalInsurance medicalInsurance) {
        WriteResult wr = writeWithPriority(medicalInsurance);
        if (wr == WriteResult.INSERTED || wr == WriteResult.OVERWRITTEN) {
            recomputeHouseholdInsuranceType(medicalInsurance.getIdCard());
            return 1;
        }
        return 0;   // REJECTED（职工不得盖居民）或未写，controller 按 0 给失败提示
    }

    /** 写库结果：INSERTED 新增 / OVERWRITTEN 原地覆盖 / REJECTED 职工盖居民被拒 / NOTHING 未产生写入 */
    private enum WriteResult { INSERTED, OVERWRITTEN, REJECTED, NOTHING }

    /**
     * 统一的单条写入（含居民优先覆盖判定），不做联动重算 —— 供 insert 与批量导入共用。
     * 重算交给调用方按节奏处理：单人即时重算、批量攒 touched 后统一对账。
     */
    private WriteResult writeWithPriority(MedicalInsurance m) {
        MedicalInsurance dup = resolveOverwriteTarget(m);
        if (dup == OVERWRITE_REJECT) return WriteResult.REJECTED;
        if (dup != null) {
            MedicalInsurance patch = new MedicalInsurance();
            patch.setId(dup.getId());
            patch.setInsuranceType(m.getInsuranceType());
            if (!isBlank(m.getInsuranceStatus())) patch.setInsuranceStatus(m.getInsuranceStatus());
            // 居民覆盖职工时，参保地/参保单位/缴费金额/补贴/年限 全部以 Excel 新值为准（新值为空则保留旧值）
            if (!isBlank(m.getInsuranceCompany())) patch.setInsuranceCompany(m.getInsuranceCompany());
            if (!isBlank(m.getInsuranceAddress())) patch.setInsuranceAddress(m.getInsuranceAddress());
            if (m.getInsuranceDate() != null) patch.setInsuranceDate(m.getInsuranceDate());
            if (m.getPaymentAmount() != null) patch.setPaymentAmount(m.getPaymentAmount());
            if (m.getSubsidyAmount() != null) patch.setSubsidyAmount(m.getSubsidyAmount());
            if (m.getPaymentYears() != null) patch.setPaymentYears(m.getPaymentYears());
            return medicalInsuranceMapper.updateById(patch) > 0 ? WriteResult.OVERWRITTEN : WriteResult.NOTHING;
        }
        return medicalInsuranceMapper.insert(m) > 0 ? WriteResult.INSERTED : WriteResult.NOTHING;
    }

    /** 哨兵：当年已存在居民在保、本次却想新增职工 → 拒绝覆盖 */
    private static final MedicalInsurance OVERWRITE_REJECT = new MedicalInsurance();

    /**
     * 判定本次新增是否要「原地覆盖」当年同人的另一险种记录。
     * 返回：命中需被改写的旧记录；OVERWRITE_REJECT=职工盖居民应拒绝；null=按普通新增处理。
     */
    private MedicalInsurance resolveOverwriteTarget(MedicalInsurance m) {
        if (m == null) return null;
        String card = m.getIdCard();
        String year = m.getInsuranceYear();
        if (isBlank(card) || isBlank(year)) return null;
        int y = yearDigits(year);
        if (y <= 0) return null;   // 年度解析不出数字，不做覆盖判定，交唯一键兜底
        boolean incomingResident = isResidentType(m.getInsuranceType());
        boolean incomingWorker = isWorkerType(m.getInsuranceType());
        if (!incomingResident && !incomingWorker) return null;   // 其它险种不触发覆盖

        List<MedicalInsurance> list = medicalInsuranceMapper.listByIdCard(card.trim());
        if (list == null) return null;
        for (MedicalInsurance ex : list) {
            String ey = ex.getInsuranceYear();
            if (ey == null || yearDigits(ey) != y) continue;
            boolean exResident = isResidentType(ex.getInsuranceType());
            boolean exWorker = isWorkerType(ex.getInsuranceType());
            if (incomingResident && exWorker) return ex;                 // 居民覆盖职工（含暂停/注销的旧记录）
            if (incomingWorker && exResident) return OVERWRITE_REJECT;   // 职工不得盖居民
            if (incomingResident && exResident) return ex;               // 同险种重复 → 覆盖更新（避免撞唯一键）
            if (incomingWorker && exWorker) return ex;                   // 同险种重复 → 覆盖更新（避免撞唯一键）
        }
        return null;
    }

    private static boolean isResidentType(String t) {
        return t != null && (t.contains("居民") || t.contains("城乡") || t.contains("新农合") || t.contains("学生"));
    }
    private static boolean isWorkerType(String t) {
        return t != null && t.contains("职工");
    }
    private static boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }

    /**
     * 按主键ID更新单条医保记录
     */
    @Transactional
    public int updateById(MedicalInsurance medicalInsurance) {
        int result = medicalInsuranceMapper.updateById(medicalInsurance);
        if (result > 0) {
            String idCard = medicalInsurance.getIdCard();
            if (idCard == null || idCard.isEmpty()) {
                MedicalInsurance db = medicalInsuranceMapper.findById(medicalInsurance.getId());
                if (db != null) idCard = db.getIdCard();
            }
            recomputeHouseholdInsuranceType(idCard);
        }
        return result;
    }

    /**
     * 按主键ID删除单条医保记录
     */
    @Transactional
    public int deleteById(Long id) {
        MedicalInsurance rec = medicalInsuranceMapper.findById(id);
        int result = medicalInsuranceMapper.deleteById(id);
        if (result > 0 && rec != null) {
            recomputeHouseholdInsuranceType(rec.getIdCard());
        }
        return result;
    }

    /**
     * 重算单人参保类型（每次医保记录增删改后调用，只查这一个人，绝不扫全表）。
     * 口径（与 HouseholdMapper.xml 的 Ins_Kw_* / Ins_Is_Lapsed、前端 HouseholdView.insState() 三方同源）：
     *   当年有正常参保且险种已填   → 该险种（多条时按 居民 > 职工 > 其它 归并，见 pickCurrentType）
     *   当年有正常参保但险种全空   → "险种待补"   已在保，属数据缺口，绝不能混进催缴名单
     *   当年无、去年有正常参保     → "断保-" + 去年险种   前端显示「××医保未交」
     *   当年与去年都无、更早参过保 → "断保-" + 断缴年数   前端显示「⚠ 断保 N 年」
     *   从未有正常参保记录         → "未参保"
     * 一律写非 null 字符串，避开 mapper <if test="insuranceType != null"> 跳过清不掉旧值的 Bug。
     */
    @Transactional
    public String recomputeHouseholdInsuranceType(String idCard) {
        if (idCard == null || idCard.isEmpty()) return null;
        try {
            Household household = householdMapper.findByIdCard(idCard);
            if (household == null) return null;

            // 居民状态为死亡 → 不写入参保状态：不查医保记录、不改缓存列，原样返回当前值。
            // 这样死人既不会被标成「断保」（不该进催缴名单），也不会被刷成「未参保」。
            if (isDeadStatus(household.getStatus())) return household.getInsuranceType();

            final int curYear = businessYear.getYear();
            final String curYearStr = String.valueOf(curYear);
            final String lastYearStr = String.valueOf(curYear - 1);

            List<String> currentTypes = new ArrayList<>();   // 当年所有正常参保记录的险种
            int currentCount = 0;                             // 当年正常参保的记录条数（险种为空也算）
            String lastYearType = null;                       // 去年险种：断满 1 年时带上它才能提示「哪个险种没缴」
            int maxInsuredYear = 0;                           // 有「正常参保」记录的最大数字年，用于算断了几年

            List<MedicalInsurance> list = medicalInsuranceMapper.listByIdCard(idCard);
            if (list != null) {
                for (MedicalInsurance m : list) {
                    // 只看「正常参保」：去年那条若是暂停/已注销，早就断了，不该按「刚没续」催
                    if (!"正常参保".equals(m.getInsuranceStatus())) continue;
                    String yearStr = m.getInsuranceYear();
                    if (yearStr == null) continue;
                    int d = yearDigits(yearStr);
                    if (d > maxInsuredYear) maxInsuredYear = d;
                    // ★ 这里不能 break：当年存在多条记录是实测存在的事实
                    //   （insurance_year 是自由文本且参与唯一键，"2027" 与 "2027年度" 不撞键却同属当年），
                    //   命中就退出会让「显示哪个险种」取决于数据库返回顺序，标签会自己变脸。
                    if (yearStr.contains(curYearStr)) {
                        currentCount++;
                        currentTypes.add(m.getInsuranceType());
                    } else if (yearStr.contains(lastYearStr)) {
                        lastYearType = m.getInsuranceType();
                    }
                }
            }

            String matchedType = pickCurrentType(currentTypes);
            String target;
            if (matchedType != null) {
                target = matchedType;
            } else if (currentCount > 0) {
                // 当年确实在保，只是台账里险种没填：这是要补录，不是要催缴
                target = INS_PENDING_TYPE;
            } else {
                target = lapseSentinel(lastYearType, maxInsuredYear, curYear);
            }

            if (Objects.equals(household.getInsuranceType(), target)) return target;
            Household patch = new Household();
            patch.setId(household.getId());
            patch.setInsuranceType(target);
            householdMapper.update(patch);
            return target;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * 全量对账：扫所有 medical_insurance，按「当年正常参保 → 该险种；去年正常参保 → 断保-险种；
     * 更早参过保 → 断保-年数；其余 → 未参保」重写 household.insurance_type。
     * 返回变更明细，供手动同步按钮展示。
     * 切换业务年度、以及本次改口径上线后，都必须先跑一次这里（BusinessYearController 已自动调用），
     * 否则存量库仍是旧的 '断保'，新标签一个也不会亮。
     */
    @Transactional
    public List<Map<String, Object>> recomputeAllInsuranceTypes() {
        final int curYear = businessYear.getYear();
        final String curYearStr = String.valueOf(curYear);
        final String lastYearStr = String.valueOf(curYear - 1);

        // 一次全表读，内存建索引：当年险种 / 去年险种 / 当年险种全空的人 / 有正常参保的最大数字年
        Map<String, String> active = new HashMap<>();
        Map<String, String> lastType = new HashMap<>();
        Map<String, Integer> maxYear = new HashMap<>();
        Set<String> currentActive = new HashSet<>();   // 当年有正常参保记录（含险种空白），用于区分「待补」与「断保」
        Set<String> multiType = new HashSet<>();       // 当年并存多种险种 = 唯一键已失效，需人工合并
        for (MedicalInsurance m : medicalInsuranceMapper.findAll()) {
            String card = m.getIdCard();
            if (card == null || card.isEmpty()) continue;
            if (!"正常参保".equals(m.getInsuranceStatus())) continue;
            String y = m.getInsuranceYear();
            if (y == null) continue;
            int d = yearDigits(y);
            if (d > maxYear.getOrDefault(card, 0)) maxYear.put(card, d);
            String t = m.getInsuranceType();
            boolean hasType = t != null && !t.trim().isEmpty();
            if (y.contains(curYearStr)) {
                currentActive.add(card);
                if (hasType) {
                    String prev = active.get(card);
                    if (prev != null && !prev.equals(t.trim())) multiType.add(card);
                    active.putIfAbsent(card, t.trim());
                }
            } else if (y.contains(lastYearStr)) {
                if (hasType) lastType.putIfAbsent(card, t.trim());
            }
        }

        List<Map<String, Object>> diffs = new ArrayList<>();
        for (Household h : householdMapper.findAll()) {
            String card = h.getIdCard();
            if (card == null || card.isEmpty()) continue;
            if (isDeadStatus(h.getStatus())) continue;   // 死亡人员不参与对账，也不计入「共更新 N 位居民」

            String act = active.get(card);
            String want;
            if (act != null && !act.isEmpty()) {
                want = act;
            } else if (currentActive.contains(card)) {
                want = INS_PENDING_TYPE;                 // 在保但险种未填：补录，不催缴
            } else {
                want = lapseSentinel(lastType.get(card), maxYear.getOrDefault(card, 0), curYear);
            }
            String cur = h.getInsuranceType() == null ? "" : h.getInsuranceType().trim();
            if (cur.equals(want)) continue;
            Household patch = new Household();
            patch.setId(h.getId());
            patch.setInsuranceType(want);
            householdMapper.update(patch);
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("idCard", card);
            d.put("name", h.getName() == null ? "" : h.getName());
            d.put("from", cur.isEmpty() ? "（空）" : cur);
            d.put("to", want);
            d.put("action", cur.isEmpty() ? "新增" : ("未参保".equals(want) ? "取消" : "变更"));
            if (multiType.contains(card)) {
                d.put("note", "当年存在多条不同险种，已按「居民 > 职工」取值；唯一键已失效，请人工合并");
            }
            diffs.add(d);
        }
        return diffs;
    }

    /** 当年在保、但台账险种留空时的哨兵：不含职工/居民关键词，也不以「断保」打头，所以靠 Ins_Is_Insured 显式并回已参保侧 */
    private static final String INS_PENDING_TYPE = "险种待补";

    /**
     * 当年多个「正常参保」记录并存时的险种归并（唯一裁决处，两个重算方法共用）。
     * 业务口径（本轮按需求调整）：居民医保优先 > 职工医保 > 其它原样 —— 即"职工不能盖居民、居民能盖职工"。
     * 全部为空返回 null —— 调用方据此判「险种待补」，不要再在这里返回任何断保形态。
     */
    private String pickCurrentType(List<String> types) {
        String worker = null, resident = null, other = null;
        if (types != null) {
            for (String t : types) {
                if (t == null || t.trim().isEmpty()) continue;
                String v = t.trim();
                if (v.contains("职工")) {
                    if (worker == null) worker = v;
                } else if (v.contains("居民") || v.contains("城乡") || v.contains("新农合") || v.contains("学生")) {
                    if (resident == null) resident = v;
                } else if (other == null) {
                    other = v;
                }
            }
        }
        if (resident != null) return resident;   // 居民优先，覆盖职工
        if (worker != null) return worker;
        return other;
    }

    /**
     * 断保系列哨兵的唯一生成处（两个重算方法共用，避免同一口径出现两份实现）。
     * 统一以「断保」打头，SQL 侧才能用 LIKE '断保%' 一次圈出全体。
     * ★ 调用前置条件：当年已无任何正常参保记录。当年在保但险种为空的，必须先在调用处拦成「险种待补」。
     */
    private String lapseSentinel(String lastYearType, int maxInsuredYear, int curYear) {
        if (lastYearType != null && !lastYearType.trim().isEmpty()) {
            return "断保-" + lastYearType.trim();          // 断满 1 年：能报出是哪个险种没续
        }
        if (maxInsuredYear <= 0) return "未参保";           // 从未有过正常参保记录
        int gap = curYear - maxInsuredYear;
        if (gap <= 0) return INS_PENDING_TYPE;              // 兜底：调用方已先拦，正常走不到这里
        return "断保-" + gap;                              // 断满 2 年及以上
    }

    /**
     * insurance_year 是 VARCHAR 自由文本（"2026" 与 "2026年度" 并存），取第一段 4 位数字当年；取不到返回 0。
     * 不引正则：本文件只认这一种年度抽取方式，别再往 Java 里加第二种解析入口。
     */
    private static int yearDigits(String y) {
        if (y == null) return 0;
        for (int i = 0; i + 4 <= y.length(); i++) {
            if (Character.isDigit(y.charAt(i)) && Character.isDigit(y.charAt(i + 1))
                    && Character.isDigit(y.charAt(i + 2)) && Character.isDigit(y.charAt(i + 3))) {
                int v = (y.charAt(i) - '0') * 1000 + (y.charAt(i + 1) - '0') * 100
                        + (y.charAt(i + 2) - '0') * 10 + (y.charAt(i + 3) - '0');
                if (v >= 1990 && v <= 2999) return v;
            }
        }
        return 0;
    }

    /**
     * 从 Excel 导入医保数据（一人多行；同一人同一年唯一键冲突则跳过）
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        // 覆盖/跳过/拒绝的具体明细（截断 50 条，避免前端弹窗炸了）
        List<Map<String, String>> overwriteList = new ArrayList<>();
        List<Map<String, String>> skipList = new ArrayList<>();
        int total = 0, inserted = 0, updated = 0, skipped = 0, failed = 0;
        // 本次导入涉及的身份证（去重）：联动重算攒到循环结束后统一做，不再逐行触发
        Set<String> touched = new LinkedHashSet<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                Map<String, Object> r = new HashMap<>();
                r.put("total", 0); r.put("inserted", 0); r.put("updated", 0); r.put("skipped", 0); r.put("failed", 0); r.put("errors", errors);
                return r;
            }
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) {
                    col.put(name.trim(), i);
                }
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                int lineNo = r + 1;

                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                total++;

                // 读取展示用字段（name 不写入 m，m 只存医保业务字段）
                String excelName = cellString(row.getCell(intOrNeg(col.get("姓名"))));

                MedicalInsurance m = new MedicalInsurance();
                m.setIdCard(idCard.trim());
                // Excel 空值自动补默认值（只补空、不覆盖已填）
                String excelYear = cellString(row.getCell(intOrNeg(col.get("参保年度"))));
                String excelType = cellString(row.getCell(intOrNeg(col.get("医保类型"))));
                String excelStatus = cellString(row.getCell(intOrNeg(col.get("参保状态"))));
                String excelAddr = cellString(row.getCell(intOrNeg(col.get("参保地"))));
                String excelComp = cellString(row.getCell(intOrNeg(col.get("参保单位"))));
                m.setInsuranceYear(!isBlank(excelYear) ? excelYear : businessYear.get());
                m.setInsuranceType(!isBlank(excelType) ? excelType : "居民医保");
                m.setInsuranceStatus(!isBlank(excelStatus) ? excelStatus : "正常参保");
                m.setInsuranceAddress(!isBlank(excelAddr) ? excelAddr : "湖南省/郴州市/永兴县");
                m.setInsuranceCompany(!isBlank(excelComp) ? excelComp : "溪尾村");
                m.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));
                m.setPaymentAmount(cellDecimal(row.getCell(intOrNeg(col.get("缴费金额")))));
                m.setSubsidyAmount(cellDecimal(row.getCell(intOrNeg(col.get("政府补贴金额")))));
                m.setPaymentYears(cellInt(row.getCell(intOrNeg(col.get("已缴费年限")))));
                m.setInsuranceDate(cellDate(row.getCell(intOrNeg(col.get("参保日期")))));

                try {
                    WriteResult wr = writeWithPriority(m);
                    // 展示用：Excel 没填的字段反查数据库补齐
                    String finalName = !isBlank(excelName) ? excelName.trim() : "";
                    String finalYear = !isBlank(excelYear) ? excelYear.trim() : businessYear.get();
                    String finalType = !isBlank(excelType) ? excelType.trim() : "居民医保";
                    if (finalName.isEmpty()) {
                        Household hh = householdMapper.findByIdCard(idCard.trim());
                        if (hh != null) finalName = hh.getName() != null ? hh.getName() : "";
                    }

                    if (wr == WriteResult.INSERTED) {
                        inserted++; touched.add(m.getIdCard());
                    } else if (wr == WriteResult.OVERWRITTEN) {
                        updated++; touched.add(m.getIdCard());
                        if (overwriteList.size() < 50) {
                            Map<String, String> item = new LinkedHashMap<>();
                            item.put("lineNo", String.valueOf(lineNo));
                            item.put("idCard", idCard.trim());
                            item.put("name", finalName);
                            item.put("year", finalYear);
                            item.put("type", finalType);
                            item.put("reason", "同年度已有参保记录，已用新值覆盖");
                            overwriteList.add(item);
                        }
                    } else if (wr == WriteResult.REJECTED) {
                        skipped++;
                        if (skipList.size() < 50) {
                            Map<String, String> item = new LinkedHashMap<>();
                            item.put("lineNo", String.valueOf(lineNo));
                            item.put("idCard", idCard.trim());
                            item.put("name", finalName);
                            item.put("year", finalYear);
                            item.put("type", finalType);
                            item.put("reason", "当年已有居民医保，职工医保不得覆盖居民");
                            skipList.add(item);
                        }
                    } else {
                        skipped++;
                        if (skipList.size() < 50) {
                            Map<String, String> item = new LinkedHashMap<>();
                            item.put("lineNo", String.valueOf(lineNo));
                            item.put("idCard", idCard.trim());
                            item.put("name", finalName);
                            item.put("year", finalYear);
                            item.put("type", finalType);
                            item.put("reason", "写入失败（可能是数据库唯一键冲突）");
                            skipList.add(item);
                        }
                    }
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + idCard + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }

        // 联动重算：行数少时只重算涉及的人；行数多时改走一次全量对账——
        // 逐行重算的代价是 3N 次往返，且每次都带 head_name 关联子查询，全量对账只扫两遍表。
        if (!touched.isEmpty()) {
            if (touched.size() <= 200) {
                for (String card : touched) recomputeHouseholdInsuranceType(card);
            } else {
                recomputeAllInsuranceTypes();
            }
        }

        Map<String, Object> r = new HashMap<>();
        r.put("total", total);
        r.put("inserted", inserted);
        r.put("updated", updated);
        r.put("skipped", skipped);
        r.put("failed", failed);
        r.put("errors", errors);
        r.put("overwriteTotal", updated);
        r.put("overwriteList", overwriteList);
        r.put("skipTotal", skipped);
        r.put("skipList", skipList);
        return r;
    }

    private int intOrNeg(Integer idx) { return idx == null ? -1 : idx; }

    private Cell at(Row row, int idx) { return idx < 0 ? null : row.getCell(idx); }

    private String cellString(Cell cell) {
        if (cell == null) return null;
        switch (cell.getCellType()) {
            case STRING: return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                double d = cell.getNumericCellValue();
                return (d == Math.rint(d)) ? String.valueOf((long) d) : String.valueOf(d);
            case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try { return cell.getStringCellValue(); }
                catch (Exception e) { return String.valueOf(cell.getNumericCellValue()); }
            default: return null;
        }
    }

    private BigDecimal cellDecimal(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return new BigDecimal(s.trim().replace(",", "")); } catch (Exception e) { return null; }
    }

    private Integer cellInt(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return (int) Double.parseDouble(s.trim()); } catch (Exception e) { return null; }
    }

    private LocalDate cellDate(Cell cell) {
        return ExcelDateUtil.fromCell(cell);
    }

    /**
     * 按身份证精确取该人全部年度参保记录（走索引，零扫描）。
     * 存在的意义：前端「展开历年记录」和「新增时带入上年度信息」原本都在调 search + size=500，
     * 而 search 的 keyword 是多列 OR LIKE，用不上索引 → 每次输身份证都触发一遍全表扫 + filesort。
     * 返回按 insurance_year 原文（年度倒序由前端负责，这里不重复排一次）。
     */
    public List<MedicalInsurance> listRecordsByIdCard(String idCard) {
        if (idCard == null || idCard.trim().isEmpty()) return new ArrayList<>();
        List<MedicalInsurance> list = medicalInsuranceMapper.listByIdCard(idCard.trim());
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * 死亡口径：status 含「死亡 / 去世 / 身故」任一关键词即为已故。
     * 「注销」「空挂户」不算死亡 —— 那是户口注销或待遇停发，人还在。
     * ★ public 是给养老 / 高龄 / 特困三个 Service 复用的【静态调用】，不注入 Bean，因此没有循环依赖。
     * ★ 关键词只有这一处 Java 定义需要维护；HouseholdController 里还有两处内联副本（方法体内联、不便跨类调用），改词必须一起改。
     */
    public static boolean isDeadStatus(String status) {
        if (status == null) return false;
        String s = status.trim();
        return s.contains("死亡") || s.contains("去世") || s.contains("身故");
    }
}