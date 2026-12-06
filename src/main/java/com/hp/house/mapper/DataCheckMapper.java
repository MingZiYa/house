package com.hp.house.mapper;

import com.hp.house.entity.Household;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/** 数据体检：一次性统计各类脏数据命中数（summary），并按项取样本明细（findDetail）。 */
@Mapper
public interface DataCheckMapper {

    /** 各项命中的数量，一次查全，key 固定：noPhone/noHouseholdNo/badIdCard/dupIdCard/genderMismatch/noHead + 7 个跨表 dead* */
    Map<String, Object> summary();

    /** 指定体检项的样本明细（最多 200 条），check 取值见 Service 白名单 */
    List<Household> findDetail(@Param("check") String check);

    /** 跨表体检明细（死者仍享受待遇），返回 Map 以容纳各待遇表不同列 */
    List<Map<String, Object>> findCrossDetail(@Param("check") String check);
}
