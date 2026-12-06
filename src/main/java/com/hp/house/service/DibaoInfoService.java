// 文件: src/main/java/com/hp/house/service/DibaoInfoService.java
package com.hp.house.service;

import com.hp.house.entity.DibaoInfo;
import com.hp.house.mapper.DibaoInfoMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 低保业务层。
 * 归类规则：dibaoHeadIdCard 相同即同一保障户；该键为空时视为「本人任户主」，自成一户。
 * 户级字段只允许写在户主行；成员行一律置 NULL，由查询自连接从户主行带出，统计因此天然按户去重。
 */
@Service
public class DibaoInfoService {

    @Autowired
    private DibaoInfoMapper dibaoInfoMapper;

    @Autowired
    private com.hp.house.mapper.HouseholdMapper householdMapper;

    @Autowired
    private RoleSyncService roleSyncService;   // 统一死亡断言入口（同包，无需 import）

    /**
     * 低保 active 唯一口径：只有 status="正常" 才算在册/在保/在发，
     * 审核中、停保、暂停、不符合条件、注销、终止等一律 inactive。
     * 与全链路（SQL 统计层、前端展示层、其他 Service）完全对齐。
     */
    private boolean isDibaoActive(String status) {
        return status != null && "正常".equals(status.trim());
    }

    /**
     * 单人低保 → household 标签反推同步；返回本次的实际变更（无变化返回 null）。
     * diff 结构：{ idCard, name, from, to, action }  action ∈ 挂标/摘标/变更
     */
    @Transactional
    public Map<String, Object> syncDibaoToHousehold(String idCard) {
        if (idCard == null || idCard.isEmpty()) return null;
        com.hp.house.entity.Household h = householdMapper.findByIdCard(idCard);
        if (h == null) return null;   // 居民表里查不到人：静默跳过，不产生 diff
        DibaoInfo d = dibaoInfoMapper.findByIdCard(idCard);
        boolean onDibao = false, onDibian = false;
        if (d != null) {
            boolean active = isDibaoActive(d.getDibaoStatus());
            if (active && d.getDibaoCategory() != null) {
                String cat = d.getDibaoCategory();
                if (cat.contains("边缘")) onDibian = true;
                else if (cat.contains("整户") || cat.contains("单人")) onDibao = true;
            }
        }
        String oldBit = extractDibaoBit(h.getRoles());
        String newBit = onDibao ? "低保" : (onDibian ? "低边" : "");
        boolean sameFlags = (h.getIsDibao() == null ? 0 : h.getIsDibao()) == (onDibao ? 1 : 0)
                         && (h.getIsDibian() == null ? 0 : h.getIsDibian()) == (onDibian ? 1 : 0);
        if (oldBit.equals(newBit) && sameFlags) return null;   // 完全一致，不写不报

        java.util.List<String> roles = new java.util.ArrayList<>();
        for (String r : (h.getRoles() == null ? "" : h.getRoles()).split(",")) {
            String t = r.trim();
            if (t.isEmpty()) continue;
            if ("低保".equals(t) || "低边".equals(t) || "底边".equals(t)) continue;
            roles.add(t);
        }
        if (onDibao) roles.add("低保");
        if (onDibian) roles.add("低边");
        com.hp.house.entity.Household patch = new com.hp.house.entity.Household();
        patch.setId(h.getId());
        patch.setIsDibao(onDibao ? 1 : 0);
        patch.setIsDibian(onDibian ? 1 : 0);
        patch.setRoles(String.join(",", roles));
        householdMapper.update(patch);

        Map<String, Object> diff = new java.util.LinkedHashMap<>();
        diff.put("idCard", idCard);
        diff.put("name", h.getName() == null ? "" : h.getName());
        diff.put("from", oldBit.isEmpty() ? "（无）" : oldBit);
        diff.put("to",   newBit.isEmpty() ? "（无）" : newBit);
        diff.put("action", oldBit.isEmpty() ? "挂标" : (newBit.isEmpty() ? "摘标" : "变更"));
        return diff;
    }

    /** 从 roles 字符串里抽出「低保位」现状（低保 / 低边 / 空） */
    private String extractDibaoBit(String rolesStr) {
        if (rolesStr == null) return "";
        for (String r : rolesStr.split(",")) {
            String t = r.trim();
            if ("低保".equals(t)) return "低保";
            if ("低边".equals(t) || "底边".equals(t)) return "低边";
        }
        return "";
    }

