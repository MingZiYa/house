package com.hp.house.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 养老保险缴费流水（防扯皮/防遗忘）
 *
 * payment_type  缴费性质：正常 / 断档补缴 / 提档补差
 * payment_year  费款归属年度（这笔钱是哪一年的）
 * payer_name    谁出钱
 * handler_name  谁在 APP/银行上操作缴费
 * pay_date      什么时候交的
 */
@Data
public class PensionPayment {

    private Long recordId;
    private String idCard;
    private Integer paymentType;    // 1正常 2断档补缴 3提档补差
    private Integer paymentYear;
    private BigDecimal payAmount;
    private Integer payerType;      // 1本人 2亲属 3村集体 4社会资助
    private String payMethod;      // 付款方式：现金/微信转账/支付宝转账/银行卡/银行代扣/其他
    private String payerName;
    private String handlerName;
    private String payChannel;
    private LocalDate payDate;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // JOIN household 带出
    private String householdName;
    private String groupName;
}