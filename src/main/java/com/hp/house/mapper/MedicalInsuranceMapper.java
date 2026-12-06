package com.hp.house.mapper;

import com.hp.house.entity.MedicalInsurance;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/**
 * 医保信息Mapper接口
 *
 * @author house
 * @since 1.0.0
 */
@Mapper
public interface MedicalInsuranceMapper {

    /**
     * 根据身份证号查询医保信息
     */
    MedicalInsurance findByIdCard(@Param("idCard") String idCard);

    /**
     * 根据主键ID查询单条记录
     */
    MedicalInsurance findById(@Param("id") Long id);

    /**
     * 查询某人的全部年度参保记录
     */
    List<MedicalInsurance> listByIdCard(@Param("idCard") String idCard);

    /**
     * 查询所有医保信息
     */
    List<MedicalInsurance> findAll();

    /**
     * 多条件查询医保信息
     * latestOnly=false 时保留全部逐年台账(导出场景);true 时按人折叠到最新年度(与 findPage 语义对齐)。
     */
    List<MedicalInsurance> findByConditions(
        @Param("keyword") String keyword,
        @Param("year") String year,
        @Param("type") String type,
        @Param("status") String status,
        @Param("group") String group,
        @Param("latestOnly") boolean latestOnly
    );

    List<MedicalInsurance> findPage(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("status") String status,
        @Param("group") String group,
        @Param("latestOnly") boolean latestOnly,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );

    long countByConditions(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("status") String status,
        @Param("group") String group,
        @Param("latestOnly") boolean latestOnly
    );

    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("status") String status,
        @Param("group") String group,
        @Param("latestOnly") boolean latestOnly
    );

    /** 某参保年度概览统计（人次、类型分布、缴费/补贴合计、在册人口） */
    Map<String, Object> summaryByYear(@Param("year") String year);

    /** 组别参保率排行：返回每组的 insuredCount/population/activeCount/paymentTotal/subsidyTotal */
    List<Map<String, Object>> summaryByGroup(@Param("year") String year);

    /** 参保单位维度统计：每个 insurance_company 的参保人数/缴费/补贴 */
    List<Map<String, Object>> summaryByCompany(@Param("year") String year);

    /** 年度×险种交叉表：近 N 年每年的 workerActive/residentActive/paymentTotal */
    List<Map<String, Object>> yearTypeCross(@Param("startYear") int startYear, @Param("endYear") int endYear);

    /** 某年度居民正常参保的完整名单，用于 YoY 对比 */
    List<Map<String, Object>> findResidentParticipants(@Param("year") String year);

    /** 按年聚合的参保趋势（只返回有数据的年份，空档由 Service 补零） */
    List<Map<String, Object>> trendByYear(@Param("dim") String dim,
                                          @Param("startYear") int startYear,
                                          @Param("endYear") int endYear,
                                          @Param("type") String type,
                                          @Param("status") String status,
                                          @Param("group") String group);

    /** 单年度内按「参保日期」逐日分布（statDate 为 NULL 的那组 = 无缴费日期，单独处理） */
    List<Map<String, Object>> trendByDay(@Param("year") String year, @Param("by") String by,
                                         @Param("type") String type, @Param("status") String status,
                                         @Param("group") String group);

    List<Map<String, Object>> trendByMonth(@Param("year") String year, @Param("by") String by,
                                           @Param("type") String type, @Param("status") String status,
                                           @Param("group") String group);

    /**
     * 插入医保信息
     */
    int insert(MedicalInsurance medicalInsurance);

    /**
     * 更新医保信息
     */
    int update(MedicalInsurance medicalInsurance);

    /**
     * 按主键ID更新单条记录
     */
    int updateById(MedicalInsurance medicalInsurance);

    /**
     * 根据身份证号删除
     */
    int deleteByIdCard(@Param("idCard") String idCard);

    /**
     * 按主键ID删除单条记录
     */
    int deleteById(@Param("id") Long id);
}