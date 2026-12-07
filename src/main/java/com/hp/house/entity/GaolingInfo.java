// 文件: src/main/java/com/hp/house/entity/GaolingInfo.java
package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class GaolingInfo {

    private Long id;
    private String idCard;

    private String ageCategory;
    private LocalDate birthDate;
    // 年龄：根据身份证号自动计算后持久化
    private Integer age;
    private LocalDate approvalDate;
    private LocalDate endDate;
    private String gaolingStatus;

    private BigDecimal monthlyAmount;

    private String bankAccount;
    private String bankName;
    private String paymentCycle;

    private String address;
    private String contactPhone;

    private String healthStatus;
    private String livingStatus;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    private String householdName;
    private String householdNo;
    private String groupName;

    // ========== 申领表专用：家庭成员联系人（可手动选择/修改） ==========
    private String familyMemberName;
    private String familyMemberRelation;
    private String familyMemberIdCard;
}