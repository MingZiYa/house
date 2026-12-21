package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.mapper.DibaoInfoMapper;
import com.hp.house.util.ExcelDateUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.text.SimpleDateFormat;
import java.util.Locale;

// ★ 关键：一次通配补回丢失的集合类（List / Map / Set / HashMap / ArrayList / HashSet / Arrays / Collections …）
import java.util.*;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;

/**
 * 住户信息业务逻辑层
 * 提供数据查询、导入、导出等功能
 *
 * @author house
 * @since 1.0.0
 */
@Service
public class HouseholdService {

    @Autowired
    private HouseholdMapper householdMapper;

    @Autowired
    private DibaoInfoMapper dibaoInfoMapper;

    /** 查询所有住户记录（低保标签由 DibaoInfoService 写时同步，读侧零成本） */
    public List<Household> findAll() {
        return householdMapper.findAll();
    }

    public List<Household> search(String keyword, String group, String role, String status, String ins) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        boolean hasRole = role != null && !role.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasIns = ins != null && !ins.isEmpty();
        if (!hasKeyword && !hasGroup && !hasRole && !hasStatus && !hasIns) {
            return householdMapper.findAll();
        }
        return householdMapper.findByConditions(keyword, group, role, status, ins);
    }

    public List<Household> findByHouseholdNo(String householdNo) {
        return householdMapper.findByHouseholdNo(householdNo);
    }

    /** 户主关系关键字：household.relation 为自由文本，兼容历史各种写法 */
    private static final List<String> HEAD_RELATION_KEYS =
            Arrays.asList("户主", "本人", "家长", "主人");

    /** 关系标准字典：与低保台账 relation_to_head 同口径，排在数据库历史值之前 */
    private static final List<String> RELATION_STANDARD = Arrays.asList(
            "户主", "配偶", "子女", "父母", "兄弟姐妹", "祖父母", "外祖父母", "孙子女", "其他");

    /** 降级为普通成员时写入的关系 */
    private static final String RELATION_OTHER = "其他";

    /** 关系列长度上限（与前端 maxlength 保持一致） */
    public static final int RELATION_MAX_LENGTH = 20;

    /**
     * 关系字典：标准值在前 + 数据库现有值去重。
     * 「手动输入」不放进字典，由前端作为特殊交互项追加，避免污染数据库值。
     */
    public List<String> getAllRelations() {
        Set<String> set = new LinkedHashSet<>(RELATION_STANDARD);
        for (Household h : householdMapper.findAll()) {
            String r = h.getRelation();
            if (r != null && !r.trim().isEmpty()) set.add(r.trim());
        }
        return new ArrayList<>(set);
    }

    /**
     * 修改某人的「与户主关系」。
     * 规则：新关系命中户主关键字时，同一户号下若已有其他户主，
     *       force=false 只返回 needConfirm 让前端二次确认；force=true 才把原户主降为「其他」。
     *
     * @param idCard   目标身份证号
     * @param relation 新关系（非空、≤20 字）
     * @param force    是否确认替换户主
     * @return success / message / needConfirm / relation
     */
    @Transactional
    public Map<String, Object> updateRelation(String idCard, String relation, boolean force) {
        Map<String, Object> result = new HashMap<>();
        String card = idCard == null ? "" : idCard.trim();
        String rel  = relation == null ? "" : relation.trim();

        if (card.isEmpty()) { result.put("success", false); result.put("message", "缺少身份证号"); return result; }
        if (rel.isEmpty())  { result.put("success", false); result.put("message", "与户主关系不能为空"); return result; }
        if (rel.length() > RELATION_MAX_LENGTH) {
            result.put("success", false);
            result.put("message", "与户主关系最多 " + RELATION_MAX_LENGTH + " 个字");
            return result;
        }

        Household self = householdMapper.findByIdCard(card);
        if (self == null) { result.put("success", false); result.put("message", "未找到该居民记录"); return result; }

        String no = self.getHouseholdNo() == null ? "" : self.getHouseholdNo().trim();
        boolean newIsHead = HEAD_RELATION_KEYS.contains(rel);

        if (newIsHead && !no.isEmpty()) {
            List<Household> others = new ArrayList<>();
            List<Household> heads = householdMapper.findHeadMembersByNos(
                    Collections.singletonList(no), HEAD_RELATION_KEYS);
            if (heads != null) {
                for (Household h : heads) {
                    if (h.getIdCard() != null && !h.getIdCard().trim().equals(card)) others.add(h);
                }
            }
            if (!others.isEmpty()) {
                if (!force) {
                    StringBuilder names = new StringBuilder();
                    for (Household h : others) {
                        if (names.length() > 0) names.append("、");
                        names.append(h.getName() != null && !h.getName().isEmpty() ? h.getName() : h.getIdCard());
                    }
                    result.put("success", false);
                    result.put("needConfirm", true);
                    result.put("message", "该户（户号 " + no + "）已有户主：" + names + "。继续将把原户主改为「" + RELATION_OTHER + "」。");
                    return result;
                }
                for (Household h : others) {
                    householdMapper.updateRelationByIdCard(h.getIdCard().trim(), RELATION_OTHER);
                }
            }
        }

        int rows = householdMapper.updateRelationByIdCard(card, rel);
        if (rows <= 0) { result.put("success", false); result.put("message", "未找到该居民记录"); return result; }

        result.put("success", true);
        result.put("relation", rel);
        result.put("message", (newIsHead && force) ? "已设为户主，原户主关系改为「" + RELATION_OTHER + "\""
                                                   : "与户主关系已更新为：" + rel);
        return result;
    }

    /**
     * 批量回填「户主姓名」到 Household.headName（仅展示字段，不入库）。
     * 一次 IN 查询取回本页全部户号的户主，避免 N+1；失败绝不影响主列表。
     *
     * @param list 已完成分页的记录（通常就是当前页 20/50/100 条）
     */
    public void fillHeadName(List<Household> list) {
        if (list == null || list.isEmpty()) return;

        Set<String> nos = new LinkedHashSet<>();
        for (Household h : list) {
            String no = h.getHouseholdNo();
            if (no != null && !no.trim().isEmpty()) nos.add(no.trim());
        }
        if (nos.isEmpty()) return;

        Map<String, String> headMap = new HashMap<>();
        try {
            List<Household> heads = householdMapper.findHeadMembersByNos(
                    new ArrayList<>(nos), HEAD_RELATION_KEYS);
            if (heads != null) {
                for (Household head : heads) {
                    String no = head.getHouseholdNo();
                    if (no == null) continue;
                    // 一户存在多条"户主"脏数据时取第一条，保证展示稳定
                    if (!headMap.containsKey(no.trim())) headMap.put(no.trim(), head.getName());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            return;
        }

        for (Household h : list) {
            String no = h.getHouseholdNo();
            if (no == null || no.trim().isEmpty()) continue;
            h.setHeadName(headMap.get(no.trim()));
        }
    }

    /** 一次 IN 查询把 dibao_category / dibao_status 回填到 Household，不参与写入 */
    private void enrichDibaoInfo(List<Household> list) {
        if (list == null || list.isEmpty()) return;
        List<String> ids = new ArrayList<>();
        for (Household h : list) {
            String id = h.getIdCard();
            if (id != null && !id.isEmpty()) ids.add(id);
        }
        if (ids.isEmpty()) return;
        Map<String, Map<String, Object>> byId = new HashMap<>();
        try {
            List<Map<String, Object>> rows = dibaoInfoMapper.findCategoryStatusByIdCards(ids);
            if (rows != null) {
                for (Map<String, Object> r : rows) {
                    Object k = r.get("idCard");
                    if (k != null) byId.put(k.toString(), r);
                }
            }
        } catch (Exception ignore) { return; }   // 反推失败绝不影响主查询
        for (Household h : list) {
            if (h.getIdCard() == null) continue;
            Map<String, Object> r = byId.get(h.getIdCard());
            if (r == null) continue;
            Object c = r.get("dibaoCategory"); if (c != null) h.setDibaoCategory(c.toString());
            Object s = r.get("dibaoStatus");   if (s != null) h.setDibaoStatus(s.toString());
        }
    }

    /**
     * 从 Excel 文件导入数据 —— 兼容旧签名（等价 mode="skip"）
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        return importFromExcel(file, false);
    }

    /**
     * 从 Excel 文件导入数据
     *
     * @param file            Excel 文件
     * @param updateExisting  true=更新模式（身份证已存在则覆盖非空字段）；false=新增模式（已存在则跳过）
     * @return 统计：total / inserted / updated / skipped / failed
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file, boolean updateExisting) throws IOException {
        List<Household> households = parseExcel(file);
        int inserted = 0, updated = 0, skipped = 0, failed = 0;
        int updatedFields = 0;   // ★ 累计被覆盖的非空字段个数（不含 id / idCard）

        for (Household h : households) {
            String idCard = h.getIdCard();
            if (idCard == null || idCard.trim().isEmpty()) { skipped++; continue; }
            try {
                Household exists = householdMapper.findByIdCard(idCard.trim());
                if (exists == null) {
                    householdMapper.insert(h);
                    inserted++;
                } else if (updateExisting) {
                    h.setId(exists.getId());
                    // ★ 先统计"Excel 里有多少非空字段"
                    int nonBlank = countNonBlankFields(h);
                    nullifyBlank(h);
                    boolean anyRoleSet = h.getIsDibao() != null || h.getIsDibian() != null
                            || h.getIsTekun() != null || h.getIsZhongcan() != null
                            || h.getIsTuiyiren() != null || h.getIsDangyuan() != null
                            || h.getIsTuopinhu() != null || h.getIsJiancehu() != null
                            || h.getIsGaoling() != null || h.getIsYanglao() != null
                            || h.getIsHuli() != null || h.getIsShenghuo() != null;
                    if (!anyRoleSet) h.setRoles(null);

                    if (nonBlank == 0) {
                        // 完全没字段可覆盖 → 计入 skipped 而不是 updated，更贴近用户直觉
                        skipped++;
                        continue;
                    }
                    householdMapper.update(h);
                    updated++;
                    updatedFields += nonBlank;
                } else {
                    skipped++;
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                failed++;
            }
        }

        Map<String, Object> stat = new HashMap<>();
        stat.put("inserted", inserted);
        stat.put("updated",  updated);
        stat.put("skipped",  skipped);
        stat.put("failed",   failed);
        stat.put("total",    households.size());
        stat.put("updatedFields", updatedFields);   // ★ 新增
        return stat;
    }

    /** 统计 Excel 行内非空的"可更新字段"数量（不含 id / idCard） */
    private int countNonBlankFields(Household h) {
        int n = 0;
        if (isNotBlank(h.getHouseholdNo())) n++;
        if (isNotBlank(h.getName()))        n++;
        if (isNotBlank(h.getRelation()))    n++;
        if (isNotBlank(h.getGender()))      n++;
        if (isNotBlank(h.getGroup()))       n++;
        if (isNotBlank(h.getRegion()))      n++;
        if (isNotBlank(h.getTown()))        n++;
        if (isNotBlank(h.getDetail()))      n++;
        if (isNotBlank(h.getPhone()))       n++;
        if (isNotBlank(h.getStatus()))      n++;
        if (isNotBlank(h.getRemark()))      n++;
        if (isNotBlank(h.getInsuranceType())) n++;
        if (h.getAge() != null)             n++;
        if (h.getDeathDate() != null)       n++;
        // 12 个 is_xxx 里任何 1 视为 1 个可更新字段
        Integer[] flags = { h.getIsDibao(), h.getIsDibian(), h.getIsTekun(), h.getIsZhongcan(),
                            h.getIsTuiyiren(), h.getIsDangyuan(), h.getIsTuopinhu(), h.getIsJiancehu(),
                            h.getIsGaoling(), h.getIsYanglao(), h.getIsHuli(), h.getIsShenghuo() };
        for (Integer f : flags) { if (f != null && (f == 0 || f == 1)) { n++; break; } }
        if (isNotBlank(h.getRoles()))       n++;
        return n;
    }
    private static boolean isNotBlank(String s) { return s != null && !s.trim().isEmpty(); }

    /** 把 Household 里的空字符串字段一律改为 null（配合 mapper <if test="x != null"> 语义："没提供"=不动） */
    private void nullifyBlank(Household h) {
        if (h.getHouseholdNo() != null && h.getHouseholdNo().trim().isEmpty()) h.setHouseholdNo(null);
        if (h.getName()        != null && h.getName().trim().isEmpty())        h.setName(null);
        if (h.getRelation()    != null && h.getRelation().trim().isEmpty())    h.setRelation(null);
        if (h.getGender()      != null && h.getGender().trim().isEmpty())      h.setGender(null);
        if (h.getGroup()       != null && h.getGroup().trim().isEmpty())       h.setGroup(null);
        if (h.getRegion()      != null && h.getRegion().trim().isEmpty())      h.setRegion(null);
        if (h.getTown()        != null && h.getTown().trim().isEmpty())        h.setTown(null);
        if (h.getDetail()      != null && h.getDetail().trim().isEmpty())      h.setDetail(null);
        if (h.getPhone() != null && h.getPhone().trim().isEmpty()) {
            h.setPhone(null);
        } else if (h.getPhone() != null) {
            // 清洗手机号：去掉空格/横杠/括号/+86 等前缀
            String cleaned = h.getPhone().replaceAll("[^0-9]", "");
            if (cleaned.startsWith("86") && cleaned.length() >= 13) cleaned = cleaned.substring(2);
            h.setPhone(cleaned.isEmpty() ? null : cleaned);
        }
        if (h.getIdCard()      != null && h.getIdCard().trim().isEmpty())      h.setIdCard(null);
        if (h.getStatus()      != null && h.getStatus().trim().isEmpty())      h.setStatus(null);
        // 状态标准化：把历史脏值（外嫁/迁出/服刑等自由文本）归到 10 个标准枚举
        if (h.getStatus() != null) {
            String norm = normalizeStatus(h.getStatus());
            if (!norm.equals(h.getStatus().trim())) h.setStatus(norm);
        }
        if (h.getRemark()      != null && h.getRemark().trim().isEmpty())      h.setRemark(null);
        if (h.getInsuranceType()!=null && h.getInsuranceType().trim().isEmpty()) h.setInsuranceType(null);
        if (h.getRoles()       != null && h.getRoles().trim().isEmpty())       h.setRoles(null);
    }

    /**
     * 解析 Excel 文件为住户对象列表
     *
     * @param file Excel 文件
     * @return 住户列表
     * @throws IOException 解析异常
     */
    private List<Household> parseExcel(MultipartFile file) throws IOException {
        List<Household> households = new ArrayList<>();

        // 使用 Apache POI 读取 Excel 文件
        try (org.apache.poi.ss.usermodel.Workbook workbook =
             org.apache.poi.ss.usermodel.WorkbookFactory.create(file.getInputStream())) {

            // 读取第一个工作表
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);

            // 读取表头行（第一行）
            org.apache.poi.ss.usermodel.Row headerRow = sheet.getRow(0);

            if (headerRow == null) {
                return households; // 表头为空，返回空列表
            }

            // 构建表头映射：列名 -> 列索引
            Map<String, Integer> headerMap = new HashMap<>();
            for (int i = 0; i < headerRow.getLastCellNum(); i++) {
                org.apache.poi.ss.usermodel.Cell cell = headerRow.getCell(i);
                if (cell != null) {
                    String headerValue = getCellValueAsString(cell);
                    headerMap.put(headerValue, i);
                }
            }

            // 逐行读取数据（从第二行开始）
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                org.apache.poi.ss.usermodel.Row row = sheet.getRow(i);
                if (row == null) {
                    continue; // 跳过空行
                }

                // 创建住户对象
                Household household = new Household();

                // ========== 读取基础信息 ==========
                household.setHouseholdNo(getCellValue(row, headerMap, "户号"));
                household.setName(getCellValue(row, headerMap, "姓名"));
                household.setRelation(getCellValue(row, headerMap, "关系"));
                household.setGender(getCellValue(row, headerMap, "性别"));

                // 读取年龄（需要类型转换）
                String ageStr = getCellValue(row, headerMap, "年龄");
                if (!ageStr.isEmpty()) {
                    try {
                        household.setAge(Integer.parseInt(ageStr));
                    } catch (NumberFormatException e) {
                        household.setAge(0); // 转换失败，设置为0
                    }
                }

                household.setGroup(getCellValue(row, headerMap, "组别"));

                // ========== 读取住址（结构化三列） ==========
                household.setRegion(getCellValue(row, headerMap, "省市县"));
                household.setTown(getCellValue(row, headerMap, "乡镇街道"));
                household.setDetail(getCellValue(row, headerMap, "详细地址"));

                // ========== 读取联系信息 ==========
                household.setPhone(getCellValue(row, headerMap, "手机号码"));
                household.setIdCard(getCellValue(row, headerMap, "身份证"));

                // ========== 读取状态信息 ==========
                household.setStatus(getCellValue(row, headerMap, "状态"));
                household.setRemark(getCellValue(row, headerMap, "备注"));

                // ★ 死亡日期：直接委托公共工具
                Integer ddIdx = headerMap.get("死亡日期");
                if (ddIdx != null) {
                    household.setDeathDate(ExcelDateUtil.fromCell(row.getCell(ddIdx), "行" + (i + 1) + "/死亡日期"));
                }

                household.setInsuranceType(getCellValue(row, headerMap, "参保类型"));

                // ========== 读取角色标识（12个布尔字段） ==========
                household.setIsDibao(getRoleValue(row, headerMap, "低保"));
                household.setIsDibian(getRoleValue(row, headerMap, "低边"));
                household.setIsTekun(getRoleValue(row, headerMap, "特困"));
                household.setIsZhongcan(getRoleValue(row, headerMap, "重残"));
                household.setIsTuiyiren(getRoleValue(row, headerMap, "退役军人"));
                household.setIsDangyuan(getRoleValue(row, headerMap, "党员"));
                household.setIsTuopinhu(getRoleValue(row, headerMap, "脱贫户"));
                household.setIsJiancehu(getRoleValue(row, headerMap, "监测户"));
                household.setIsGaoling(getRoleValue(row, headerMap, "高龄补贴"));
                household.setIsYanglao(getRoleValue(row, headerMap, "养老待遇"));
                household.setIsHuli(getRoleValue(row, headerMap, "护理补贴"));
                household.setIsShenghuo(getRoleValue(row, headerMap, "生活补贴"));

                // ========== 生成角色标签字符串（用于快速显示） ==========
                List<String> roles = new ArrayList<>();
                if (household.getIsDibao() == 1) roles.add("低保");
                if (household.getIsDibian() == 1) roles.add("低边");
                if (household.getIsTekun() == 1) roles.add("特困");
                if (household.getIsZhongcan() == 1) roles.add("重残");
                if (household.getIsTuiyiren() == 1) roles.add("退役军人");
                if (household.getIsDangyuan() == 1) roles.add("党员");
                if (household.getIsTuopinhu() == 1) roles.add("脱贫户");
                if (household.getIsJiancehu() == 1) roles.add("监测户");
                if (household.getIsGaoling() == 1) roles.add("高龄补贴");
                if (household.getIsYanglao() == 1) roles.add("养老待遇");
                if (household.getIsHuli() == 1) roles.add("护理补贴");
                if (household.getIsShenghuo() == 1) roles.add("生活补贴");

                household.setRoles(String.join(",", roles));

                // 添加到列表
                households.add(household);
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }

        return households;
    }

    /**
     * 获取单元格值
     *
     * @param row 行对象
     * @param headerMap 表头映射
     * @param columnName 列名
     * @return 单元格值（字符串）
     */
    private String getCellValue(org.apache.poi.ss.usermodel.Row row,
                                Map<String, Integer> headerMap,
                                String columnName) {
        // 获取列索引
        Integer index = headerMap.get(columnName);
        if (index == null) {
            return ""; // 列不存在
        }

        // 获取单元格
        org.apache.poi.ss.usermodel.Cell cell = row.getCell(index);
        if (cell == null) {
            return ""; // 单元格为空
        }

        // 返回单元格值
        return getCellValueAsString(cell);
    }

    /**
     * 将单元格值转换为字符串
     * 支持多种数据类型：字符串、数字、布尔值、日期、公式
     *
     * @param cell 单元格对象
     * @return 字符串值
     */
    private String getCellValueAsString(org.apache.poi.ss.usermodel.Cell cell) {
        if (cell == null) {
            return "";
        }

        // 根据单元格类型处理
        switch (cell.getCellType()) {
            case STRING:
                // 字符串类型
                return cell.getStringCellValue().trim();

            case NUMERIC:
                // 数值类型
                if (org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
                    // 日期格式
                    return cell.getDateCellValue().toString();
                } else {
                    // 数字格式
                    double numericValue = cell.getNumericCellValue();
                    // 如果是整数，去掉小数点
                    if (numericValue == Math.floor(numericValue)) {
                        return String.valueOf((long) numericValue);
                    }
                    return String.valueOf(numericValue);
                }

            case BOOLEAN:
                // 布尔类型
                return String.valueOf(cell.getBooleanCellValue());

            case FORMULA:
                // 公式类型，尝试获取计算结果
                try {
                    return cell.getStringCellValue();
                } catch (Exception e) {
                    try {
                        return String.valueOf(cell.getNumericCellValue());
                    } catch (Exception e2) {
                        return "";
                    }
                }

            default:
                return "";
        }
    }

    /**
     * 获取角色值（0或1）
     *
     * @param row 行对象
     * @param headerMap 表头映射
     * @param columnName 列名（角色名称）
     * @return 0-否，1-是
     */
    private Integer getRoleValue(org.apache.poi.ss.usermodel.Row row,
                               Map<String, Integer> headerMap,
                               String columnName) {
        String value = getCellValue(row, headerMap, columnName);
        return isYesValue(value) ? 1 : 0;
    }

    /**
     * 判断单元格的值是否为肯定回答
     *
     * @param value 单元格值
     * @return true-是肯定回答，false-不是肯定回答
     */
    private boolean isYesValue(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }

        // 转为小写比较
        String lowerValue = value.toLowerCase();

        // 支持的肯定回答格式
        return Arrays.asList("是", "1", "√", "yes", "true", "y").contains(lowerValue);
    }

    /**
     * 新增单条住户记录
     * 1) 身份证号必填；已存在则拒绝，避免同一人重复录入
     * 2) 若前端未显式传入 roles，会根据 12 个 is_xxx 布尔字段自动拼装角色标签字符串
     *
     * @param household 住户对象
     * @return 影响行数
     */
    public int insert(Household household) {
        if (household == null) {
            throw new IllegalArgumentException("住户信息不能为空");
        }
        String idCard = household.getIdCard();
        if (idCard == null || idCard.trim().isEmpty()) {
            throw new IllegalArgumentException("身份证号为必填项");
        }
        Household exists = householdMapper.findByIdCard(idCard.trim());
        if (exists != null) {
            throw new IllegalArgumentException("该身份证号已存在：" + exists.getName());
        }
        if (household.getRoles() == null || household.getRoles().isEmpty()) {
            household.setRoles(buildRolesFromFlags(household));
        }
        return householdMapper.insert(household);
    }

    /** 身份证唯一性预检（前端失焦即时校验用）；excludeId 为编辑记录主键，命中自身不算重复 */
    public boolean existsIdCard(String idCard, Long excludeId) {
        if (idCard == null || idCard.trim().isEmpty()) return false;
        Household h = householdMapper.findByIdCard(idCard.trim());
        return h != null && (excludeId == null || !excludeId.equals(h.getId()));
    }

    /** 依据角色布尔字段拼装角色标签字符串（逗号分隔） */
    private String buildRolesFromFlags(Household h) {
        List<String> roles = new ArrayList<>();
        if (isYes(h.getIsDibao())) roles.add("低保");
        if (isYes(h.getIsDibian())) roles.add("低边");
        if (isYes(h.getIsTekun())) roles.add("特困");
        if (isYes(h.getIsZhongcan())) roles.add("重残");
        if (isYes(h.getIsTuiyiren())) roles.add("退役军人");
        if (isYes(h.getIsDangyuan())) roles.add("党员");
        if (isYes(h.getIsTuopinhu())) roles.add("脱贫户");
        if (isYes(h.getIsJiancehu())) roles.add("监测户");
        if (isYes(h.getIsGaoling())) roles.add("高龄补贴");
        if (isYes(h.getIsYanglao())) roles.add("养老待遇");
        if (isYes(h.getIsHuli())) roles.add("护理补贴");
        if (isYes(h.getIsShenghuo())) roles.add("生活补贴");
        if (isYes(h.getIsGuer())) roles.add("孤儿");
        if (isYes(h.getIsWfry())) roles.add("事实无人抚养");
        if (isYes(h.getIsCollege())) roles.add("大学生");
        if (isYes(h.getIsEmployed())) roles.add("已就业");
        return String.join(",", roles);
    }

    private boolean isYes(Integer flag) {
        return flag != null && flag == 1;
    }

    /**
     * 获取所有组别（去重并排序）
     *
     * @return 组别列表
     */
    public List<String> getAllGroups() {
        List<Household> all = householdMapper.findAll();

        // 使用 Set 去重
        Set<String> groups = new HashSet<>();
        for (Household h : all) {
            if (h.getGroup() != null && !h.getGroup().isEmpty()) {
                groups.add(h.getGroup());
            }
        }

        // 转为列表并排序
        List<String> result = new ArrayList<>(groups);
        Collections.sort(result);

        return result;
    }

    /**
     * 获取所有身份类型（固定的角色清单，与前端 ALL_ROLES 对齐）
     *
     * @return 身份列表
     */
    public List<String> getAllRoles() {
        List<String> roles = new ArrayList<>();
        roles.add("低保");
        roles.add("低边");
        roles.add("特困");
        roles.add("重残");
        roles.add("退役军人");
        roles.add("党员");
        roles.add("脱贫户");
        roles.add("监测户");
        roles.add("高龄补贴");
        roles.add("养老待遇");
        roles.add("护理补贴");
        roles.add("生活补贴");
        roles.add("孤儿");
        roles.add("事实无人抚养");
        roles.add("大学生");
        roles.add("已就业");
        return roles;
    }

    /** 系统内置的规范状态：保证下拉里始终能选到，即便当前库里一条没有 */
    private static final java.util.List<String> DEFAULT_STATUSES =
            java.util.Arrays.asList(
                    "正常",        // 在户在住，绝大多数在册常住
                    "嫁入未迁",    // 外村人嫁入/入赘/投靠 → 户口在原籍，人在本村（新增村民）
                    "回流本村",    // 原本村人 → 户口已迁出 → 现在又回本村居住（老村民回流）
                    "外嫁",        // 本村女嫁出 → 人在外地（户口可能还在也可能已迁）
                    "迁出",        // 户口+人 都迁走了，完全不在本村
                    "服役",        // 现役军人
                    "服刑",        // 服刑/在押
                    "死亡",        // 已去世
                    "注销",        // 户口注销
                    "空挂户",      // 户口挂在本村但人不在
                    "户口异常"     // 黑户/重复/冻结等
            );

    /**
     * 居民状态标准化清洗器：把历史遗留的各种自由文本归一到 11 个标准枚举值。
     *
     * 匹配优先级（前面的先匹配）：
     *   死亡 → 服刑 → 服役 → 外嫁 → 嫁入未迁 → 回流本村 → 迁出 → 注销/空挂/异常 → 正常 → 兜底正常
     *
     * ⚠️ 顺序关键：「嫁入未迁」必须在「回流本村」之前，「回流本村」必须在「迁出」之前。
     *   比如操作员写"户口迁出后回村住"，应该归到回流本村而不是迁出。
     */
    public static String normalizeStatus(String raw) {
        if (raw == null) return "正常";
        String s = raw.trim();
        if (s.isEmpty()) return "正常";

        // 1. 死亡（最高优先，避免"已死亡注销"被注销匹配）
        if (containsAny(s, "死亡", "去世", "身故", "离世", "已故", "死亡注销")) return "死亡";
        // 2. 服刑
        if (containsAny(s, "服刑", "在押", "监狱", "坐牢", "羁押", "看守所")) return "服刑";
        // 3. 服役
        if (containsAny(s, "服役", "当兵", "现役", "退伍军人", "退伍")) return "服役";
        // 4. 外嫁（本村女嫁出去，人不在本村了）
        if (containsAny(s, "外嫁", "嫁外地", "出嫁", "嫁出去", "外嫁女", "结婚迁出")) return "外嫁";

        // 5. 嫁入未迁 ★（外村人进本村，户口还在原籍 —— 必须在「回流本村」和「迁出」之前！）
        if (containsAny(s,
                "嫁入", "入赘", "娶进来", "娶进来的",
                "外地媳妇", "外来媳妇", "外地嫁来", "外村嫁来",
                "随迁未迁", "随迁没迁",
                "户口没迁", "户口未迁", "户口不迁", "未迁入",
                "投靠", "挂在亲戚",
                "外地户口", "非本村户口", "户口不在本村")) return "嫁入未迁";

        // 6. 回流本村 ★（原本村人，户口迁走过，现在又回村住 —— 必须在「迁出」之前！）
        if (containsAny(s,
                "回流", "回村住", "回本村住", "回迁", "回村定居",
                "户口迁出又回", "户口迁走又回来", "户口迁出后回",
                "原村民", "原住户", "本村人户口在外",
                "人在本村户口在外")) return "回流本村";

        // 7. 迁出（户口+人 都不在本村了）
        if (containsAny(s, "迁出", "户口迁", "户籍迁", "迁走", "迁移", "转户口")) return "迁出";
        // 8. 注销
        if (containsAny(s, "注销", "已注销", "销户")) return "注销";
        // 9. 空挂户
        if (containsAny(s, "空挂", "空户", "挂户")) return "空挂户";
        // 10. 户口异常
        if (containsAny(s, "异常", "黑户", "无户口", "重复户口", "冻结")) return "户口异常";
        // 11. 正常类
        if (containsAny(s, "正常", "在家", "常住", "在住", "居住", "现住", "定居", "在册")) return "正常";
        // 兜底
        return "正常";
    }

    private static boolean containsAny(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    public List<String> getAllStatuses() {
        Set<String> statuses = new HashSet<>(DEFAULT_STATUSES);
        List<Household> all = householdMapper.findAll();
        for (Household h : all) {
            if (h.getStatus() != null && !h.getStatus().isEmpty()) {
                statuses.add(h.getStatus());
            }
        }
        List<String> result = new ArrayList<>(statuses);
        Collections.sort(result);
        return result;
    }

    /** DB 真分页：exact=按人分页；household=按命中“户”分页再取整户成员（仅当有 keyword 时） */
    public Map<String, Object> paged(String keyword, String group, String role, String status,
                                     String ins, String mode, int page, int size) {
        boolean householdMode = "household".equals(mode)
                && keyword != null && !keyword.trim().isEmpty();
        int offset = Math.max(0, (page - 1) * size);
        Map<String, Object> r = new HashMap<>();
        if (householdMode) {
            long total = householdMapper.countMatchedHouseholds(keyword, group, role, status, ins);
            // 医保条件只用于圈定“哪些户命中”，取整户成员时不再二次过滤（同户查询=看全家）
            List<String> nos = householdMapper.listHouseholdNoPage(keyword, group, role, status, ins, offset, size);
            List<Household> data = nos.isEmpty() ? new ArrayList<>() : householdMapper.findByHouseholdNos(nos);
            r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
            r.put("totalPages", (int) Math.ceil((double) total / size));
            r.put("summary", householdMapper.summaryForHouseholds(keyword, group, role, status, ins));
        } else {
            long total = householdMapper.countByConditions(keyword, group, role, status, ins);
            List<Household> data = householdMapper.findPage(keyword, group, role, status, ins, offset, size);
            r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
            r.put("totalPages", (int) Math.ceil((double) total / size));
            r.put("summary", householdMapper.summaryByConditions(keyword, group, role, status, ins));
        }
        return r;
    }
}