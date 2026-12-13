package com.hp.house.service;

import com.hp.house.entity.BirthCertificate;
import com.hp.house.entity.Household;
import com.hp.house.mapper.BirthCertificateMapper;
import com.hp.house.mapper.HouseholdMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BirthCertificateService {

    @Autowired
    private BirthCertificateMapper birthMapper;

    @Autowired
    private HouseholdMapper householdMapper;

    public BirthCertificate findById(Long id) { return birthMapper.findById(id); }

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
}