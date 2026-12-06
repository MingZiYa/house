package com.hp.house.service;

import com.hp.house.entity.*;
import com.hp.house.mapper.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 综合社会救助统计：特困/低保/脱贫/监测/高龄补贴/养老待遇/重残/两项补贴/就业/大学生。
 * 全部内存聚合（各 Mapper 均有 findAll），SQL CASE 写不动户号去重 + 状态模糊匹配组合。
 */
@Service
public class SocialStatisticsService {

    private final HouseholdMapper householdMapper;
    private final TekunInfoMapper tekunMapper;
    private final DibaoInfoMapper dibaoMapper;
    private final GaolingInfoMapper gaolingMapper;
    private final SubsidyInfoMapper subsidyMapper;
    private final DisabilityInfoMapper disabilityMapper;
    private final PensionInsuranceMapper pensionMapper;
    private final EmploymentInfoMapper employmentMapper;
    private final StudentInfoMapper studentMapper;

    public SocialStatisticsService(HouseholdMapper householdMapper,
                                    TekunInfoMapper tekunMapper,
                                    DibaoInfoMapper dibaoMapper,
                                    GaolingInfoMapper gaolingMapper,
                                    SubsidyInfoMapper subsidyMapper,
                                    DisabilityInfoMapper disabilityMapper,
                                    PensionInsuranceMapper pensionMapper,
                                    EmploymentInfoMapper employmentMapper,
                                    StudentInfoMapper studentMapper) {
        this.householdMapper = householdMapper;
        this.tekunMapper = tekunMapper;
        this.dibaoMapper = dibaoMapper;
        this.gaolingMapper = gaolingMapper;
        this.subsidyMapper = subsidyMapper;
        this.disabilityMapper = disabilityMapper;
        this.pensionMapper = pensionMapper;
        this.employmentMapper = employmentMapper;
        this.studentMapper = studentMapper;
    }

