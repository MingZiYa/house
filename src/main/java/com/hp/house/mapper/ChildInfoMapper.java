package com.hp.house.mapper;

import com.hp.house.entity.ChildInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface ChildInfoMapper {

    ChildInfo findByIdCard(@Param("idCard") String idCard);
    List<ChildInfo> findAll();
    List<ChildInfo> findByConditions(
        @Param("keyword") String keyword, @Param("category") String category,
        @Param("status") String status, @Param("group") String group
    );
    List<ChildInfo> findPage(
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
    int insert(ChildInfo c);
    int update(ChildInfo c);
    int deleteByIdCard(@Param("idCard") String idCard);

    /** 超龄未退出预警：在册正常发放但身份证年龄已满 18 */
    List<Map<String, Object>> findAgeOutWarnings();
}
