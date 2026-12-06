package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 养老保险信息实体类
 * 对应数据库表: pension_insurance
 *
 * @author house
 * @since 1.0.0
 */
@Data
public class PensionInsurance {

    /** 主键ID */
    private Long id;

    /** 身份证号（关联household.id_card） */
    private String idCard;

    // ========== 基本信息 ==========

    /** 参保年度 */
    private String insuranceYear;

    /** 养老保险类型（城镇职工/城乡居民） */
    private String insuranceType;

    /** 社保卡号 */
    private String insuranceNo;

    /** 参保状态（正常缴费/待遇申领/待遇人员/暂停缴费/暂停待遇/外地已领/异地领取/职工待遇） */
    private String insuranceStatus;

    // ========== 申领手工核查（待遇申领前置条件，经办人标记） ==========

    /** 外地参保核查（手工标记）：未参保 / 已参保；NULL=未核查 */
    private String verifyOutside;

    /** 社保卡核查（手工标记）：正常 / 异常 / 未办理；NULL=未核查 */
    private String verifyCard;

    /** 最近一次手工核查标记时间 */
    private LocalDateTime verifyTime;

    // ========== 缴费信息 ==========

    /** 缴费金额（年缴费） */
    private BigDecimal paymentAmount;

    /** 已缴费年限 */
    private Integer paymentYears;

    /** 累计缴费金额 */
    private BigDecimal totalPayment;

    /** 基本金额（政府基础养老金部分） */
    private java.math.BigDecimal basicAmount;

    /** 该条记录适用的基础养老金标准生效年月（yyyy-MM），调标/发放时写入 */
    private String basicEffectiveMonth;

    /** 个人金额（个人账户养老金，月发） */
    private BigDecimal personalAmount;

    // ========== 领取信息 ==========

    /** 月领取金额（养老金）；语义：基本金额 + 个人金额，由后端 Service 强制维护 */
    private BigDecimal monthlyAmount;

    /** 领取开始日期 */
    private LocalDate startDate;

    /** 已领取年限 */
    private Integer receiveYears;

    // ========== 参保信息 ==========

    /** 参保地址 */
    private String insuranceAddress;

    /** 参保单位（职工养老保险适用） */
    private String insuranceCompany;

    /** 职工待遇是否享受医保：1=是 0=否（仅城镇职工/职工待遇人员有意义，用于向医保台账同步职工医保） */
    private Integer hasMedical;

    // ========== 账户信息 ==========

    /** 个人账户本金 */
    private BigDecimal accountPrincipal;

    /** 个人账户利息 */
    private BigDecimal accountInterest;

    /** 个人账户余额；语义：本金 + 利息，由后端 Service 强制维护 */
    private BigDecimal personalAccount;

    /** 缴费基数 */
    private BigDecimal basePayment;

    // ========== 特殊信息 ==========

    /** 是否贫困户 */
    private String isPoverty;

    /** 是否低保户 */
    private String isLowIncome;

    /** 政府补贴金额 */
    private BigDecimal subsidyAmount;

    // ========== 其他信息 ==========

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    // ========== 关联字段 ==========

    private String householdName;
    private String householdNo;
    private String groupName;
}