    /** 综合聚合：一次性返回全部 12 项统计，避免 N+1 请求 */
    public Map<String, Object> overview() {
        Map<String, Object> r = new LinkedHashMap<>();

        // 加载全量（各 Mapper 均有 findAll）
        List<Household> households = householdMapper.findAll();
        List<TekunInfo> tekuns = tekunMapper.findAll();
        List<GaolingInfo> gaolings = gaolingMapper.findAll();
        List<SubsidyInfo> subsidies = subsidyMapper.findAll();
        List<DisabilityInfo> disabilities = disabilityMapper.findAll();
        List<PensionInsurance> pensions = pensionMapper.findAll();
        List<EmploymentInfo> employments = employmentMapper.findAll();
        List<StudentInfo> students = studentMapper.findAll();

        // 总人口（排除死亡）
        long totalPop = households.stream()
                .filter(h -> !"死亡".equals(h.getStatus() == null ? "正常" : h.getStatus().trim()))
                .count();
        r.put("totalPopulation", totalPop);

        // 1. 特困：按 householdNo 去重算户数，人数直接 count，状态=正常
        Set<String> tekunHouses = new HashSet<>();
        long tekunPeople = 0;
        for (TekunInfo t : tekuns) {
            String st = t.getTekunStatus();
            if (st != null && st.contains("正常")) {
                tekunPeople++;
                if (t.getHouseholdNo() != null) tekunHouses.add(t.getHouseholdNo().trim());
            }
        }
        r.put("tekun", Map.of("houses", (long) tekunHouses.size(), "people", tekunPeople));

        // 2. 低保：数据库直接按户主 category 分桶（与低保页面 summary SQL 口径完全一致，排除低保边缘户）
        List<Map<String, Object>> dibaoBuckets = dibaoMapper.summaryByHeadCategory();
        long danrenHouses = 0, danrenPeople = 0;
        long zhenghuHouses = 0, zhenghuPeople = 0;
        java.math.BigDecimal totalMonthly = java.math.BigDecimal.ZERO;
        for (Map<String, Object> row : dibaoBuckets) {
            String bucket = (String) row.get("bucket");
            long hc = ((Number) row.get("householdCount")).longValue();
            long mc = ((Number) row.get("memberCount")).longValue();
            Object mt = row.get("monthlyTotal");
            if (mt != null && mt.toString().length() > 0) totalMonthly = totalMonthly.add(new java.math.BigDecimal(mt.toString()));
            if ("整户保".equals(bucket))     { zhenghuHouses = hc; zhenghuPeople = mc; }
            else if ("单人保".equals(bucket)) { danrenHouses  = hc; danrenPeople  = mc; }
        }
        long dibaoHouseCnt = danrenHouses + zhenghuHouses;
        long dibaoPeople   = danrenPeople + zhenghuPeople;
        r.put("dibao", Map.of(
                "houses", dibaoHouseCnt,
                "people", dibaoPeople,
                "danrenHouses", danrenHouses,
                "danrenPeople", danrenPeople,
                "zhenghuHouses", zhenghuHouses,
                "zhenghuPeople", zhenghuPeople,
                "totalMonthly", totalMonthly,
                "avgMonthly", dibaoHouseCnt == 0 ? java.math.BigDecimal.ZERO : totalMonthly.divide(java.math.BigDecimal.valueOf(dibaoHouseCnt), 2, java.math.RoundingMode.HALF_UP),
                "totalYearly", totalMonthly.multiply(java.math.BigDecimal.valueOf(12))
        ));

        // 3. 脱贫户：household.is_tuopinhu = 1，户号去重 + 人数
        Set<String> tuopinHouses = new HashSet<>();
        long tuopinPeople = 0;
        for (Household h : households) {
            if (h.getIsTuopinhu() != null && h.getIsTuopinhu() == 1) {
                tuopinPeople++;
                if (h.getHouseholdNo() != null) tuopinHouses.add(h.getHouseholdNo().trim());
            }
        }
        r.put("tuopinhu", Map.of("houses", (long) tuopinHouses.size(), "people", tuopinPeople));

        // 4. 监测户：household.is_jiancehu = 1
        Set<String> jianceHouses = new HashSet<>();
        long jiancePeople = 0;
        for (Household h : households) {
            if (h.getIsJiancehu() != null && h.getIsJiancehu() == 1) {
                jiancePeople++;
                if (h.getHouseholdNo() != null) jianceHouses.add(h.getHouseholdNo().trim());
            }
        }
        r.put("jiancehu", Map.of("houses", (long) jianceHouses.size(), "people", jiancePeople));

        // 5. 脱贫+监测合并
        Set<String> povertyAllHouses = new HashSet<>();
        povertyAllHouses.addAll(tuopinHouses);
        povertyAllHouses.addAll(jianceHouses);
        r.put("povertyTotal", Map.of("houses", (long) povertyAllHouses.size(),
                "people", tuopinPeople + jiancePeople));

        // 6. 高龄补贴：状态正常 + 分档（80-89 / 90+）
        //    年龄口径 = 优先用 birthDate 实时算，算不出再回退 age 快照（与 Mapper Live_Age SQL 一致）
        long glAll = 0, gl80_89 = 0, gl90plus = 0;
        java.time.LocalDate today = java.time.LocalDate.now();
        for (GaolingInfo g : gaolings) {
            String s = g.getGaolingStatus();
            // COALESCE(s, '正常') = '正常'：NULL 视为正常，与 Mapper Is_Active 口径一致
            if (s != null && !s.trim().isEmpty() && !s.contains("正常")) continue;
            glAll++;
            Integer age = null;
            if (g.getBirthDate() != null) {
                age = (int) java.time.temporal.ChronoUnit.YEARS.between(g.getBirthDate(), today);
            } else {
                age = g.getAge();
            }
            if (age != null && age >= 90) gl90plus++;
            else if (age != null && age >= 80) gl80_89++;
        }
        r.put("gaoling", Map.of(
                "people", glAll,
                "age80to89", gl80_89,
                "age90plus", gl90plus
        ));

        // 7. 养老待遇：精确统计在享人员（待遇人员 / 职工待遇），按保险类型分职工/居民
        Set<String> allBenefitCards = new HashSet<>();
        long pensionWorker = 0, pensionResident = 0;
        for (PensionInsurance p : pensions) {
            String st = p.getInsuranceStatus();
            if (st == null || !(st.equals("待遇人员") || st.equals("职工待遇"))) continue;
            if (p.getIdCard() != null) allBenefitCards.add(p.getIdCard().trim());
            // 按 insuranceType 分桶（城镇职工 / 城乡居民）
            String t = p.getInsuranceType() == null ? "" : p.getInsuranceType();
            if (t.contains("职工"))      pensionWorker++;
            else if (t.contains("居民")) pensionResident++;
        }
        r.put("pensionBenefit", Map.of(
                "people", (long) allBenefitCards.size(),
                "worker", pensionWorker,
                "resident", pensionResident
        ));

        // 8. 重残：household.is_zhongcan=1（排除 status=注销 的）+ disability_info 的 1/2 级（排除注销/停发）
        Set<String> severeCards = new HashSet<>();
        for (Household h : households) {
            String hs = h.getStatus() == null ? "正常" : h.getStatus().trim();
            if ("注销".equals(hs)) continue;
            if (h.getIsZhongcan() != null && h.getIsZhongcan() == 1 && h.getIdCard() != null) {
                severeCards.add(h.getIdCard().trim());
            }
        }
        // disability_info 里 1/2 级的补充，同时按 level/category 分桶
        Map<String, Long> levelBuckets = new LinkedHashMap<>(); // 一级/二级/三级及以下/未评定
        Map<String, Long> categoryBuckets = new LinkedHashMap<>(); // 视力/听力/肢体/智力/精神/多重/其他
        Set<String> severeFromDisability = new HashSet<>();
        for (DisabilityInfo d : disabilities) {
            String dst = d.getCertifyStatus() == null ? "" : d.getCertifyStatus();
            if (dst.contains("注销") || dst.contains("停发")) continue;
            if (d.getIdCard() == null) continue;
            String idc = d.getIdCard().trim();
            String level = d.getDisabilityLevel() == null ? "" : d.getDisabilityLevel().trim();
            String cat = d.getDisabilityCategory() == null ? "" : d.getDisabilityCategory().trim();
            boolean isSevere = level.contains("1") || level.contains("一级")
                    || level.contains("2") || level.contains("二级");
            if (isSevere) severeFromDisability.add(idc);
            // 等级分桶
            String levelKey;
            if (level.contains("1") || level.contains("一级"))       levelKey = "一级";
            else if (level.contains("2") || level.contains("二级"))   levelKey = "二级";
            else if (level.contains("3") || level.contains("三级")
                  || level.contains("4") || level.contains("四级"))   levelKey = "三级及以下";
            else levelKey = "未评定";
            levelBuckets.merge(levelKey, 1L, Long::sum);
            // 类别分桶
            String catKey;
            if (cat.contains("视力"))      catKey = "视力残疾";
            else if (cat.contains("听力")) catKey = "听力残疾";
            else if (cat.contains("言语")) catKey = "言语残疾";
            else if (cat.contains("肢体")) catKey = "肢体残疾";
            else if (cat.contains("智力")) catKey = "智力残疾";
            else if (cat.contains("精神")) catKey = "精神残疾";
            else if (cat.contains("多重")) catKey = "多重残疾";
            else catKey = "其他";
            categoryBuckets.merge(catKey, 1L, Long::sum);
        }
        severeCards.addAll(severeFromDisability);
        r.put("severeDisabled", Map.of(
                "people", (long) severeCards.size(),
                "levelBuckets", levelBuckets,
                "categoryBuckets", categoryBuckets
        ));

        // 9. 两项补贴：SubsidyInfo.livingStatus + nursingStatus
        long both = 0, onlyLiving = 0, onlyNursing = 0;
        for (SubsidyInfo s : subsidies) {
            boolean l = s.getLivingStatus() != null && s.getLivingStatus().contains("正常");
            boolean n = s.getNursingStatus() != null && s.getNursingStatus().contains("正常");
            if (l && n) both++;
            else if (l) onlyLiving++;
            else if (n) onlyNursing++;
        }
        r.put("subsidyTwo", Map.of(
                "both", both,              // 同时享受生活+护理
                "onlyLiving", onlyLiving,  // 仅生活补贴
                "onlyNursing", onlyNursing // 仅护理补贴
        ));

        // 10. 就业：employment_status = 已就业
        long employed = employments.stream()
                .filter(e -> { String s = e.getEmploymentStatus(); return s != null && s.contains("已就业"); })
                .count();
        r.put("employed", Map.of("people", employed));

        // 11. 大学生：edu_level 含 专科/本科/研究生 + study_status=在读
        long collegeStudents = 0;
        for (StudentInfo s : students) {
            String edu = s.getEduLevel();
            String st = s.getStudyStatus();
            boolean isCollege = edu != null && (edu.contains("专科") || edu.contains("本科")
                    || edu.contains("研究生") || edu.contains("硕士") || edu.contains("博士"));
            boolean isActive = st == null || st.isEmpty() || st.contains("在读") || st.contains("毕业");
            if (isCollege && isActive) collegeStudents++;
        }
        r.put("collegeStudents", Map.of("people", collegeStudents));

        return r;
    }

