package com.hp.house.mapper;

import com.hp.house.entity.DibaoElectric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface DibaoElectricMapper {

    /** 一户一条，按 householdId 唯一 */
    DibaoElectric findByHouseholdId(@Param("householdId") Long householdId);

    /** 🆕 批量查（导出用，避免 N+1） */
    List<DibaoElectric> findByHouseholdIds(@Param("ids") List<Long> ids);

    DibaoElectric findById(@Param("id") Long id);

    int insert(DibaoElectric e);

    int update(DibaoElectric e);

    int deleteById(@Param("id") Long id);
}