    /** 批量：只返回真正发生变化的 diff */
    @Transactional
    public java.util.List<Map<String, Object>> syncDibaoToHouseholdBatch(java.util.List<String> idCards) {
        java.util.List<Map<String, Object>> diffs = new java.util.ArrayList<>();
        if (idCards == null || idCards.isEmpty()) return diffs;
        for (String id : new java.util.LinkedHashSet<>(idCards)) {
            Map<String, Object> d = syncDibaoToHousehold(id);
            if (d != null) diffs.add(d);
        }
        return diffs;
    }

    /** 全量对账：扫 dibao_info 全表 + household 里的低保孤儿 */
    @Transactional
    public java.util.List<Map<String, Object>> recalcAllRoles() {
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        for (DibaoInfo d : dibaoInfoMapper.findAll()) {
            if (d.getIdCard() != null && !d.getIdCard().isEmpty()) ids.add(d.getIdCard());
        }
        for (com.hp.house.entity.Household h : householdMapper.findAll()) {
            String role = h.getRoles() == null ? "" : h.getRoles();
            String card = h.getIdCard();
            if (card != null && !card.isEmpty() && !ids.contains(card)
                    && (role.contains("低保") || role.contains("低边") || role.contains("底边"))) {
                ids.add(card);
            }
        }
        return syncDibaoToHouseholdBatch(new java.util.ArrayList<>(ids));
    }

    public DibaoInfo findByIdCard(String idCard) {
        return dibaoInfoMapper.findByIdCard(idCard);
    }

    public List<DibaoInfo> findAll() {
        return dibaoInfoMapper.findAll();
    }

    /** 按户分页查询，附带全量汇总（不受分页影响） */
    public Map<String, Object> listPaged(String keyword, String type, String category, String status,
                                         String group, Boolean onlyFunded, int page, int size) {
        int total = dibaoInfoMapper.countHeads(keyword, type, category, status, group, onlyFunded);
        int offset = Math.max(0, (page - 1) * size);
        List<String> heads = dibaoInfoMapper.listHeadKeys(keyword, type, category, status, group, onlyFunded, offset, size);
        List<DibaoInfo> data = heads.isEmpty() ? new ArrayList<>() : dibaoInfoMapper.findByHeads(heads, onlyFunded);

        Map<String, Object> result = new HashMap<>();
        result.put("data", data);
        result.put("total", total);
        result.put("page", page);
        result.put("size", size);
        result.put("totalPages", (int) Math.ceil((double) total / size));
        result.put("summary", dibaoInfoMapper.summary(keyword, type, category, status, group, onlyFunded));
        return result;
    }

    /** 导出用：按户排序返回全部命中结果（不分页），复用按户两段式，户级列由 SQL 自连接带出 */
    public List<DibaoInfo> searchAll(String keyword, String type, String category, String status, String group, Boolean onlyFunded) {
        int total = dibaoInfoMapper.countHeads(keyword, type, category, status, group, onlyFunded);
        if (total == 0) {
            return new ArrayList<>();
        }
        List<String> heads = dibaoInfoMapper.listHeadKeys(keyword, type, category, status, group, onlyFunded, 0, total);
        return heads.isEmpty() ? new ArrayList<>() : dibaoInfoMapper.findByHeads(heads, onlyFunded);
    }

    @Transactional
    public int insert(DibaoInfo dibaoInfo) {
        return doInsert(dibaoInfo);
    }

    @Transactional
    public int update(DibaoInfo dibaoInfo) {
        return doUpdate(dibaoInfo);
    }

