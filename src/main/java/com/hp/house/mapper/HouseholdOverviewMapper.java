package com.hp.house.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/** 一户通聚合视图：按户号查所有成员 + LEFT JOIN 各业务表取状态。 */
@Mapper
public interface HouseholdOverviewMapper {

    List<Map<String, Object>> findByHouseholdNo(@Param("no") String householdNo,
                                                @Param("year") String year);
}