    // ========== 组别分布：按 group_name 聚合各救助类型 ==========

    /**
     * 返回每个组别在各救助类型下的人数统计，用于 ECharts 多系列柱状图。
     * 结构：{ groups: ["一组","二组",...], series: [{ name: "低保", data: [10,8,...] }, ...] }
     */
    public Map<String, Object> distributionByGroup() {
        List<Household> households = householdMapper.findAll();
        List<TekunInfo> tekuns = tekunMapper.findAll();
        List<DibaoInfo> dibaos = dibaoMapper.findAll();
        List<GaolingInfo> gaolings = gaolingMapper.findAll();
        List<SubsidyInfo> subsidies = subsidyMapper.findAll();
        List<PensionInsurance> pensions = pensionMapper.findAll();
        List<EmploymentInfo> employments = employmentMapper.findAll();
        List<StudentInfo> students = studentMapper.findAll();
        List<DisabilityInfo> disabilities = disabilityMapper.findAll();

        // 收集所有组别（从 household.group）
        Set<String> groupSet = new TreeSet<>();
        for (Household h : households) {
            if (h.getGroup() != null && !h.getGroup().trim().isEmpty()) groupSet.add(h.getGroup().trim());
        }
        List<String> groups = new ArrayList<>(groupSet);
        int n = groups.size();

        // 辅助：创建组别索引
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < n; i++) idx.put(groups.get(i), i);

