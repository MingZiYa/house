package com.hp.house.mapper;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

public interface FamilyRelationMapper {

    /** 以某人为中心取全部关系（A 或 B 任一侧命中） */
    List<Map<String, Object>> findByCard(@Param("idCard") String idCard);

    /** 一户通视角：该户任一侧命中的全部关系 */
    List<Map<String, Object>> findByHouseholdNo(@Param("householdNo") String householdNo);

    /** 双向查重：A-B 或 B-A 已有任一行即视为重复 */
    int countPair(@Param("a") String a, @Param("b") String b);

    /** 确认身份证在居民档案中存在 */
    int countHousehold(@Param("idCard") String idCard);

    int insert(@Param("a") String a, @Param("b") String b,
               @Param("rel") String rel, @Param("remark") String remark);

    int deleteById(@Param("id") Long id);

    /** 查某人作为父母的所有子女（双向兼容：a=父母 rel=子女 或 b=父母 rel=父母称谓） */
    List<Map<String, Object>> findChildrenOf(@Param("parent") String parent);

    /** 删除所有自动推导的兄弟姐妹关系（remark='自动推导兄弟姐妹' 且 rel 是兄/姐/弟/妹） */
    int deleteAutoDerivedSiblings();

    /** 查所有父母→子女关系（双向都算出来），用于修复时重新推导 */
    List<Map<String, Object>> findAllParentChildRelations();
}