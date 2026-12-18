package com.hp.house.mapper;

import com.hp.house.entity.BirthCertificate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface BirthCertificateMapper {

    BirthCertificate findById(@Param("id") Long id);

    /** 按出生证号查找（导入时查重用） */
    BirthCertificate findByBirthNo(@Param("birthNo") String birthNo);

    /** 按身份证号查找 */
    BirthCertificate findByIdCard(@Param("idCard") String idCard);

    /** 兜底查重：户号 + 姓名 + 出生日期 */
    BirthCertificate findByHouseholdNoAndNameAndBirth(
            @Param("householdNo") String householdNo,
            @Param("childName") String childName,
            @Param("birthDate") java.time.LocalDate birthDate);

    List<BirthCertificate> findByConditions(
        @Param("keyword") String keyword,
        @Param("group") String group,
        @Param("year") Integer year,
        @Param("month") Integer month
    );

    List<BirthCertificate> findPage(
        @Param("keyword") String keyword,
        @Param("group") String group,
        @Param("year") Integer year,
        @Param("month") Integer month,
        @Param("sortDir") String sortDir,
        @Param("offset") int offset,
        @Param("size") int size
    );

    long countByConditions(
        @Param("keyword") String keyword,
        @Param("group") String group,
        @Param("year") Integer year,
        @Param("month") Integer month
    );

    /** 统计：总数 / 本年度 / 本月 / 男 / 女 */
    Map<String, Object> summary();

    int insert(BirthCertificate b);
    int update(BirthCertificate b);
    int deleteById(@Param("id") Long id);
}