        // 各救助类型的桶
        long[] tekunArr     = new long[n];
        long[] dibaoArr     = new long[n];
        long[] gaolingArr   = new long[n];
        long[] pensionArr   = new long[n];
        long[] subsidyArr   = new long[n];
        long[] employedArr  = new long[n];
        long[] collegeArr   = new long[n];
        long[] severeArr    = new long[n];

        // 1. 特困：状态正常，按 groupName
        for (TekunInfo t : tekuns) {
            if (t.getTekunStatus() != null && t.getTekunStatus().contains("正常")) {
                String g = t.getGroupName();
                if (g != null && idx.containsKey(g.trim())) tekunArr[idx.get(g.trim())]++;
            }
        }

        // 2. 低保：在保+有金额+非边缘户，用 groupName
        for (DibaoInfo d : dibaos) {
            String st = d.getDibaoStatus();
            if (st != null && (st.contains("停保") || st.contains("暂停"))) continue;
            if (d.getMonthlyAmount() == null || d.getMonthlyAmount().compareTo(BigDecimal.ZERO) <= 0) continue;
            String g = d.getGroupName();
            if (g != null && idx.containsKey(g.trim())) dibaoArr[idx.get(g.trim())]++;
        }

        // 3. 高龄：状态正常
        for (GaolingInfo g : gaolings) {
            String s = g.getGaolingStatus();
            if (s != null && !s.trim().isEmpty() && !s.contains("正常")) continue;
            String gn = g.getGroupName();
            if (gn != null && idx.containsKey(gn.trim())) gaolingArr[idx.get(gn.trim())]++;
        }

        // 4. 养老待遇：insurance_status = 待遇人员/职工待遇
        for (PensionInsurance p : pensions) {
            String st = p.getInsuranceStatus();
            if (st == null || !(st.equals("待遇人员") || st.equals("职工待遇"))) continue;
            String gn = p.getGroupName();
            if (gn != null && idx.containsKey(gn.trim())) pensionArr[idx.get(gn.trim())]++;
        }

        // 5. 两项补贴：生活或护理正常
        for (SubsidyInfo s : subsidies) {
            boolean l = s.getLivingStatus() != null && s.getLivingStatus().contains("正常");
            boolean n2 = s.getNursingStatus() != null && s.getNursingStatus().contains("正常");
            if (!l && !n2) continue;
            String gn = s.getGroupName();
            if (gn != null && idx.containsKey(gn.trim())) subsidyArr[idx.get(gn.trim())]++;
        }

        // 6. 就业：已就业
        for (EmploymentInfo e : employments) {
            String s = e.getEmploymentStatus();
            if (s == null || !s.contains("已就业")) continue;
            String gn = e.getGroupName();
            if (gn != null && idx.containsKey(gn.trim())) employedArr[idx.get(gn.trim())]++;
        }

        // 7. 大学生：在读/毕业的专科及以上
        for (StudentInfo s : students) {
            String edu = s.getEduLevel();
            String st = s.getStudyStatus();
            boolean isCollege = edu != null && (edu.contains("专科") || edu.contains("本科")
                    || edu.contains("研究生") || edu.contains("硕士") || edu.contains("博士"));
            boolean isActive = st == null || st.isEmpty() || st.contains("在读") || st.contains("毕业");
            if (!isCollege || !isActive) continue;
            String gn = s.getGroupName();
            if (gn != null && idx.containsKey(gn.trim())) collegeArr[idx.get(gn.trim())]++;
        }

        // 8. 重残：household.is_zhongcan 或 disability 1/2级
        Set<String> severeCards = new HashSet<>();
        for (Household h : households) {
            String hs = h.getStatus() == null ? "正常" : h.getStatus().trim();
            if ("注销".equals(hs)) continue;
            if (h.getIsZhongcan() != null && h.getIsZhongcan() == 1 && h.getIdCard() != null) {
                severeCards.add(h.getIdCard().trim());
            }
        }
        for (DisabilityInfo d : disabilities) {
            String dst = d.getCertifyStatus() == null ? "" : d.getCertifyStatus();
            if (dst.contains("注销") || dst.contains("停发")) continue;
            String level = d.getDisabilityLevel() == null ? "" : d.getDisabilityLevel();
            boolean isSevere = level.contains("1") || level.contains("一级") || level.contains("2") || level.contains("二级");
            if (isSevere && d.getIdCard() != null) severeCards.add(d.getIdCard().trim());
        }
        // 按 household.group 统计（同户多人同组别）
        Map<String, Long> severeByGroup = new HashMap<>();
        for (Household h : households) {
            if (h.getIdCard() != null && severeCards.contains(h.getIdCard().trim()) && h.getGroup() != null) {
                String g = h.getGroup().trim();
                if (idx.containsKey(g)) severeByGroup.merge(g, 1L, Long::sum);
            }
        }
        for (Map.Entry<String, Long> e : severeByGroup.entrySet()) {
            severeArr[idx.get(e.getKey())] = e.getValue();
        }

