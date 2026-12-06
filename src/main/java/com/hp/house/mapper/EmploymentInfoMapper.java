package com.hp.house.mapper;

import com.hp.house.entity.EmploymentInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface EmploymentInfoMapper {

    EmploymentInfo findById(@Param("id") Long id);
    EmploymentInfo findByIdCard(@Param("idCard") String idCard);
    List<EmploymentInfo> listByIdCard(@Param("idCard") String idCard);
    List<EmploymentInfo> findAll();
    List<EmploymentInfo> findByConditions(
        @Param("keyword") String keyword, @Param("status") String status,
        @Param("workType") String workType, @Param("group") String group
    );
    List<EmploymentInfo> findPage(
        @Param("keyword") String keyword, @Param("status") String status,
        @Param("workType") String workType, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("status") String status,
        @Param("workType") String workType, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("status") String status,
        @Param("workType") String workType, @Param("group") String group
    );

    /** 就业分析页取数：只拉统计要用的列，避免把整行台账搬进内存 */
    List<EmploymentInfo> listForAnalysis(@Param("group") String group);

    /**
     * 本县区划的兜底来源：户籍区划的出现众数（多数派即本村居民所属的省/市/县）。
     * 查的是 household 表 —— 本 mapper 已与该表 JOIN，且仅就业分析用，故不另立 HouseholdMapper 方法。
     */
    String findTopHouseholdRegion();

    int insert(EmploymentInfo e);
    int updateById(EmploymentInfo e);
    int deleteById(@Param("id") Long id);
}
