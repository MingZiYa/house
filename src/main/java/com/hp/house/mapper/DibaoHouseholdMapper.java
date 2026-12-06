package com.hp.house.mapper;

import com.hp.house.entity.DibaoHousehold;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface DibaoHouseholdMapper {

    /** 按户主身份证查户（最常用，关联键） */
    DibaoHousehold findByHeadIdCard(@Param("headIdCard") String headIdCard);

    DibaoHousehold findById(@Param("householdId") Long householdId);

    /** 分页查户（带成员数、组别派生字段） */
    List<DibaoHousehold> listPaged(@Param("keyword") String keyword,
                                   @Param("status") String status,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    int countPaged(@Param("keyword") String keyword,
                   @Param("status") String status);

    /** 导出用：全量查（无 LIMIT），跟 listPaged 同 SQL */
    List<DibaoHousehold> listAll(@Param("keyword") String keyword,
                                 @Param("status") String status);

    int insert(DibaoHousehold h);

    int update(DibaoHousehold h);

    int deleteById(@Param("householdId") Long householdId);
}