        // 构造 series
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("groups", groups);

        List<Map<String, Object>> series = new ArrayList<>();
        series.add(buildSeries("特困",     tekunArr));
        series.add(buildSeries("低保",     dibaoArr));
        series.add(buildSeries("高龄补贴", gaolingArr));
        series.add(buildSeries("养老待遇", pensionArr));
        series.add(buildSeries("两项补贴", subsidyArr));
        series.add(buildSeries("已就业",   employedArr));
        series.add(buildSeries("大学生",   collegeArr));
        series.add(buildSeries("重残",     severeArr));
        r.put("series", series);

        return r;
    }

    private Map<String, Object> buildSeries(String name, long[] arr) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("data", arr);
        return m;
    }

    /** 导出组别分布明细 Excel：组别 × 8 类救助人数 */
    public byte[] exportDistributionExcel() {
        Map<String, Object> dist = distributionByGroup();
        List<String> groups = (List<String>) dist.get("groups");
        List<Map<String, Object>> series = (List<Map<String, Object>>) dist.get("series");

        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("各组别救助分布");

            // 表头样式
            CellStyle hdr = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true);
            hdr.setFont(f); hdr.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            hdr.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hdr.setAlignment(HorizontalAlignment.CENTER);

            // 合计行样式
            CellStyle totalStyle = wb.createCellStyle();
            Font tf = wb.createFont(); tf.setBold(true); tf.setColor(IndexedColors.RED.getIndex());
            totalStyle.setFont(tf);
            totalStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            totalStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 构造表头
            List<String> headers = new ArrayList<>();
            headers.add("组别");
            for (Map<String, Object> s : series) headers.add((String) s.get("name"));
            headers.add("合计");

            Row hr = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell c = hr.createCell(i);
                c.setCellValue(headers.get(i));
                c.setCellStyle(hdr);
            }

            // 写数据行
            long[] colTotal = new long[series.size()]; // 每列合计
            for (int i = 0; i < groups.size(); i++) {
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(groups.get(i));
                long rowSum = 0;
                for (int j = 0; j < series.size(); j++) {
                    long[] dataArr = (long[]) series.get(j).get("data");
                    long val = dataArr[i];
                    row.createCell(j + 1).setCellValue(val);
                    colTotal[j] += val;
                    rowSum += val;
                }
                row.createCell(series.size() + 1).setCellValue(rowSum);
            }

            // 合计行
            Row tr = sheet.createRow(groups.size() + 1);
            Cell tc0 = tr.createCell(0); tc0.setCellValue("合计"); tc0.setCellStyle(totalStyle);
            long grandTotal = 0;
            for (int j = 0; j < series.size(); j++) {
                Cell tc = tr.createCell(j + 1); tc.setCellValue(colTotal[j]); tc.setCellStyle(totalStyle);
                grandTotal += colTotal[j];
            }
            Cell tcLast = tr.createCell(series.size() + 1);
            tcLast.setCellValue(grandTotal);
            tcLast.setCellStyle(totalStyle);

            // 自动列宽
            for (int i = 0; i < headers.size(); i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("导出分布数据失败: " + e.getMessage(), e);
        }
    }

    // ========== 导出：每种口径一个表头 + 行构造 ==========

    public byte[] exportExcel(String type) {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("名单");
            CellStyle hdr = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true);
            hdr.setFont(f); hdr.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            hdr.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            List<String[]> rows = switch (type) {
                case "tekun"    -> exportTekun();
                case "dibao"    -> exportDibao();
                case "tuopinhu" -> exportPoverty("tuopinhu");
                case "jiancehu" -> exportPoverty("jiancehu");
                case "poverty"  -> exportPoverty("all");
                case "gaoling"  -> exportGaoling();
                case "pension"  -> exportPension();
                case "severe"   -> exportSevere();
                case "subsidy"  -> exportSubsidy();
                case "employed" -> exportEmployed();
                case "college"  -> exportCollege();
                default -> throw new IllegalArgumentException("未知导出类型: " + type);
            };

            // 写表头
            String[] headers = rows.remove(0);
            Row hr = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) { Cell c = hr.createCell(i); c.setCellValue(headers[i]); c.setCellStyle(hdr); }
            // 写数据
            for (int i = 0; i < rows.size(); i++) {
                Row row = sheet.createRow(i + 1);
                String[] r = rows.get(i);
                for (int j = 0; j < r.length; j++) row.createCell(j).setCellValue(r[j] == null ? "" : r[j]);
            }
            // 自动列宽
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("导出失败: " + e.getMessage(), e);
        }
    }

    private static String nvl(Object o) { return o == null ? "" : o.toString(); }
    private static String nvl(BigDecimal d) { return d == null ? "" : d.toPlainString(); }

    // ---- 特困：状态含"正常" ----
    private List<String[]> exportTekun() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","特困类型","供养级别","月保障金","护理补贴","状态","审批日期"});
        int i = 1;
        for (TekunInfo t : tekunMapper.findAll()) {
            String st = t.getTekunStatus();
            if (st == null || !st.contains("正常")) continue;
            r.add(new String[]{String.valueOf(i++), nvl(t.getIdCard()), nvl(t.getHouseholdName()), nvl(t.getHouseholdNo()),
                    nvl(t.getGroupName()), nvl(t.getTekunType()), nvl(t.getCareLevel()),
                    nvl(t.getMonthlyAmount()), nvl(t.getCareAmount()), nvl(t.getTekunStatus()),
                    nvl(t.getApprovalDate())});
        }
        return r;
    }

    // ---- 低保：summaryByHeadCategory 分桶，排除边缘户 ----
    private List<String[]> exportDibao() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","户主身份证","户主姓名","户类型","成员身份证","成员姓名","与户主关系","保障身份","月保障金","保障状态","组别"});
        // 先拿分桶
        Map<String, String> headBucket = new HashMap<>();
        for (Map<String, Object> row : dibaoMapper.summaryByHeadCategory()) {
            String bucket = (String) row.get("bucket");
            // summaryByHeadCategory 返回的只有整户保/单人保（边缘户已排除），这里只做映射
        }
        // 直接查所有在保的、有金额的（口径与统计一致）
        // 用已有的 listPaged / findByHeads 太复杂，直接从 findAll 按 monthly_amount > 0 过滤
        Set<String> doneHeads = new HashSet<>();
        List<DibaoInfo> all = dibaoMapper.findAll();
        // 按户主分组
        Map<String, List<DibaoInfo>> byHead = new LinkedHashMap<>();
        Map<String, DibaoInfo> headRowOf = new HashMap<>();
        for (DibaoInfo d : all) {
            String headKey = d.getDibaoHeadIdCard() != null && !d.getDibaoHeadIdCard().isEmpty() ? d.getDibaoHeadIdCard() : d.getIdCard();
            byHead.computeIfAbsent(headKey, k -> new ArrayList<>()).add(d);
            if (d.getIdCard() != null && d.getIdCard().equals(headKey)) headRowOf.put(headKey, d);
        }
        // 过滤：排除停保/暂停 + 排除边缘户（没金额），与 summaryByHeadCategory 口径一致
        int i = 1;
        for (Map.Entry<String, List<DibaoInfo>> e : byHead.entrySet()) {
            List<DibaoInfo> members = e.getValue();
            // 过滤掉停保/暂停的成员后，检查整户是否还有在保有金额的人
            boolean hasActiveFunded = members.stream().anyMatch(m -> {
                String st = m.getDibaoStatus();
                boolean paused = st != null && (st.contains("停保") || st.contains("暂停"));
                if (paused) return false;
                return m.getMonthlyAmount() != null && m.getMonthlyAmount().compareTo(BigDecimal.ZERO) > 0;
            });
            if (!hasActiveFunded) continue;
            DibaoInfo head = headRowOf.get(e.getKey());
            String headName = head != null ? head.getHouseholdName() : (members.get(0).getHouseholdName() != null ? members.get(0).getHouseholdName() : "");
            String cat = head != null && head.getDibaoCategory() != null ? head.getDibaoCategory() : "";
            if (cat.contains("整户保"))         cat = "整户保";
            else if (cat.contains("单人保") || cat.contains("边缘") || cat.contains("底边"))
                                                  cat = "单人保";
            else                                  cat = cat.isEmpty() ? "单人保" : cat;
            for (DibaoInfo m : members) {
                // 跳过停保/暂停的 + 跳过边缘户（没金额）
                String st = m.getDibaoStatus();
                boolean paused = st != null && (st.contains("停保") || st.contains("暂停"));
                if (paused) continue;
                if (m.getMonthlyAmount() == null || m.getMonthlyAmount().compareTo(BigDecimal.ZERO) <= 0) continue;
                r.add(new String[]{String.valueOf(i++), e.getKey(), headName, cat,
                        nvl(m.getIdCard()), nvl(m.getHouseholdName()), nvl(m.getRelationToHead()),
                        nvl(m.getDibaoCategory()), nvl(m.getMonthlyAmount()), nvl(m.getDibaoStatus()), nvl(m.getGroupName())});
            }
        }
        return r;
    }

    // ---- 脱贫户/监测户 ----
    private List<String[]> exportPoverty(String type) {
        boolean withTypeCol = "all".equals(type);
        List<String[]> r = new ArrayList<>();
        if (withTypeCol) {
            r.add(new String[]{"序号","类型","身份证号","姓名","户号","组别","联系电话"});
        } else {
            r.add(new String[]{"序号","身份证号","姓名","户号","组别","联系电话"});
        }
        int i = 1;
        for (Household h : householdMapper.findAll()) {
            boolean isTuopin = h.getIsTuopinhu() != null && h.getIsTuopinhu() == 1;
            boolean isJiance = h.getIsJiancehu() != null && h.getIsJiancehu() == 1;
            String tag = null;
            if ("tuopinhu".equals(type) && isTuopin)       tag = "脱贫户";
            else if ("jiancehu".equals(type) && isJiance)   tag = "监测户";
            else if ("all".equals(type)) {
                if (isTuopin && isJiance) tag = "脱贫户+监测户";
                else if (isTuopin)        tag = "脱贫户";
                else if (isJiance)        tag = "监测户";
            }
            if (tag == null) continue;
            if (withTypeCol) {
                r.add(new String[]{String.valueOf(i++), tag, nvl(h.getIdCard()), nvl(h.getName()),
                        nvl(h.getHouseholdNo()), nvl(h.getGroup()), nvl(h.getPhone())});
            } else {
                r.add(new String[]{String.valueOf(i++), nvl(h.getIdCard()), nvl(h.getName()),
                        nvl(h.getHouseholdNo()), nvl(h.getGroup()), nvl(h.getPhone())});
            }
        }
        return r;
    }

    // ---- 高龄补贴：状态正常 ----
    private List<String[]> exportGaoling() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","年龄","月补贴","状态","审批日期"});
        LocalDate today = LocalDate.now();
        int i = 1;
        for (GaolingInfo g : gaolingMapper.findAll()) {
            String s = g.getGaolingStatus();
            if (s != null && !s.trim().isEmpty() && !s.contains("正常")) continue;
            Integer age = g.getBirthDate() != null ? (int) ChronoUnit.YEARS.between(g.getBirthDate(), today) : g.getAge();
            r.add(new String[]{String.valueOf(i++), nvl(g.getIdCard()), nvl(g.getHouseholdName()), nvl(g.getHouseholdNo()),
                    nvl(g.getGroupName()), age != null ? age.toString() : "", nvl(g.getMonthlyAmount()),
                    nvl(g.getGaolingStatus()), nvl(g.getApprovalDate())});
        }
        return r;
    }

    // ---- 养老待遇：insurance_status = 待遇人员/职工待遇 ----
    private List<String[]> exportPension() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","保险类型","参保状态","月养老金"});
        Set<String> seen = new HashSet<>();
        List<PensionInsurance> list = pensionMapper.findAll();
        list.sort(Comparator.comparing((PensionInsurance p) -> nvl(p.getGroupName()))
                .thenComparing(p -> nvl(p.getHouseholdNo()))
                .thenComparing(p -> nvl(p.getHouseholdName())));
        int i = 1;
        for (PensionInsurance p : list) {
            String st = p.getInsuranceStatus();
            if (st == null || !(st.equals("待遇人员") || st.equals("职工待遇"))) continue;
            if (p.getIdCard() != null && !seen.add(p.getIdCard().trim())) continue;
            r.add(new String[]{String.valueOf(i++), nvl(p.getIdCard()), nvl(p.getHouseholdName()), nvl(p.getHouseholdNo()),
                    nvl(p.getGroupName()), nvl(p.getInsuranceType()), nvl(p.getInsuranceStatus()), nvl(p.getMonthlyAmount())});
        }
        return r;
    }

    // ---- 重残：household.is_zhongcan=1 或 disability_info 1/2级 ----
    private List<String[]> exportSevere() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","残疾类别","残疾等级","持证状态","来源"});
        Set<String> seen = new LinkedHashSet<>();
        // household 表
        Map<String, Household> byCard = new HashMap<>();
        List<Household> hs = householdMapper.findAll();
        hs.sort(Comparator.comparing((Household h) -> nvl(h.getGroup())).thenComparing(h -> nvl(h.getHouseholdNo())));
        for (Household h : hs) {
            if (h.getStatus() != null && h.getStatus().trim().equals("注销")) continue;
            if (h.getIsZhongcan() != null && h.getIsZhongcan() == 1 && h.getIdCard() != null) {
                seen.add(h.getIdCard().trim());
                byCard.put(h.getIdCard().trim(), h);
            }
        }
        // disability_info 表 1/2 级补充
        Map<String, DisabilityInfo> disByCard = new HashMap<>();
        for (DisabilityInfo d : disabilityMapper.findAll()) {
            String dst = d.getCertifyStatus() == null ? "" : d.getCertifyStatus();
            if (dst.contains("注销") || dst.contains("停发")) continue;
            if (d.getIdCard() == null) continue;
            String level = d.getDisabilityLevel() == null ? "" : d.getDisabilityLevel();
            boolean isSevere = level.contains("1") || level.contains("一级") || level.contains("2") || level.contains("二级");
            if (isSevere) { seen.add(d.getIdCard().trim()); disByCard.put(d.getIdCard().trim(), d); }
        }
        int i = 1;
        for (String card : seen) {
            Household h = byCard.get(card);
            DisabilityInfo d = disByCard.get(card);
            String name = h != null ? nvl(h.getName()) : (d != null ? nvl(d.getHouseholdName()) : "");
            String houseNo = h != null ? nvl(h.getHouseholdNo()) : (d != null ? nvl(d.getHouseholdNo()) : "");
            String group = h != null ? nvl(h.getGroup()) : (d != null ? nvl(d.getGroupName()) : "");
            String cat = d != null ? nvl(d.getDisabilityCategory()) : "";
            String lvl = d != null ? nvl(d.getDisabilityLevel()) : "";
            String dst = d != null ? nvl(d.getCertifyStatus()) : "";
            String src = (h != null ? "住户表" : "") + (d != null ? (h != null ? "+" : "") + "残疾证" : "");
            r.add(new String[]{String.valueOf(i++), card, name, houseNo, group, cat, lvl, dst, src});
        }
        return r;
    }

    // ---- 两项补贴：living/nursing 状态含"正常" ----
    private List<String[]> exportSubsidy() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","生活补贴状态","护理补贴状态","生活补贴标准","护理补贴标准"});
        List<SubsidyInfo> list = subsidyMapper.findAll();
        list.sort(Comparator.comparing((SubsidyInfo s) -> nvl(s.getGroupName())).thenComparing(s -> nvl(s.getHouseholdNo())).thenComparing(s -> nvl(s.getHouseholdName())));
        int i = 1;
        for (SubsidyInfo s : list) {
            boolean l = s.getLivingStatus() != null && s.getLivingStatus().contains("正常");
            boolean n = s.getNursingStatus() != null && s.getNursingStatus().contains("正常");
            if (!l && !n) continue;
            String bucket = l && n ? "两项都享受" : l ? "仅生活补贴" : "仅护理补贴";
            r.add(new String[]{String.valueOf(i++), nvl(s.getIdCard()), nvl(s.getHouseholdName()), nvl(s.getHouseholdNo()),
                    nvl(s.getGroupName()), nvl(s.getLivingStatus()), nvl(s.getNursingStatus()),
                    nvl(s.getLivingAmount()), nvl(s.getNursingAmount())});
        }
        return r;
    }

    // ---- 就业：employment_status 含"已就业" ----
    private List<String[]> exportEmployed() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","就业方式","就业区域","行业","单位","月薪"});
        List<EmploymentInfo> list = employmentMapper.findAll();
        list.sort(Comparator.comparing((EmploymentInfo e) -> nvl(e.getGroupName())).thenComparing(e -> nvl(e.getHouseholdNo())).thenComparing(e -> nvl(e.getHouseholdName())));
        int i = 1;
        for (EmploymentInfo e : list) {
            String s = e.getEmploymentStatus();
            if (s == null || !s.contains("已就业")) continue;
            r.add(new String[]{String.valueOf(i++), nvl(e.getIdCard()), nvl(e.getHouseholdName()), nvl(e.getHouseholdNo()),
                    nvl(e.getGroupName()), nvl(e.getWorkType()), nvl(e.getWorkArea()),
                    nvl(e.getIndustry()), nvl(e.getEmployer()), nvl(e.getMonthlyIncome())});
        }
        return r;
    }

    // ---- 大学生：edu_level 含专科/本科/研究生 + 状态在读/毕业 ----
    private List<String[]> exportCollege() {
        List<String[]> r = new ArrayList<>();
        r.add(new String[]{"序号","身份证号","姓名","户号","组别","学校","专业","学历","学籍状态","学制","入学年份","毕业年份"});
        List<StudentInfo> list = studentMapper.findAll();
        list.sort(Comparator.comparing((StudentInfo s) -> nvl(s.getGroupName())).thenComparing(s -> nvl(s.getHouseholdNo())).thenComparing(s -> nvl(s.getHouseholdName())));
        int i = 1;
        for (StudentInfo s : list) {
            String edu = s.getEduLevel();
            String st = s.getStudyStatus();
            boolean isCollege = edu != null && (edu.contains("专科") || edu.contains("本科")
                    || edu.contains("研究生") || edu.contains("硕士") || edu.contains("博士"));
            boolean isActive = st == null || st.isEmpty() || st.contains("在读") || st.contains("毕业");
            if (!isCollege || !isActive) continue;
            r.add(new String[]{String.valueOf(i++), nvl(s.getIdCard()), nvl(s.getHouseholdName()), nvl(s.getHouseholdNo()),
                    nvl(s.getGroupName()), nvl(s.getSchool()), nvl(s.getMajor()), nvl(edu), nvl(st),
                    s.getStudyLength() != null ? s.getStudyLength().toString() : "",
                    nvl(s.getEnrollYear()), nvl(s.getGraduateYear())});
        }
        return r;
    }
}