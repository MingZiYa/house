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
}
