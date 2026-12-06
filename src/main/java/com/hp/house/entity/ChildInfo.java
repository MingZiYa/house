package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 困境儿童保障：孤儿 + 事实无人抚养儿童，一人一行，按身份证关联 household。 */
@Data
public class ChildInfo {

    private Long id;
    private String idCard;

    private String childCategory;
    private String parentsSituation;
    private String fosterType;
    private String guardianName;
    private String guardianPhone;
    private LocalDate approvalDate;
    private BigDecimal subsidyStandard;
    private String subsidyStatus;
    private LocalDate exitDate;

    private String schoolStatus;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 关联展示字段（非本表列，JOIN household）
    private String householdName;
    private String householdNo;
    private String groupName;
    private String contactPhone;

    // 派生（非本表列，JOIN dibao_info 在册行）：本人低保月补 / 实际发放=max(0,补贴标准-低保月补)
    private BigDecimal dibaoMonthly;
    private BigDecimal actualAmount;
}
