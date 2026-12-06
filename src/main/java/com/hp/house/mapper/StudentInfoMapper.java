package com.hp.house.mapper;

import com.hp.house.entity.StudentInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface StudentInfoMapper {

    StudentInfo findById(@Param("id") Long id);
    List<StudentInfo> listByIdCard(@Param("idCard") String idCard);
    List<StudentInfo> findAll();
    List<StudentInfo> findByConditions(
        @Param("keyword") String keyword, @Param("eduLevel") String eduLevel,
        @Param("status") String status, @Param("group") String group
    );
    List<StudentInfo> findPage(
        @Param("keyword") String keyword, @Param("eduLevel") String eduLevel,
        @Param("status") String status, @Param("group") String group,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("eduLevel") String eduLevel,
        @Param("status") String status, @Param("group") String group
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("eduLevel") String eduLevel,
        @Param("status") String status, @Param("group") String group
    );
    int insert(StudentInfo s);
    int updateById(StudentInfo s);
    int deleteById(@Param("id") Long id);

    /** 同一人只保留一条在读：把除 keepId 外的其它在读行置为毕业（毕业年份=入学+学制） */
    int demoteOtherInSchool(@Param("idCard") String idCard, @Param("keepId") Long keepId);

    /** 毕业预警：某学历阶段在读且入学已满 4 年 */
    List<Map<String, Object>> findGraduateWarnings();
}