    private int doInsert(DibaoInfo dibaoInfo) {
        if (isBlank(dibaoInfo.getIdCard())) {
            throw new IllegalArgumentException("身份证号不能为空");
        }
        String idCard = dibaoInfo.getIdCard().trim();
        dibaoInfo.setIdCard(idCard);
        roleSyncService.assertNotDead(idCard, "低保");   // 死亡断言必须在判重之前：死者先看到死，别先看到「已登记」

        // 一人一档：uk_id_card 唯一约束的业务化提示，避免直接把 SQLIntegrityConstraintViolation 抛到页面
        DibaoInfo exist = dibaoInfoMapper.findByIdCard(idCard);
        if (exist != null) {
            String head = isBlank(exist.getDibaoHeadIdCard()) ? idCard : exist.getDibaoHeadIdCard();
            boolean selfHead = idCard.equals(head);
            throw new IllegalArgumentException("该身份证号已登记低保（所属保障户主：" + head
                    + (selfHead ? "，本人即户主）" : "）") + "，请改用「✏️ 编辑」调整所属保障户，不要重复新增");
        }

        dibaoInfo.setDibaoHeadIdCard(resolveHead(dibaoInfo.getDibaoHeadIdCard(), idCard));

        if (!idCard.equals(dibaoInfo.getDibaoHeadIdCard())) {
            requireHeadRow(dibaoInfo.getDibaoHeadIdCard());
            clearHouseholdColumns(dibaoInfo);
        } else {
        }
        // 纯人员级：户主行与成员行都默认「正常」，不再依赖户主行回落
        dibaoInfo.setDibaoStatus(defaultIfBlank(dibaoInfo.getDibaoStatus(), "正常"));
        syncAnnual(dibaoInfo);
        int r = dibaoInfoMapper.insert(dibaoInfo);
        if (r > 0) { syncDibaoToHousehold(dibaoInfo.getIdCard()); }   // 新增低保 → 刷 household 标签
        return r;
    }

    private int doUpdate(DibaoInfo dibaoInfo) {
        String idCard = dibaoInfo.getIdCard();
        if (isBlank(idCard)) {
            throw new IllegalArgumentException("身份证号不能为空");
        }
        DibaoInfo db = dibaoInfoMapper.findByIdCard(idCard);
        if (db == null) {
            return 0;
        }

        String dbHeadRaw = db.getDibaoHeadIdCard();
        boolean unclassified = isBlank(dbHeadRaw);
        String currentHead = unclassified ? null : dbHeadRaw.trim();
        boolean selfAsHead = idCard.equals(currentHead);          // 库里视自己为户主（可能是真户主，也可能是历史固化出的伪户主）

        String submitted = dibaoInfo.getDibaoHeadIdCard();
        String want = isBlank(submitted) ? null : submitted.trim();
        if (want != null && want.length() != 18) {
            throw new IllegalArgumentException("保障户主身份证必须为18位：" + want);
        }

        String newHead;
        if (want == null || want.equals(currentHead)) {
            newHead = null;                    // 未填 / 与库里一致：不动归类键，其他字段照常更新
        } else if (want.equals(idCard)) {
            newHead = idCard;                  // 明确要求自成一户（含把「未归类」的人立为户主）
        } else if (selfAsHead) {
            // 他现在是本户唯一的户主行：孤户可以直接降级为成员；多人户必须先交接户主
            List<String> mine = dibaoInfoMapper.listMemberIdCards(idCard);
            if (mine.size() > 1) {
                throw new IllegalArgumentException("「" + idCard + "」是本保障户的户主，户内共 " + mine.size()
                        + " 人。请先点「👤 换户主」把户主交给其他成员，再把他挂到目标户；"
                        + "否则原户的户级信息（类别/身份/日期/账户/责任人）会失去载体。");
            }
            newHead = want;
        } else {
            newHead = want;                    // 成员、或未归类：正常改挂到目标户
        }

        dibaoInfo.setDibaoHeadIdCard(newHead);

        if (newHead != null && !idCard.equals(newHead)) {
            requireHeadRow(newHead);           // 目标户必须已有户主行
            clearHouseholdColumns(dibaoInfo);  // 动态 SET 跳过 null：成员行不会误写户级字段，也不会清掉个人金额
        }
        syncAnnual(dibaoInfo);
        int r = dibaoInfoMapper.update(dibaoInfo);
        if (r != 0) { syncDibaoToHousehold(dibaoInfo.getIdCard()); }  // 编辑（含身份/状态变更）→ 刷标签
        return r;
    }

    /**
     * 年保障金 = 月保障金 × 12，由后端统一保证，不接受前端/Excel 的口径。
     * 月金额为 null 表示本次不改动金额（动态 SQL 跳过），此时年金额也原样保留，避免误清零。
     */
    private void syncAnnual(DibaoInfo d) {
        BigDecimal monthly = d.getMonthlyAmount();
        if (monthly != null) {
            d.setAnnualAmount(monthly.multiply(BigDecimal.valueOf(12)));
        } else {
            d.setAnnualAmount(null);  // 金额清空（边缘户）时年金额同步清零
        }
    }

