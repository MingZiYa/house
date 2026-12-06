// 文件: src/main/java/com/hp/house/service/TekunInfoService.java
package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.entity.TekunInfo;
import com.hp.house.mapper.TekunInfoMapper;
import com.hp.house.util.ExcelDateUtil;    // ★ 新增
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class TekunInfoService {

    @Autowired
    private TekunInfoMapper tekunInfoMapper;

    @Autowired private RoleSyncService roleSyncService;
    // 死亡校验用（全限定名写法，与 GaolingInfoService / PensionInsuranceService 一致，避免漏 import）
    @Autowired private com.hp.house.mapper.HouseholdMapper householdMapper;

    /** 单人同步：把 tekun_status 反映到 household.is_tekun + roles 里的「特困」 */
    private void syncTekunRole(String idCard, String status) {
        roleSyncService.syncBooleanRole(idCard, "特困", roleSyncService.isActive(status),
                Household::getIsTekun, (h, v) -> h.setIsTekun(v));
    }

    /** 手动全量对账：从 tekun_info 拉所有在册 idCard → 让 household 的「特困」位与之完全一致 */
    @Transactional
    public java.util.List<java.util.Map<String, Object>> recalcRoles() {
        java.util.Set<String> active = new java.util.HashSet<>();
        for (TekunInfo t : tekunInfoMapper.findAll()) {
            if (t.getIdCard() != null && roleSyncService.isActive(t.getTekunStatus())) active.add(t.getIdCard());
        }
        return roleSyncService.recalcBooleanRole(active, "特困",
                Household::getIsTekun, (h, v) -> h.setIsTekun(v));
    }

    public TekunInfo findByIdCard(String idCard) {
        return tekunInfoMapper.findByIdCard(idCard);
    }

    public List<TekunInfo> findAll() {
        return tekunInfoMapper.findAll();
    }

    public List<TekunInfo> search(String keyword, String type, String careLevel, String status, String group) {
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        boolean hasType = type != null && !type.isEmpty();
        boolean hasCareLevel = careLevel != null && !careLevel.isEmpty();
        boolean hasStatus = status != null && !status.isEmpty();
        boolean hasGroup = group != null && !group.isEmpty();
        if (!hasKeyword && !hasType && !hasCareLevel && !hasStatus && !hasGroup) {
            return findAll();
        }
        return tekunInfoMapper.findByConditions(keyword, type, careLevel, status, group);
    }

    /** DB 真分页 + SQL 聚合统计；排序字段白名单防注入 */
    public Map<String, Object> paged(String keyword, String type, String careLevel, String status, String group,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortColumn = resolveSortColumn(sortField);
        String sortDir;
        if (sortColumn == null) { sortColumn = "t.create_time"; sortDir = "DESC"; }
        else { sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC"; }
        List<TekunInfo> data = tekunInfoMapper.findPage(
                keyword, type, careLevel, status, group, sortColumn, sortDir, offset, size);
        long total = tekunInfoMapper.countByConditions(keyword, type, careLevel, status, group);
        Map<String, Object> summary = tekunInfoMapper.summaryByConditions(keyword, type, careLevel, status, group);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data); r.put("total", total); r.put("page", page); r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size)); r.put("summary", summary);
        return r;
    }

    private static String resolveSortColumn(String field) {
        if (field == null || field.isEmpty()) return null;
        switch (field) {
            case "monthlyAmount": return "t.monthly_amount";
            case "careAmount":    return "t.care_amount";
            case "annualTotal":   return "t.annual_total";
            case "groupName":     return "h.group_name";
            default:              return null;
        }
    }

    public int insert(TekunInfo tekunInfo) {
        roleSyncService.assertNotDead(tekunInfo.getIdCard(), "特困供养");   // 统一死亡校验
        fillAnnualTotal(tekunInfo);
        return tekunInfoMapper.insert(tekunInfo);
    }

    public int update(TekunInfo tekunInfo) {
        fillAnnualTotal(tekunInfo);
        return tekunInfoMapper.update(tekunInfo);
    }

    /**
     * 年供养总额 = 月供养金 × 12，统一由后端计算，前端不可手工编辑
     */
    private void fillAnnualTotal(TekunInfo tekunInfo) {
        if (tekunInfo.getMonthlyAmount() != null) {
            tekunInfo.setAnnualTotal(tekunInfo.getMonthlyAmount().multiply(BigDecimal.valueOf(12)));
        } else {
            tekunInfo.setAnnualTotal(null);
        }
    }

    public int deleteByIdCard(String idCard) {
        return tekunInfoMapper.deleteByIdCard(idCard);
    }

    /**
     * 从 Excel 导入特困数据（身份证号已存在的行自动跳过）
     */
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        int total = 0, inserted = 0, skipped = 0, failed = 0;
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                Map<String, Object> r = new HashMap<>();
                r.put("total", 0); r.put("inserted", 0); r.put("skipped", 0); r.put("failed", 0); r.put("errors", errors);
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

                String idCard = cellString(at(row, col.get("身份证号")));
                if (idCard == null || idCard.trim().isEmpty()) continue;
                idCard = idCard.trim();
                total++;

                TekunInfo t = new TekunInfo();
                t.setIdCard(idCard);
                t.setTekunType(cellString(at(row, col.get("特困类别"))));
                t.setCareLevel(cellString(at(row, col.get("护理等级"))));
                t.setTekunStatus(cellString(at(row, col.get("特困状态"))));
                t.setApprovalDate(cellYearMonth(at(row, col.get("审批日期"))));
                t.setEndDate(cellDate(at(row, col.get("停保日期"))));
                t.setMonthlyAmount(cellDecimal(at(row, col.get("月供养金"))));
                t.setCareAmount(cellDecimal(at(row, col.get("月护理补贴"))));
                t.setPaymentMethod(cellString(at(row, col.get("发放方式"))));
                t.setBankAccount(cellString(at(row, col.get("银行账号"))));
                t.setBankName(cellString(at(row, col.get("开户银行"))));
                t.setGuardianName(cellString(at(row, col.get("监护人姓名"))));
                t.setGuardianPhone(cellString(at(row, col.get("监护人电话"))));
                t.setGuardianRelation(cellString(at(row, col.get("与监护人关系"))));
                t.setAddress(cellString(at(row, col.get("家庭住址"))));
                t.setRemark(cellString(at(row, col.get("备注"))));
                if (t.getTekunStatus() == null || t.getTekunStatus().trim().isEmpty()) {
                    t.setTekunStatus("正常");
                }
                fillAnnualTotal(t);

                try {
                    if (tekunInfoMapper.findByIdCard(idCard) != null) {
                        skipped++;
                        continue;
                    }
                    if (tekunInfoMapper.insert(t) > 0) {
                        inserted++;
                    } else {
                        skipped++;
                    }
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + idCard + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new IOException("Excel 解析失败: " + e.getMessage(), e);
        }
        Map<String, Object> r = new HashMap<>();
        r.put("total", total); r.put("inserted", inserted); r.put("skipped", skipped); r.put("failed", failed); r.put("errors", errors);
        return r;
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

    private LocalDate cellDate(Cell cell) {
        return ExcelDateUtil.fromCell(cell);
    }

    private LocalDate cellYearMonth(Cell cell) {
        // ExcelDateUtil 内部已兼容 "yyyy年M月" / "yyyy-MM" 等 YearMonth 输入
        return ExcelDateUtil.fromCell(cell);
    }

}