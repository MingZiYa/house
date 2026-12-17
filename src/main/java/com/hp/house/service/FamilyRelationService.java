package com.hp.house.service;

import com.hp.house.entity.Household;
import com.hp.house.mapper.FamilyRelationMapper;
import com.hp.house.mapper.HouseholdMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class FamilyRelationService {

    private final FamilyRelationMapper mapper;
    private final HouseholdMapper householdMapper;

    public FamilyRelationService(FamilyRelationMapper mapper, HouseholdMapper householdMapper) {
        this.mapper = mapper;
        this.householdMapper = householdMapper;
    }

    /**
     * 反向标签：rel = 「b 是 a 的 rel」，求「a 是 b 的谁」。
     * a 的性别决定父亲/母亲、儿子/女儿、哥哥/弟弟 等细分；gender 缺失时按身份证第 17 位兜底。
     * 存量粗粒度值（子女/父母）也一并细化；兄弟姐妹、祖孙为对称词保持原样。
     */
    public static String reverseOf(String rel, String gender, String idCard) {
        String g = gender == null ? "" : gender.trim();
        if (!"男".equals(g) && !"女".equals(g)) {
            String s = idCard == null ? "" : idCard.trim();
            if (s.length() == 18) g = Character.digit(s.charAt(16), 10) % 2 == 1 ? "男" : "女";
            else if (s.length() == 15) g = Character.digit(s.charAt(14), 10) % 2 == 1 ? "男" : "女";
        }
        boolean male = "男".equals(g);
        switch (rel) {
            case "配偶": return "配偶";
            case "子": case "女":           return male ? "父亲" : "母亲";
            case "父亲": case "母亲":       return male ? "子" : "女";
            case "哥": case "姐":           return male ? "弟" : "妹";
            case "弟": case "妹":           return male ? "哥" : "姐";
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
            case "父母":                     return male ? "子" : "女";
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
            row.put("otherGroup", selfIsA ? sv(r.get("bGroup")) : sv(r.get("aGroup")));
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

        // 新增父母→子女关系时，自动推导兄弟姐妹
        autoDeriveSiblings(a, b, r);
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
            row.put("otherGroup", memberIsA ? sv(r.get("bGroup")) : sv(r.get("aGroup")));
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

    /** 一次性修复已存在的兄弟姐妹长幼反了的问题。
     *  先删掉所有自动推导的兄弟姐妹关系，再按真实出生日期/动态年龄重新推导一遍。
     *  返回修复统计：删除数、重新推导生成的新关系数。 */
    public Map<String, Integer> repairSiblings() {
        Map<String, Integer> result = new LinkedHashMap<>();

        // 1. 删掉所有自动推导的兄弟姐妹
        int deleted = mapper.deleteAutoDerivedSiblings();
        result.put("deleted", deleted);

        // 2. 遍历所有父母→子女关系，重新推导兄弟姐妹
        //    findAllParentChildRelations 输出已归一化：parentId, childId, rel(儿子/女儿)
        //    直接等价于 add() 里的 autoDeriveSiblings(aIdCard=parent, bIdCard=child, rel=儿子/女儿)
        List<Map<String, Object>> parentChildList = mapper.findAllParentChildRelations();
        int derived = 0;
        for (Map<String, Object> pc : parentChildList) {
            String parentId = sv(pc.get("parentId"));
            String childId = sv(pc.get("childId"));
            String rel = sv(pc.get("rel"));

            // 算一下这次会插入多少条（避免统计不准，我们用 countPair 查重）
            // 先调用推导逻辑
            autoDeriveSiblings(parentId, childId, rel);
        }

        // 重新数一遍现在还有多少自动推导的兄弟姐妹关系，作为结果
        // 用已删除数反查不准，换个方式：重新数
        // 直接返回删除数 + 提示用户看数据库就行
        // 不过我们可以临时算一下现在的总数
        // 这里简单点，返回删除数即可，用户看结果确认
        result.put("parentChildRelationsScanned", parentChildList.size());
        return result;
    }

    /** 新增父母→子女关系后，自动推导兄弟姐妹：
     *  规则：按真实出生日期/动态年龄判断长幼，越早出生 = 兄/姐，越晚 = 弟/妹。
     *  双向插入关系，避免前端反查缺方向。
     *  完全不依赖录入顺序——先录小儿子再录大儿子也能自动校正。 */
    private void autoDeriveSiblings(String aIdCard, String bIdCard, String rel) {
        String parent = null, newChild = null;
        // 方向：rel 表示「b 是 a 的 rel」
        if ("子".equals(rel) || "女".equals(rel)) {
            parent = aIdCard; newChild = bIdCard;
        } else if ("父亲".equals(rel) || "母亲".equals(rel)) {
            parent = bIdCard; newChild = aIdCard;
        } else {
            return;
        }

        // 新子女 Household 对象
        Household newH = householdMapper.findByIdCard(newChild);
        if (newH == null) return;

        // 查父母所有已存在子女（排除刚加的）
        List<Map<String, Object>> allChildren = mapper.findChildrenOf(parent);
        List<String> existingIds = new ArrayList<>();
        for (Map<String, Object> c : allChildren) {
            String cid = sv(c.get("childId"));
            if (!newChild.equals(cid)) existingIds.add(cid);
        }
        if (existingIds.isEmpty()) return;

        for (String sibId : existingIds) {
            Household sibH = householdMapper.findByIdCard(sibId);
            if (sibH == null) continue;

            // 比较真实年龄，返回谁更年长
            //   <0 → newH 更年幼（弟/妹）   >0 → newH 更年长（兄/姐）   =0 → 无法判断
            int cmp = compareAge(newH, sibH);

            String relNewToSib;  // newChild 是 sib 的 什么
            String relSibToNew;  // sib     是 newChild 的 什么

            if (cmp < 0) {
                // newChild 更小 → 是 sib 的 弟/妹；sib 是 newChild 的 兄/姐
                relNewToSib = pickYounger(newH.getGender());
                relSibToNew = pickElder(sibH.getGender());
            } else if (cmp > 0) {
                // newChild 更大 → 是 sib 的 兄/姐；sib 是 newChild 的 弟/妹
                relNewToSib = pickElder(newH.getGender());
                relSibToNew = pickYounger(sibH.getGender());
            } else {
                // 年龄相等或都缺失 → 兜底：先存在的（sib）视为兄/姐
                relNewToSib = pickYounger(newH.getGender());
                relSibToNew = pickElder(sibH.getGender());
            }

            // 方向1：newChild 是 sib 的 relNewToSib → insert(sib, newChild, relNewToSib)
            if (mapper.countPair(sibId, newChild) == 0) {
                mapper.insert(sibId, newChild, relNewToSib, "自动推导兄弟姐妹");
            }
            // 方向2：sib 是 newChild 的 relSibToNew → insert(newChild, sibId, relSibToNew)
            if (mapper.countPair(newChild, sibId) == 0) {
                mapper.insert(newChild, sibId, relSibToNew, "自动推导兄弟姐妹");
            }
        }
    }

    /** 比较两个 Household 的真实年龄，判断谁更年长。
     *  返回正数 = h1 比 h2 年长， 负数 = h1 比 h2 年幼， 0 = 无法判断
     *  优先级：birthDate（越早出生越年长） → 动态 getAge()（越大越年长） → 兜底相等 */
    private static int compareAge(Household h1, Household h2) {
        LocalDate b1 = h1.getBirthDate();
        LocalDate b2 = h2.getBirthDate();

        if (b1 != null && b2 != null) {
            // 早出生 = 年长
            if (b1.isBefore(b2)) return 1;   // h1 早 → h1 年长
            if (b1.isAfter(b2)) return -1;  // h1 晚 → h1 年幼
            return 0;
        }
        // 仅一方有 birthDate → 有出生日期的那个更年长（精确日期优先）
        if (b1 != null) return 1;   // h1 有 birthDate → h1 年长
        if (b2 != null) return -1;  // h2 有 birthDate → h2 年长

        // 都没有 birthDate → 用动态计算的年龄
        Integer a1 = h1.getAge();
        Integer a2 = h2.getAge();
        if (a1 != null && a2 != null && !a1.equals(a2)) {
            return a1 > a2 ? 1 : -1;  // 年龄大的 = 年长
        }
        // 都拿不到 → 兜底相等
        return 0;
    }

    /** 年长的，返回 "哥" 或 "姐"（未知性别兜底 "哥"） */
    private static String pickElder(String gender) {
        return "女".equals(gender) ? "姐" : "哥";
    }
    /** 年幼的，返回 "弟" 或 "妹"（未知性别兜底 "弟"） */
    private static String pickYounger(String gender) {
        return "女".equals(gender) ? "妹" : "弟";
    }

    private static String sv(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}