    /**
     * 变更保障户主：整组改归类键 + 把户级信息搬运到新户主行。
     * 两步必须同事务，缺一都会导致整户户级信息丢失。
     */
    @Transactional
    public int changeHead(String oldHead, String newHead) {
        if (isBlank(oldHead) || isBlank(newHead)) {
            return 0;
        }
        oldHead = oldHead.trim();
        newHead = newHead.trim();
        if (oldHead.equals(newHead)) {
            return 0;
        }

        DibaoInfo currentHeadRow = dibaoInfoMapper.findHeadRow(oldHead);
        if (currentHeadRow == null) {
            throw new IllegalArgumentException("当前保障户没有户主行，请先校正户主归类");
        }
        DibaoInfo target = dibaoInfoMapper.findByIdCard(newHead);
        if (target == null) {
            throw new IllegalArgumentException("新户主「" + newHead + "」尚未登记低保信息");
        }
        if (!oldHead.equals(resolveHead(target.getDibaoHeadIdCard(), target.getIdCard()))) {
            throw new IllegalArgumentException("新户主必须与当前保障户属于同一户");
        }

        dibaoInfoMapper.updateHeadKey(oldHead, newHead);

        DibaoInfo promote = new DibaoInfo();
        promote.setIdCard(newHead);
        promote.setDibaoHeadIdCard(newHead);
        copyHouseholdColumns(currentHeadRow, promote);
        dibaoInfoMapper.update(promote);
        syncDibaoToHousehold(oldHead);          // 新旧户主都刷一次（虽然 category 各自不变，兜底）
        syncDibaoToHousehold(newHead);
        return 1;
    }

    /** 删除户主行时，自动把户主转给同户剩余最早一条，并交接户级信息 */
    @Transactional
    public int deleteByIdCard(String idCard) {
        DibaoInfo db = dibaoInfoMapper.findByIdCard(idCard);
        if (db == null) {
            return 0;
        }
        String head = resolveHead(db.getDibaoHeadIdCard(), db.getIdCard());
        boolean wasHead = idCard.equals(head);

        int result = dibaoInfoMapper.deleteByIdCard(idCard);
        if (result > 0 && wasHead) {
            List<String> rest = dibaoInfoMapper.listMemberIdCards(head);
            if (!rest.isEmpty()) {
                String next = rest.get(0);
                dibaoInfoMapper.updateHeadKey(head, next);
                DibaoInfo promote = new DibaoInfo();
                promote.setIdCard(next);
                promote.setDibaoHeadIdCard(next);
                copyHouseholdColumns(db, promote);
                dibaoInfoMapper.update(promote);
                syncDibaoToHousehold(next);     // 新户主同步
            }
        }
        if (result > 0) { syncDibaoToHousehold(idCard); }   // 本人 dibao 记录已删 → 摘标
        return result;
    }

    private void requireHeadRow(String headIdCard) {
        if (dibaoInfoMapper.findHeadRow(headIdCard) == null) {
            throw new IllegalArgumentException("保障户主「" + headIdCard + "」还没有低保记录，请先录入其本人作为户主");
        }
    }

    /** 归类键为空即本人任户主（自成一户） */
    private String resolveHead(String submittedHead, String idCard) {
        if (isBlank(submittedHead)) {
            return idCard;
        }
        String head = submittedHead.trim();
        if (head.length() != 18) {
            throw new IllegalArgumentException("保障户主身份证必须为18位");
        }
        return head;
    }

    /** 成员行不承载户级信息（保障身份、月/年保障金、停保日期、保障状态属人员级，不能清） */
    private void clearHouseholdColumns(DibaoInfo d) {
        d.setDibaoType(null);
        d.setApprovalDate(null);
        d.setHouseholdSize(null);
        d.setPerCapitaIncome(null);
        d.setBankAccount(null);
        d.setBankName(null);
        d.setPaymentMethod(null);
        d.setManageDept(null);
        d.setWorkerName(null);
        d.setWorkerPhone(null);
        d.setAddress(null);
    }

