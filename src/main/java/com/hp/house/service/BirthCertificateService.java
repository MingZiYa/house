package com.hp.house.service;

import com.hp.house.entity.BirthCertificate;
import com.hp.house.entity.Household;
import com.hp.house.mapper.BirthCertificateMapper;
import com.hp.house.mapper.HouseholdMapper;
import com.hp.house.util.ExcelDateUtil;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@Service
public class BirthCertificateService {

    @Autowired
    private BirthCertificateMapper birthMapper;

    @Autowired
    private HouseholdMapper householdMapper;

    public BirthCertificate findById(Long id) { return birthMapper.findById(id); }
    public BirthCertificate findByBirthNo(String birthNo) { return birthMapper.findByBirthNo(birthNo); }

    public Map<String, Object> summary() {
        Map<String, Object> s = birthMapper.summary();
        if (s == null) s = new HashMap<>();
        return s;
    }

    public Map<String, Object> paged(String keyword, String group, Integer year, Integer month,
                                     String sortField, String sortOrder, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        String sortDir = com.hp.house.util.SortUtil.isDesc(sortOrder) ? "DESC" : "ASC";
        List<BirthCertificate> data = birthMapper.findPage(keyword, group, year, month, sortDir, offset, size);
        long total = birthMapper.countByConditions(keyword, group, year, month);
        Map<String, Object> r = new HashMap<>();
        r.put("data", data);
        r.put("total", total);
        r.put("page", page);
        r.put("size", size);
        r.put("totalPages", (int) Math.ceil((double) total / size));
        r.put("summary", summary());
        return r;
    }

    @Transactional
    public int insert(BirthCertificate b) {
        int r = birthMapper.insert(b);
        syncToHousehold(b);
        return r;
    }

    @Transactional
    public int update(BirthCertificate b) {
        int r = birthMapper.update(b);
        syncToHousehold(b);
        return r;
    }

    /** 自动同步：填了 id_card 且 household 里没有 → 插入一条新生儿记录。
     *  household 已存在（身份证重复）→ 静默跳过，不报错不阻塞主流程。 */
    private void syncToHousehold(BirthCertificate b) {
        String card = b.getIdCard();
        if (card == null || card.trim().isEmpty()) return;
        if (householdMapper.findByIdCard(card.trim()) != null) return;

        Household h = new Household();
        h.setHouseholdNo(b.getHouseholdNo());
        h.setName(b.getChildName());
        h.setGender(b.getGender());
        h.setBirthDate(b.getBirthDate());
        h.setIdCard(card.trim());
        h.setGroup(b.getGroupName());
        h.setRelation("子女");
        h.setStatus("新生儿");
        try { householdMapper.insert(h); } catch (Exception ignore) {
            // 任何异常（字段不完整/校验失败）都静默放过，主流程不受影响
        }
    }

