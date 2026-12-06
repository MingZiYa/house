package com.hp.house.mapper;

import com.hp.house.entity.TekunInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface TekunInfoMapper {

    TekunInfo findByIdCard(@Param("idCard") String idCard);
    List<TekunInfo> findAll();
    List<TekunInfo> findByConditions(
        @Param("keyword") String keyword, @Param("type") String type,
        @Param("careLevel") String careLevel, @Param("status") String status,
        @Param("group") String group
    );
    List<TekunInfo> findPage(
        @Param("keyword") String keyword, @Param("type") String type,
        @Param("careLevel") String careLevel, @Param("status") String status, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("type") String type,
        @Param("careLevel") String careLevel, @Param("status") String status, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("type") String type,
        @Param("careLevel") String careLevel, @Param("status") String status, @Param("group") String group
    );
    int insert(TekunInfo tekunInfo);
    int update(TekunInfo tekunInfo);
    int deleteByIdCard(@Param("idCard") String idCard);
}