    /** 户级信息交接（变更户主 / 删除户主行时搬运） */
    private void copyHouseholdColumns(DibaoInfo from, DibaoInfo to) {
        to.setDibaoType(from.getDibaoType());
        to.setApprovalDate(from.getApprovalDate());
        to.setHouseholdSize(from.getHouseholdSize());
        to.setPerCapitaIncome(from.getPerCapitaIncome());
        to.setBankAccount(from.getBankAccount());
        to.setBankName(from.getBankName());
        to.setPaymentMethod(from.getPaymentMethod());
        to.setManageDept(from.getManageDept());
        to.setWorkerName(from.getWorkerName());
        to.setWorkerPhone(from.getWorkerPhone());
        to.setAddress(from.getAddress());
    }

    private String defaultIfBlank(String v, String def) {
        return isBlank(v) ? def : v;
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** 导入列名（与导出/模板完全一致，可按任意顺序，按表头名匹配） */
    private static final String ID_PATTERN = "\\d{15}|\\d{17}[0-9Xx]";

    /**
     * Excel 导入：两遍扫描（先户主行、后成员行），保证成员挂靠时户主行已存在。
     * @param updateExisting true=已存在则覆盖；false=跳过（默认，保护已有户级数据）
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file, boolean updateExisting) throws IOException {
        List<DibaoInfo> headRows = new ArrayList<>();
        List<DibaoInfo> memberRows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int total = 0, inserted = 0, updated = 0, skipped = 0, failed = 0;

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                throw new IOException("第一个工作表为空，请使用下载的模板填写");
            }
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) {
                    col.put(name.trim(), i);
                }
            }
            if (!col.containsKey("身份证号")) {
                throw new IOException("缺少必填列「身份证号」，请使用下载的模板");
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                int lineNo = r + 1;
                Cell idCell = at(row, col.get("身份证号"));
                String idCard = trimTo(cellString(idCell));
                if (idCard == null) {
                    continue;   // 整行空白
                }
                total++;
                if (idCell != null && idCell.getCellType() == CellType.NUMERIC) {
                    failed++;
                    addError(errors, "第" + lineNo + "行：身份证号为数值格式，Excel 最多只保留 15 位有效数字（当前读作 "
                            + idCard + "）。请先把该列设为“文本”格式，再重新录入身份证。");
                    continue;
                }
                if (!idCard.matches(ID_PATTERN)) {
                    failed++;
                    addError(errors, "第" + lineNo + "行：身份证号格式错误「" + idCard + "」");
                    continue;
                }

                DibaoInfo d = new DibaoInfo();
                d.setIdCard(idCard.toUpperCase());
                Cell headCell = at(row, col.get("保障户主身份证"));
                String head = trimTo(cellString(headCell));
                if (headCell != null && headCell.getCellType() == CellType.NUMERIC) {
                    failed++;
                    addError(errors, "第" + lineNo + "行：保障户主身份证为数值格式，请改为文本格式后重填。");
                    continue;
                }
                d.setDibaoHeadIdCard(head == null ? null : head.toUpperCase());
                if (head == null) {
                    addError(errors, "第" + lineNo + "行：「保障户主身份证」留空，已按【未归类】入库（页面显示为自成一户）。"
                            + "如该人应属于某一户，请在页面上编辑其成员信息并指定所属保障户。");
                }
                d.setRelationToHead(trimTo(cellString(at(row, col.get("与户主关系")))));
                d.setDibaoType(trimTo(cellString(at(row, col.get("低保类别")))));
                d.setDibaoCategory(trimTo(cellString(at(row, col.get("保障身份")))));
                d.setDibaoStatus(trimTo(cellString(at(row, col.get("保障状态")))));
                d.setApprovalDate(cellDate(at(row, col.get("审批日期"))));
                d.setEndDate(cellDate(at(row, col.get("停保日期"))));
                d.setMonthlyAmount(cellDecimal(at(row, col.get("月保障金"))));
                // 年保障金由月金额强制换算（syncAnnual），Excel 里那一列只作展示、不再入库

                BigDecimal size = cellDecimal(at(row, col.get("保障人数")));
                d.setHouseholdSize(size == null ? null : size.intValue());
                d.setPerCapitaIncome(cellDecimal(at(row, col.get("人均收入"))));
                d.setBankAccount(trimTo(cellString(at(row, col.get("银行账号")))));
                d.setBankName(trimTo(cellString(at(row, col.get("开户银行")))));
                d.setPaymentMethod(trimTo(cellString(at(row, col.get("发放方式")))));
                d.setWorkerName(trimTo(cellString(at(row, col.get("帮扶责任人")))));
                d.setWorkerPhone(trimTo(cellString(at(row, col.get("责任人电话")))));
                d.setAddress(trimTo(cellString(at(row, col.get("家庭住址")))));
                d.setRemark(trimTo(cellString(at(row, col.get("备注")))));

                if (d.getIdCard().equals(d.getDibaoHeadIdCard())) {
                    headRows.add(d);
                } else {
                    memberRows.add(d);
                }
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }

        for (DibaoInfo d : headRows) {
            String r = applyImportRow(d, updateExisting, lineOf(d, errors), errors);
            if ("insert".equals(r)) inserted++;
            else if ("update".equals(r)) updated++;
            else if ("skip".equals(r)) skipped++;
            else failed++;
        }
        for (DibaoInfo d : memberRows) {
            String r = applyImportRow(d, updateExisting, lineOf(d, errors), errors);
            if ("insert".equals(r)) inserted++;
            else if ("update".equals(r)) updated++;
            else if ("skip".equals(r)) skipped++;
            else failed++;
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", total);
        result.put("inserted", inserted);
        result.put("updated", updated);
        result.put("skipped", skipped);
        result.put("failed", failed);
        result.put("errors", errors);
        return result;
    }

    private String applyImportRow(DibaoInfo d, boolean updateExisting, int lineNo, List<String> errors) {
        try {
            if (dibaoInfoMapper.findByIdCard(d.getIdCard()) != null) {
                if (!updateExisting) {
                    return "skip";
                }
                return doUpdate(d) > 0 ? "update" : "skip";
            }
            return doInsert(d) > 0 ? "insert" : "skip";
        } catch (Exception e) {
            addError(errors, "第" + lineNo + "行（" + d.getIdCard() + "）：" + e.getMessage());
            return "fail";
        }
    }

    private int lineOf(DibaoInfo d, List<String> errors) {
        return 0;   // 行号在异常信息里以身份证定位即可，避免维护映射
    }

    private void addError(List<String> errors, String msg) {
        if (errors.size() < 30) {
            errors.add(msg);
        }
    }

    private String trimTo(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private Cell at(Row row, Integer idx) {
        return (idx == null || idx < 0) ? null : row.getCell(idx);
    }

    private String cellString(Cell cell) {
        if (cell == null) return null;
        switch (cell.getCellType()) {
            case STRING: return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                return rawNumeric(cell);
            case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    Cell cached = null;
                    switch (cell.getCachedFormulaResultType()) {
                        case STRING: return cell.getStringCellValue();
                        case NUMERIC:
                            if (DateUtil.isCellDateFormatted(cell)) {
                                return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                            }
                            return rawNumeric(cell);
                        case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
                        default: return null;
                    }
                } catch (Exception e) {
                    return null;
                }
            default: return null;
        }
    }

    /** 数值单元格转字符串：xlsx 优先取原始字面量（可能保留完整 18 位），其余按 Excel 显示规则还原 */
    private String rawNumeric(Cell cell) {
        if (cell instanceof XSSFCell) {
            try {
                String raw = ((XSSFCell) cell).getRawValue();
                if (raw != null && !raw.trim().isEmpty()) {
                    return plainFromRaw(raw.trim());
                }
            } catch (Exception ignore) {
                // 取不到原始值就退回 double 还原
            }
        }
        return NumberToTextConverter.toText(cell.getNumericCellValue());
    }

    /** 原始字面量可能是科学计数法，统一展开成不带指数的整数/小数 */
    private String plainFromRaw(String raw) {
        try {
            return new BigDecimal(raw).stripTrailingZeros().toPlainString();
        } catch (Exception e) {
            return raw;
        }
    }

    private BigDecimal cellDecimal(Cell cell) {
        String s = cellString(cell);
        if (s == null || s.trim().isEmpty()) return null;
        try { return new BigDecimal(s.trim().replace(",", "")); } catch (Exception e) { return null; }
    }

    private LocalDate cellDate(Cell cell) {
        return ExcelDateUtil.fromCell(cell);
    }
}