package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDateTime;

/** 大学生信息台账：一人一行，按身份证关联 household。 */
@Data
public class StudentInfo {

    private Long id;
    private String idCard;

    private String region;          // 所在地区(省市县，/ 分隔)
    private String school;
    private String major;
    private String eduLevel;        // 专科/本科/研究生
    private String enrollYear;      // 入学年份
    private Integer studyLength;    // 学制(年)
    private String studyStatus;     // 在读/毕业/休学/退学
    private String graduateYear;    // 毕业年份

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 关联展示字段（非本表列，JOIN household）
    private String householdName;
    private String householdNo;
    private String groupName;
    private String contactPhone;
}
