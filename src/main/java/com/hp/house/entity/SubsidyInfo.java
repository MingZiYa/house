package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 残疾人两项补贴（生活补贴 + 护理补贴）台账，一人一行，按身份证号关联 household。
 */
@Data
public class SubsidyInfo {

    private Long id;
    private String idCard;

    // 残疾信息
    private String disabilityNo;
    private String disabilityCategory;
    private String disabilityLevel;

    // 生活补贴（联动 household.is_shenghuo，标签「生活补贴」）
    private BigDecimal livingAmount;
    private String livingStatus;
    private LocalDate livingApprovalDate;
    private LocalDate livingEndDate;

    // 护理补贴（联动 household.is_huli，标签「护理补贴」）
    private BigDecimal nursingAmount;
    private String nursingStatus;
    private LocalDate nursingApprovalDate;
    private LocalDate nursingEndDate;

    // 发放信息
    private String bankAccount;
    private String bankName;
    private String paymentCycle;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 关联展示字段（非 subsidy_info 列，JOIN household 带出）
    private String householdName;
    private String householdNo;
    private String groupName;
    private String contactPhone;
}
