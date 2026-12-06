package com.hp.house.service;

import com.hp.house.mapper.FamilyRelationMapper;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class FamilyRelationService {

    private final FamilyRelationMapper mapper;

    public FamilyRelationService(FamilyRelationMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 反向标签：rel = 「b 是 a 的 rel」，求「a 是 b 的谁」。
     * a 的性别决定父亲/母亲、儿子/女儿、哥哥/弟弟 等细分；gender 缺失时按身份证第 17 位兜底。
     * 存量粗粒度值（子女/父母）也一并细化；兄弟姐妹、祖孙为对称词保持原样。
     */
    private static String reverseOf(String rel, String gender, String idCard) {
        String g = gender == null ? "" : gender.trim();
        if (!"男".equals(g) && !"女".equals(g)) {
            String s = idCard == null ? "" : idCard.trim();
            if (s.length() == 18) g = Character.digit(s.charAt(16), 10) % 2 == 1 ? "男" : "女";
            else if (s.length() == 15) g = Character.digit(s.charAt(14), 10) % 2 == 1 ? "男" : "女";
        }
        boolean male = "男".equals(g);
        switch (rel) {
            case "配偶": return "配偶";
            case "儿子": case "女儿":       return male ? "父亲" : "母亲";
            case "父亲": case "母亲":       return male ? "儿子" : "女儿";
            case "哥哥": case "姐姐":       return male ? "弟弟" : "妹妹";
            case "弟弟": case "妹妹":       return male ? "哥哥" : "姐姐";
            case "祖父": case "祖母":       return male ? "孙子" : "孙女";
            case "外祖父": case "外祖母":   return male ? "外孙" : "外孙女";
            case "孙子": case "孙女":       return male ? "祖父" : "祖母";
            case "外孙": case "外孙女":     return male ? "外祖父" : "外祖母";
            case "儿媳":                     return male ? "公公" : "婆婆";
            case "女婿":                     return male ? "岳父" : "岳母";
            case "公公": case "婆婆":       return "儿媳";
            case "岳父": case "岳母":       return "女婿";
            // 存量粗粒度值：能用性别细化的就细化
            case "子女":                     return male ? "父亲" : "母亲";
            case "父母":                     return male ? "儿子" : "女儿";
            case "兄弟姐妹": case "祖孙":   return rel;
            default:                         return rel;   // 其他
        }
    }

    public List<Map<String, Object>> listByCard(String idCard) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : mapper.findByCard(idCard)) {
            boolean selfIsA = idCard.equals(sv(r.get("aIdCard")));
            String rel = sv(r.get("rel"));
            String selfNo = sv(r.get("selfHouseholdNo"));
            String otherNo = selfIsA ? sv(r.get("bHouseholdNo")) : sv(r.get("aHouseholdNo"));

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", r.get("id"));
            row.put("otherIdCard", selfIsA ? r.get("bIdCard") : r.get("aIdCard"));
            row.put("otherName", selfIsA ? r.get("bName") : r.get("aName"));
            row.put("otherStatus", selfIsA ? r.get("bStatus") : r.get("aStatus"));
            row.put("otherHouseholdNo", otherNo.isEmpty() ? null : otherNo);
            row.put("relLabel", selfIsA ? rel : reverseOf(rel, sv(r.get("aGender")), sv(r.get("aIdCard"))));
            row.put("sameHousehold", !selfNo.isEmpty() && selfNo.equals(otherNo));
            out.add(row);
        }
        return out;
    }

    public void add(String aIdCard, String bIdCard, String rel) {
        String a = aIdCard == null ? "" : aIdCard.trim();
        String b = bIdCard == null ? "" : bIdCard.trim();
        String r = rel == null ? "" : rel.trim();
        if (a.isEmpty() || b.isEmpty() || r.isEmpty()) throw new IllegalArgumentException("请选择关联人并选择关系");
        if (a.equals(b)) throw new IllegalArgumentException("不能把自己关联为自己");
        if (mapper.countHousehold(a) == 0 || mapper.countHousehold(b) == 0)
            throw new IllegalArgumentException("关联双方必须是居民档案中已存在的人员");
        if (mapper.countPair(a, b) > 0)
            throw new IllegalArgumentException("这两人已有关联关系，如需调整请先解除再添加");
        mapper.insert(a, b, r, null);
    }

    /** 一户通视角：整户成员的关系汇总；每行统一为「关联人(other) 是本户成员(member) 的 relLabel」。
     *  同一户里多人都登记了同一事实（如父母各给同一个儿子挂"儿子"），合并为一行，成员列显示「父亲、母亲」。 */
    public List<Map<String, Object>> listByHousehold(String householdNo) {
        List<Map<String, Object>> out = new ArrayList<>();
        String no = householdNo == null ? "" : householdNo.trim();
        if (no.isEmpty()) return out;

        Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
        Map<String, List<String>> namesByKey = new LinkedHashMap<>();

        for (Map<String, Object> r : mapper.findByHouseholdNo(no)) {
            String aNo = sv(r.get("aHouseholdNo"));
            String bNo = sv(r.get("bHouseholdNo"));
            String rel = sv(r.get("rel"));
            boolean memberIsA = no.equals(aNo) || !no.equals(bNo);

            String memberName = sv(memberIsA ? r.get("aName") : r.get("bName"));
            String otherIdCard = sv(memberIsA ? r.get("bIdCard") : r.get("aIdCard"));
            String relLabel = memberIsA ? rel : reverseOf(rel, sv(r.get("aGender")), sv(r.get("aIdCard")));

            String key = otherIdCard + "|" + relLabel;
            if (merged.containsKey(key)) {
                List<String> names = namesByKey.get(key);
                if (!memberName.isEmpty() && !names.contains(memberName)) names.add(memberName);
                continue;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", r.get("id"));
            row.put("memberIdCard", memberIsA ? r.get("aIdCard") : r.get("bIdCard"));
            row.put("otherIdCard", otherIdCard.isEmpty() ? null : otherIdCard);
            row.put("otherName", memberIsA ? r.get("bName") : r.get("aName"));
            row.put("otherStatus", memberIsA ? r.get("bStatus") : r.get("aStatus"));
            row.put("otherHouseholdNo", memberIsA ? bNo : aNo);
            row.put("relLabel", relLabel);
            row.put("sameHousehold", !aNo.isEmpty() && aNo.equals(bNo));
            merged.put(key, row);

            List<String> names = new ArrayList<>();
            if (!memberName.isEmpty()) names.add(memberName);
            namesByKey.put(key, names);
        }

        for (Map.Entry<String, Map<String, Object>> e : merged.entrySet()) {
            Map<String, Object> row = e.getValue();
            row.put("memberName", String.join("、", namesByKey.get(e.getKey())));
            out.add(row);
        }
        return out;
    }

    public void remove(Long id) {
        mapper.deleteById(id);
    }

    private static String sv(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
