package com.hp.house.mapper;

import com.hp.house.entity.PensionInsurance;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface PensionInsuranceMapper {

    PensionInsurance findByIdCard(@Param("idCard") String idCard);
    List<PensionInsurance> findAll();
    /**
     * verifyOutside / verifyCard：已由 Service 归一 —— null=不参与筛选；""=未核查（NULL 或空串）；其他=按值精确匹配。
     * typeShort：全称「城镇职工养老保险」去掉“养老保险”后的简称，兼容尚未迁移的历史简称数据。
     */
    List<PensionInsurance> findByConditions(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("typeShort") String typeShort,
        @Param("status") String status, @Param("group") String group,
        @Param("verifyOutside") String verifyOutside, @Param("verifyCard") String verifyCard
    );
    List<PensionInsurance> findPage(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("typeShort") String typeShort,
        @Param("status") String status, @Param("group") String group,
        @Param("verifyOutside") String verifyOutside, @Param("verifyCard") String verifyCard,
        @Param("sortColumn") String sortColumn, @Param("sortDir") String sortDir,
        @Param("offset") int offset, @Param("size") int size
    );
    long countByConditions(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("typeShort") String typeShort,
        @Param("status") String status, @Param("group") String group,
        @Param("verifyOutside") String verifyOutside, @Param("verifyCard") String verifyCard
    );
    Map<String, Object> summaryByConditions(
        @Param("keyword") String keyword, @Param("year") String year,
        @Param("type") String type, @Param("typeShort") String typeShort,
        @Param("status") String status, @Param("group") String group,
        @Param("verifyOutside") String verifyOutside, @Param("verifyCard") String verifyCard
    );
    int insert(PensionInsurance pensionInsurance);
    int update(PensionInsurance pensionInsurance);
    int deleteByIdCard(@Param("idCard") String idCard);

    /**
     * 养老待遇申领预警（按「月」判定，不按日）：
     * monthsLater = 满60的年月 与 当前年月 的月差；≤ horizonMonths 即纳入预警，
     * 其中 monthsLater &lt; 0 为「超期未办」，同样返回；状态为「待遇申领」尚在办理中，仍保留在预警内。
     */
    List<Map<String, Object>> findUpcoming60Birthday(@Param("horizonMonths") int horizonMonths);

    /** 申领/发放前置校验数据：当前状态 + 出生年 + 最低年限 + 已缴年限 + 距满60月差 + 手工核查标记 + 排除标记数 */
    Map<String, Object> findApplyCheck(@Param("id") Long id);

    /** 手工核查标记：外地参保核查 + 社保卡核查，按主键写入并盖时间戳 */
    int updateVerifyById(@Param("id") Long id,
                         @Param("verifyOutside") String verifyOutside,
                         @Param("verifyCard") String verifyCard);

    /** 手工核定单条记录的基本金额 + 标准生效月（trace 为空则不追加备注） */
    int markBasicById(@Param("id") Long id,
                      @Param("basicAmount") java.math.BigDecimal basicAmount,
                      @Param("effectiveMonth") String effectiveMonth,
                      @Param("trace") String trace);

    /** 按主键精确流转一条年度记录（避免 WHERE id_card 误改同人其他年度） */
    int updateStatusById(@Param("id") Long id, @Param("status") String status,
                         @Param("startDate") java.time.LocalDate startDate);

    /** 发放：按主键一次性写入状态 + 账户 + 待遇金额 + 起始日期 + 适用标准月 */
    int payOutById(@Param("id") Long id, @Param("status") String status,
                   @Param("rec") PensionInsurance rec,
                   @Param("startDate") java.time.LocalDate startDate,
                   @Param("effectiveMonth") String effectiveMonth);

    /** 基础金调标影响面统计（预览用，不落库） */
    Map<String, Object> summaryAdjustBasic(@Param("basicAmount") java.math.BigDecimal basicAmount,
                                           @Param("group") String group,
                                           @Param("allYears") boolean allYears);

    /** 基础金批量调标：个人金额不变，月待遇 = 新标准 + 个人 */
    int adjustBasicAmount(@Param("basicAmount") java.math.BigDecimal basicAmount,
                          @Param("effectiveMonth") String effectiveMonth,
                          @Param("group") String group,
                          @Param("allYears") boolean allYears);
}
