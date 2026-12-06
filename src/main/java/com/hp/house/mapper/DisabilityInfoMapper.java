package com.hp.house.mapper;

import com.hp.house.entity.DisabilityInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface DisabilityInfoMapper {

    DisabilityInfo findByIdCard(@Param("idCard") String idCard);
    List<DisabilityInfo> findAll();
    List<DisabilityInfo> findByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("status") String status, @Param("group") String group
    );
    List<DisabilityInfo> findPage(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("status") String status, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("status") String status, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("status") String status, @Param("group") String group
    );
    int insert(DisabilityInfo d);
    int update(DisabilityInfo d);
    int deleteByIdCard(@Param("idCard") String idCard);
}
