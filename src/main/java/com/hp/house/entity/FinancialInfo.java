package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 金融信息实体类（存折/银行卡）
 * 对应数据库表: financial_info
 *
 * @author house
 * @since 1.0.0
 */
@Data
public class FinancialInfo {

    /** 主键ID */
    private Long id;

    /** 身份证号（关联household.id_card） */
    private String idCard;

    // ========== 账户基本信息 ==========

    /** 银行名称 */
    private String bankName;

    /** 银行账号（存折号/银行卡号） */
    private String bankAccount;

    /** 账户类型（存折/银行卡/社保卡） */
    private String accountType;

    /** 账户状态（正常/冻结/注销） */
    private String accountStatus;

    // ========== 金额信息 ==========

    /** 账户余额 */
    private BigDecimal balance;

    /** 月收入（如养老金、低保金） */
    private BigDecimal monthlyIncome;

    /** 月支出 */
    private BigDecimal monthlyExpense;

    // ========== 账户详情 ==========

    /** 开户日期 */
    private LocalDate openDate;

    /** 开户支行 */
    private String openBranch;

    /** 卡类型（借记卡/信用卡/存折） */
    private String cardType;

    // ========== 关联信息 ==========

    /** 补贴类型（低保金/养老金/其他） */
    private String subsidyType;

    /** 补贴金额 */
    private BigDecimal subsidyAmount;

    /** 补贴发放日期 */
    private LocalDate subsidyDate;

    // ========== 其他信息 ==========

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    // ========== 关联字段 ==========

    private String householdName;
    private String householdNo;
    private String groupName;
}
