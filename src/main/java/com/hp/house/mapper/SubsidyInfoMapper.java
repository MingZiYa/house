package com.hp.house.mapper;

import com.hp.house.entity.SubsidyInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface SubsidyInfoMapper {

    SubsidyInfo findByIdCard(@Param("idCard") String idCard);
    List<SubsidyInfo> findAll();
    List<SubsidyInfo> findByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("group") String group, @Param("kind") String kind
    );
    List<SubsidyInfo> findPage(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("group") String group, @Param("kind") String kind,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("group") String group, @Param("kind") String kind
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("level") String level, @Param("group") String group, @Param("kind") String kind
    );
    int insert(SubsidyInfo subsidyInfo);
    int update(SubsidyInfo subsidyInfo);
    int deleteByIdCard(@Param("idCard") String idCard);

    /** 应享未享预警：生活漏办 / 护理漏办 */
    List<Map<String, Object>> findLivingMissing();
    List<Map<String, Object>> findNursingMissing();
}
