// 文件: src/main/java/com/hp/house/entity/TekunInfo.java
package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class TekunInfo {

    private Long id;
    private String idCard;

    private String tekunType;
    private String careLevel;
    /** 审批日期（前端按年月录入，落库存当月 1 号） */
    private LocalDate approvalDate;
    private LocalDate endDate;
    private String tekunStatus;

    private BigDecimal monthlyAmount;
    private BigDecimal careAmount;
    private BigDecimal annualTotal;

    private String bankAccount;
    private String bankName;
    private String paymentMethod;

    private String guardianName;
    private String guardianPhone;
    private String guardianRelation;
    private String address;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    private String householdName;
    private String householdNo;
    private String groupName;

    /** 联系电话：来自住户信息表 household.phone，仅展示，不入库 */
    private String contactPhone;
}
