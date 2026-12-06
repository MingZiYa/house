package com.hp.house.mapper;

import com.hp.house.entity.DibaoDependent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface DibaoDependentMapper {

    List<DibaoDependent> findByHouseholdId(@Param("householdId") Long householdId);

    DibaoDependent findById(@Param("id") Long id);

    int insert(DibaoDependent d);

    int update(DibaoDependent d);

    int deleteById(@Param("id") Long id);

    int deleteByHouseholdId(@Param("householdId") Long householdId);
}