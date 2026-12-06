package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.SubsidyInfo;
import com.hp.house.mapper.SubsidyInfoMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@Service
public class SubsidyInfoService {

    @Autowired
    private SubsidyInfoMapper subsidyInfoMapper;

    @Autowired
    private RoleSyncService roleSyncService;

    /** 两个标签各刷各的：生活补贴 -> is_shenghuo，护理补贴 -> is_huli */
    private void syncBothRoles(String idCard, String livingStatus, String nursingStatus) {
        roleSyncService.syncBooleanRole(idCard, "生活补贴", enjoys(livingStatus),
                Household::getIsShenghuo, (h, v) -> h.setIsShenghuo(v));
        roleSyncService.syncBooleanRole(idCard, "护理补贴", enjoys(nursingStatus),
                Household::getIsHuli, (h, v) -> h.setIsHuli(v));
    }

    /**
     * ★ 严格「正常」才挂标（对齐 GaolingInfoService.isGaolingActive）：
     *   绝不能用 roleSyncService.isActive —— 它判的是「不在册关键词」，「办理中」不含任何关键词会被判为在册，
     *   于是补贴还没发放就挂上了居民标签。空值 / 办理中 / 停发 一律不享受。
     */
    private boolean enjoys(String status) {
        return status != null && status.trim().equals("正常");
    }

    @Transactional
    public List<Map<String, Object>> recalcRoles() {
        Set<String> livingActive = new HashSet<>();
        Set<String> nursingActive = new HashSet<>();
        for (SubsidyInfo s : subsidyInfoMapper.findAll()) {
            if (s.getIdCard() == null || s.getIdCard().isEmpty()) continue;
            if (enjoys(s.getLivingStatus())) livingActive.add(s.getIdCard());
            if (enjoys(s.getNursingStatus())) nursingActive.add(s.getIdCard());
        }
        List<Map<String, Object>> diffs = new ArrayList<>();
        diffs.addAll(roleSyncService.recalcBooleanRole(livingActive, "生活补贴",
                Household::getIsShenghuo, (h, v) -> h.setIsShenghuo(v)));
        diffs.addAll(roleSyncService.recalcBooleanRole(nursingActive, "护理补贴",
                Household::getIsHuli, (h, v) -> h.setIsHuli(v)));
        return diffs;
    }

    public SubsidyInfo findByIdCard(String idCard) { return subsidyInfoMapper.findByIdCard(idCard); }

    public List<SubsidyInfo> findAll() { return subsidyInfoMapper.findAll(); }

    /** 顶部待办：生活漏办 + 护理漏办 */
    public Map<String, Object> warnings() {
        List<Map<String, Object>> living = subsidyInfoMapper.findLivingMissing();
        List<Map<String, Object>> nursing = subsidyInfoMapper.findNursingMissing();
        Map<String, Object> r = new HashMap<>();
        r.put("living", living);
        r.put("nursing", nursing);
        r.put("livingCount", living.size());
        r.put("nursingCount", nursing.size());
        return r;
    }

