package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 就业信息台账：一人一行，按身份证关联 household。 */
@Data
public class EmploymentInfo {

    private Long id;
    private String idCard;

    private String employmentStatus;   // 已就业 / 未就业
    private String unemployedReason;   // 未就业原因（仅未就业时有值）
    private String workType;           // 就业方式：务工务农/单位职工/灵活就业/经商个体/参军/其他
    private String workArea;           // 就业区域：本地就业/外出务工
    private String industry;
    private String employer;
    private String occupation;
    private String region;             // 就业地点(省市县，/ 分隔)
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal monthlyIncome;
    private Integer socialSecurity;    // 是否缴纳社保：1是 0否
    private String remark;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 关联展示字段（JOIN household，非本表列）
    private String householdName;
    private String householdNo;
    private String groupName;
    private String contactPhone;
}
