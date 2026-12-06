package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 持证残疾人名单：一人一行，残疾事实的权威来源；按身份证关联 household。 */
@Data
public class DisabilityInfo {

    private Long id;
    private String idCard;

    private String disabilityNo;
    private String disabilityCategory;
    private String disabilityLevel;
    private LocalDate certificateDate;
    private LocalDate validityEnd;
    private String certifyStatus;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 关联展示字段（非本表列，JOIN household）
    private String householdName;
    private String householdNo;
    private String groupName;
    private String contactPhone;
}
