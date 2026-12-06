package com.hp.house.mapper;

import com.hp.house.entity.GaolingInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface GaolingInfoMapper {

    GaolingInfo findByIdCard(@Param("idCard") String idCard);
    List<GaolingInfo> findAll();
    List<GaolingInfo> findByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("status") String status, @Param("group") String group
    );
    List<GaolingInfo> findPage(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("status") String status, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("status") String status, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("status") String status, @Param("group") String group
    );
    int insert(GaolingInfo gaolingInfo);
    int update(GaolingInfo gaolingInfo);
    int deleteByIdCard(@Param("idCard") String idCard);

    /** 按 birth_date 实时刷新 age / age_category（跨业务年度纠偏，仅作用于 80 岁及以上在册记录） */
    int refreshAges();
}
