// 文件: src/main/java/com/hp/house/entity/DibaoInfo.java
package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 低保信息：一人一行。
 * 归类依据 = dibaoHeadIdCard（低保户主身份证），同户成员共用同一个值，不依赖居民表的户籍户号。
 * 户级字段只在「户主行」（idCard == dibaoHeadIdCard）写值，成员行恒为 NULL，展示时由 SQL 自连接带出。
 */
@Data
public class DibaoInfo {

    private Long id;
    private String idCard;

    /** 低保户主身份证：同户共用，归类唯一依据（可以不是户籍户主） */
    private String dibaoHeadIdCard;

    /** 与保障户主的关系（人员级）：本人/配偶/子女/父母/兄弟姐妹/祖父母/外祖父母/孙子女/其他 */
    private String relationToHead;

    /** 低保类别：农村低保 / 城市低保（户级） */
    private String dibaoType;

    /** 保障身份：整户保 / 单人保 / 低保边缘户（户级；后两者不享受户级金额，金额留空即可） */
    private String dibaoCategory;

    /** 审批日期（户级） */
    private LocalDate approvalDate;

    /** 停保日期（户级） */
    private LocalDate endDate;

    /** 保障状态：正常 / 停保 / 审核中（户级，整户一致） */
    private String dibaoStatus;

    // ========== 以下全部为户级字段：只有户主行写值 ==========

    /** 户月保障金（单人保/低保边缘户一般为空） */
    private BigDecimal monthlyAmount;

    /** 户年保障金 */
    private BigDecimal annualAmount;

    /** 保障人数 */
    private Integer householdSize;

    /** 家庭人均收入 */
    private BigDecimal perCapitaIncome;

    private String bankAccount;
    private String bankName;
    private String paymentMethod;
    private String manageDept;
    private String workerName;
    private String workerPhone;
    private String address;

    // ========== 人员级 ==========

    /** 本人备注 */
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // ========== 派生字段（不入库） ==========

    /** 本人姓名（household.name） */
    private String householdName;

    /** 本人手机号（取自 household.phone，只读展示） */
    private String householdPhone;

    /** 组别（household.group_name） */
    private String groupName;

    /** 保障户主姓名 */
    private String dibaoHeadName;

    /** 本行是否户主行：idCard == dibaoHeadIdCard */
    private Boolean headRow;
}