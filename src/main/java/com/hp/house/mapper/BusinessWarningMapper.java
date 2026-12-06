package com.hp.house.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/** 业务待办预警：超龄享高龄 / 大学生误就业 / 待遇过期未停 */
@Mapper
public interface BusinessWarningMapper {

    Map<String, Object> summary();

    List<Map<String, Object>> findDetail(@Param("type") String type);
}