    public List<SubsidyInfo> search(String keyword, String category, String level, String group, String kind) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasCategory = category != null && !category.isEmpty();
        boolean hasLevel = level != null && !level.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        boolean hasKind = kind != null && !kind.isEmpty();
        if (!hasKeyword && !hasCategory && !hasLevel && !hasGroup && !hasKind) return findAll();
        return subsidyInfoMapper.findByConditions(keyword, category, level, group, kind);
    }

    /** DB 真分页 + SQL 聚合统计；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String category, String level, String group, String kind,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "s.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<SubsidyInfo> data = subsidyInfoMapper.findPage(
                keyword, category, level, group, kind, sortColumn, sortDir, offset, size);
        long total = subsidyInfoMapper.countByConditions(keyword, category, level, group, kind);
        Map<String, Object> summary = subsidyInfoMapper.summaryByConditions(keyword, category, level, group, kind);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "livingAmount":  return "s.living_amount";
            case "nursingAmount": return "s.nursing_amount";
            case "groupName":     return "h.group_name";
            default:              return null;
        }
    }

    @Transactional
    public int insert(SubsidyInfo s) {
        roleSyncService.assertNotDead(s.getIdCard(), "两项补贴");
        int r = subsidyInfoMapper.insert(s);
        if (r > 0) syncBothRoles(s.getIdCard(), s.getLivingStatus(), s.getNursingStatus());
        return r;
    }

    @Transactional
    public int update(SubsidyInfo s) {
        int r = subsidyInfoMapper.update(s);
        if (r > 0) {
            // 动态 SQL 只更新非空列，请求体是「补丁」不是「全量」：必须回库读全两条线再反推标签，
            // 否则快速「发放」只传 livingStatus 时 nursingStatus=null 会把护理补贴标签误摘。
            SubsidyInfo cur = subsidyInfoMapper.findByIdCard(s.getIdCard());
            if (cur != null) syncBothRoles(s.getIdCard(), cur.getLivingStatus(), cur.getNursingStatus());
        }
        return r;
    }

    @Transactional
    public int deleteByIdCard(String idCard) {
        SubsidyInfo rec = subsidyInfoMapper.findByIdCard(idCard);
        int r = subsidyInfoMapper.deleteByIdCard(idCard);
        if (r > 0 && rec != null) syncBothRoles(idCard, "停发", "停发"); // 删除后两项标签一并摘除
        return r;
    }

    /**
     * 从 Excel 导入（按身份证号判存，已存在跳过；序号/姓名列仅展示，导入忽略）
     */
    @Transactional
    public int importFromExcel(MultipartFile file) throws IOException {
        int count = 0;
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) return 0;
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) col.put(name.trim(), i);
            }

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                if (idCard == null || idCard.trim().isEmpty()) continue;

                SubsidyInfo s = new SubsidyInfo();
                s.setIdCard(idCard.trim());
                s.setDisabilityNo(cellString(row.getCell(intOrNeg(col.get("残疾证号")))));
                s.setDisabilityCategory(cellString(row.getCell(intOrNeg(col.get("残疾类别")))));
                s.setDisabilityLevel(cellString(row.getCell(intOrNeg(col.get("残疾等级")))));
                s.setLivingAmount(cellDecimal(row.getCell(intOrNeg(col.get("生活补贴标准")))));
                s.setLivingStatus(cellString(row.getCell(intOrNeg(col.get("生活补贴状态")))));
                s.setLivingApprovalDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("生活补贴审批日期")))));
                s.setLivingEndDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("生活补贴停发日期")))));
                s.setNursingAmount(cellDecimal(row.getCell(intOrNeg(col.get("护理补贴标准")))));
                s.setNursingStatus(cellString(row.getCell(intOrNeg(col.get("护理补贴状态")))));
                s.setNursingApprovalDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("护理补贴审批日期")))));
                s.setNursingEndDate(ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("护理补贴停发日期")))));
                s.setBankAccount(cellString(row.getCell(intOrNeg(col.get("银行账号")))));
                s.setBankName(cellString(row.getCell(intOrNeg(col.get("开户银行")))));
                s.setPaymentCycle(cellString(row.getCell(intOrNeg(col.get("发放周期")))));
                s.setRemark(cellString(row.getCell(intOrNeg(col.get("备注")))));

                try {
                    if (subsidyInfoMapper.insert(s) > 0) {
                        count++;
                        syncBothRoles(s.getIdCard(), s.getLivingStatus(), s.getNursingStatus());
                    }
                } catch (Exception ignore) {
                    // 身份证已存在（唯一键冲突）等异常行，跳过
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }
        return count;
    }

    private int intOrNeg(Integer idx) { return idx == null ? -1 : idx; }

    private String cellString(Cell cell) {
        if (cell == null) return null;
        switch (cell.getCellType()) {
            case STRING: return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) return cell.getLocalDateTimeCellValue().toLocalDate().toString();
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
}
