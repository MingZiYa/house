package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 医保信息实体类
 * 对应数据库表: medical_insurance
 *
 * @author house
 * @since 1.0.0
 */
@Data
public class MedicalInsurance {

    /** 主键ID */
    private Long id;

    /** 身份证号（关联household.id_card） */
    private String idCard;

    // ========== 基本信息 ==========

    /** 参保年度（如：2024年度） */
    private String insuranceYear;

    /** 参保日期 */
    private LocalDate insuranceDate;

    /** 医保类型（职工医保/居民医保） */
    private String insuranceType;

    /** 参保状态（正常参保/暂停参保/已注销） */
    private String insuranceStatus;

    // ========== 金额信息 ==========

    /** 缴费金额（年缴费） */
    private BigDecimal paymentAmount;

    /** 已缴费年限 */
    private Integer paymentYears;

    // ========== 参保信息 ==========

    /** 参保地址 */
    private String insuranceAddress;

    /** 参保单位（职工医保适用） */
    private String insuranceCompany;

    /** 年度报销限额 */
    private BigDecimal annualLimit;

    /** 政府补贴金额 */
    private BigDecimal subsidyAmount;

    // ========== 其他信息 ==========

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    // ========== 关联字段（用于显示） ==========

    /** 住户姓名（非数据库字段，用于显示） */
    private String householdName;

    /** 所属户主姓名（非数据库字段，由同户户主行反查得到，用于显示） */
    private String headName;

    /** 户号（非数据库字段，用于显示） */
    private String householdNo;

    /** 组别（非数据库字段，用于显示） */
    private String groupName;
}