    @Transactional
    public int deleteById(Long id) {
        return birthMapper.deleteById(id);
    }

    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file) throws IOException {
        List<String> errors = new ArrayList<>();
        List<Map<String, String>> overwriteList = new ArrayList<>();
        List<Map<String, String>> skipList = new ArrayList<>();
        int total = 0, inserted = 0, updated = 0, skipped = 0, failed = 0;
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getRow(0) == null) {
                return buildResult(0, 0, 0, 0, 0, errors, overwriteList, skipList);
            }
            Row header = sheet.getRow(0);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < header.getLastCellNum(); i++) {
                String name = cellString(header.getCell(i));
                if (name != null) {
                    String trimmed = name.trim();
                    // 同时支持带*和不带*的表头（如 "姓名*" 和 "姓名" 都可匹配）
                    col.put(trimmed, i);
                    String strippedKey = trimmed.replaceAll("\\*$", "");
                    if (!strippedKey.equals(trimmed)) {
                        col.put(strippedKey, i);
                    }
                }
            }
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                int lineNo = r + 1;
                String childName = cellString(row.getCell(intOrNeg(col.get("姓名"))));
                String gender = cellString(row.getCell(intOrNeg(col.get("性别"))));
                String birthNo = cellString(row.getCell(intOrNeg(col.get("出生证号"))));
                String idCard = cellString(row.getCell(intOrNeg(col.get("身份证号"))));
                java.time.LocalDate birthDate = ExcelDateUtil.fromCell(row.getCell(intOrNeg(col.get("出生日期"))));

                // 姓名/性别/出生日期 为必填校验
                if (childName == null || childName.trim().isEmpty()
                        || gender == null || gender.trim().isEmpty()
                        || birthDate == null) {
                    failed++;
                    if (errors.size() < 30) {
                        errors.add("第" + lineNo + "行：姓名/性别/出生日期 为必填项");
                    }
                    continue;
                }
                total++;

                BirthCertificate b = new BirthCertificate();
                b.setChildName(nvl(childName));
                b.setGender(nvl(gender));
                b.setBirthDate(birthDate);
                b.setBirthNo(nvl(birthNo));
                b.setBirthHospital(nvl(cellString(row.getCell(intOrNeg(col.get("出生医院"))))));
                b.setFatherName(nvl(cellString(row.getCell(intOrNeg(col.get("父亲"))))));
                b.setFatherIdcard(nvl(cellString(row.getCell(intOrNeg(col.get("父亲身份证"))))));
                b.setMotherName(nvl(cellString(row.getCell(intOrNeg(col.get("母亲"))))));
                b.setMotherIdcard(nvl(cellString(row.getCell(intOrNeg(col.get("母亲身份证"))))));
                b.setHouseholdNo(nvl(cellString(row.getCell(intOrNeg(col.get("户号"))))));
                b.setIdCard(nvl(idCard));
                b.setGroupName(nvl(cellString(row.getCell(intOrNeg(col.get("组别"))))));
                b.setRemark(nvl(cellString(row.getCell(intOrNeg(col.get("备注"))))));

                // 兜底：姓名从 household 反查
                String displayName = childName != null && !childName.trim().isEmpty() ? childName.trim() : "";
                if (displayName.isEmpty() && b.getIdCard() != null && !b.getIdCard().isEmpty()) {
                    Household hh = householdMapper.findByIdCard(b.getIdCard());
                    if (hh != null && hh.getName() != null) displayName = hh.getName();
                }

                try {
                    // 三重查重：出生证号 → 身份证号 → 户号+姓名+出生日期
                    BirthCertificate existing = null;
                    if (birthNo != null && !birthNo.trim().isEmpty()) {
                        existing = birthMapper.findByBirthNo(birthNo.trim());
                    }
                    if (existing == null && idCard != null && !idCard.trim().isEmpty()) {
                        existing = birthMapper.findByIdCard(idCard.trim());
                    }
                    if (existing == null) {
                        String hhNo = cellString(row.getCell(intOrNeg(col.get("户号"))));
                        if (hhNo != null && !hhNo.trim().isEmpty()) {
                            existing = birthMapper.findByHouseholdNoAndNameAndBirth(
                                    hhNo.trim(), childName.trim(), birthDate);
                        }
                    }
                    if (existing != null) {
                        b.setId(existing.getId());
                        if (birthMapper.update(b) > 0) {
                            updated++;
                            syncToHousehold(b);
                            if (overwriteList.size() < 50) {
                                Map<String, String> item = new LinkedHashMap<>();
                                item.put("lineNo", String.valueOf(lineNo));
                                item.put("idCard", nvl(birthNo) + (idCard != null ? " / " + idCard : ""));
                                item.put("name", displayName);
                                item.put("year", b.getBirthDate() != null ? String.valueOf(b.getBirthDate().getYear()) : "");
                                item.put("type", b.getGender() != null ? b.getGender() : "");
                                item.put("reason", "出生证号已存在，已覆盖更新");
                                overwriteList.add(item);
                            }
                        } else { skipped++; addSkip(skipList, lineNo, b, displayName, "更新失败"); }
                    } else {
                        if (birthMapper.insert(b) > 0) {
                            inserted++;
                            syncToHousehold(b);
                        } else { skipped++; addSkip(skipList, lineNo, b, displayName, "新增失败"); }
                    }
                } catch (Exception ex) {
                    failed++;
                    if (errors.size() < 30) errors.add("第" + lineNo + "行（" + (birthNo != null ? birthNo : idCard) + "）：" + ex.getMessage());
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Excel 解析失败: " + e.getMessage(), e);
        }
        return buildResult(total, inserted, updated, skipped, failed, errors, overwriteList, skipList);
    }

    private void addSkip(List<Map<String, String>> skipList, int lineNo, BirthCertificate b, String displayName, String reason) {
        if (skipList.size() >= 50) return;
        Map<String, String> item = new LinkedHashMap<>();
        item.put("lineNo", String.valueOf(lineNo));
        item.put("idCard", nvl(b.getBirthNo()) + (b.getIdCard() != null ? " / " + b.getIdCard() : ""));
        item.put("name", displayName);
        item.put("year", b.getBirthDate() != null ? String.valueOf(b.getBirthDate().getYear()) : "");
        item.put("type", b.getGender() != null ? b.getGender() : "");
        item.put("reason", reason);
        skipList.add(item);
    }

    private Map<String, Object> buildResult(int total, int inserted, int updated, int skipped, int failed,
                                             List<String> errors, List<Map<String, String>> overwriteList,
                                             List<Map<String, String>> skipList) {
        Map<String, Object> r = new HashMap<>();
        r.put("total", total); r.put("inserted", inserted); r.put("updated", updated);
        r.put("skipped", skipped); r.put("failed", failed); r.put("errors", errors);
        r.put("overwriteTotal", updated); r.put("overwriteList", overwriteList);
        r.put("skipTotal", skipped); r.put("skipList", skipList);
        return r;
    }

    private int intOrNeg(Integer idx) { return idx == null ? -1 : idx; }
    private String nvl(String s) { return s != null ? s : ""; }

    /** 安全取单元格：列名不存在或索引为负时返回 null，不抛异常 */
    private Cell safeCell(Row row, Map<String, Integer> colMap, String key) {
        Integer idx = colMap.get(key);
        if (idx == null || idx < 0) return null;
        return row.getCell(idx);
    }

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
}