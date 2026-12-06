package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 低保户级信息（一户一条）。
 * 通过 headIdCard 关联 DibaoInfo.dibaoHeadIdCard。
 */
@Data
public class DibaoHousehold {

    private Long householdId;

    /** 低保户主身份证（= DibaoInfo.dibaoHeadIdCard，唯一关联键） */
    private String headIdCard;
    private String headName;

    // ---------- 证件与类别 ----------
    private String dibaoNo;
    private String dibaoType;       // 农村低保 / 城市低保
    private String dibaoCategory;   // 整户保 / 单人保 / 低保边缘户
    private String dibaoStatus;     // 正常 / 停保 / 审核中

    // ---------- 审批与发放 ----------
    private LocalDate approvalDate;
    private LocalDate endDate;
    private BigDecimal monthlyAmount;
    private BigDecimal annualAmount;
    private String paymentMethod;

    // ---------- 银行 ----------
    private String bankAccount;
    private String bankName;

    // ---------- 🆕 申请理由 ----------
    private String applyReason;

    // ---------- 登记 ----------
    private Integer householdSize;
    private BigDecimal perCapitaIncome;
    private String address;

    // ---------- 管理 ----------
    private String manageDept;
    private String workerName;
    private String workerPhone;
    private String remark;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // ---------- 派生字段（不入库，Mapper XML 的 listPaged 里算） ----------
    /** 总成员数（含停保/边缘户） */
    private Integer memberCount;
    /** 🆕 在保人数：排除停保、低保边缘户 */
    private Integer activeMemberCount;
    /** 🆕 整户月金额合计（只算在保成员） */
    private java.math.BigDecimal memberTotalAmount;
    /** 户主组别：从 household 表 */
    private String groupName;
}