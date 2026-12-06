package com.hp.house.mapper;

import org.apache.ibatis.annotations.Mapper;
import java.util.List;
import java.util.Map;

/** 跨模块「死亡人员仍享受待遇」预警：均以 household 死亡口径驱动，一人一行。 */
@Mapper
public interface DeathWarningMapper {
    List<Map<String, Object>> findDeadDibao();
    List<Map<String, Object>> findDeadTekun();
    List<Map<String, Object>> findDeadDisability();
    List<Map<String, Object>> findDeadSubsidy();
    List<Map<String, Object>> findDeadGaoling();
    List<Map<String, Object>> findDeadPension();
}
