package com.hp.house.mapper;

import com.hp.house.entity.FinancialInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface FinancialInfoMapper {

    List<FinancialInfo> findByIdCard(@Param("idCard") String idCard);
    List<FinancialInfo> findAll();
    List<FinancialInfo> findByConditions(
        @Param("keyword") String keyword, @Param("bank") String bank,
        @Param("type") String type, @Param("status") String status, @Param("group") String group
    );
    List<FinancialInfo> findPage(
        @Param("keyword") String keyword, @Param("bank") String bank,
        @Param("type") String type, @Param("status") String status, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("bank") String bank,
        @Param("type") String type, @Param("status") String status, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("bank") String bank,
        @Param("type") String type, @Param("status") String status, @Param("group") String group
    );
    int insert(FinancialInfo financialInfo);
    int update(FinancialInfo financialInfo);
    int deleteById(@Param("id") Long id);
}
