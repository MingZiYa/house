package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 证明开具记录
 */
@Data
public class ProofRecord {
    private Long id;
    /** 证明编号：ZF + 年月日 + 4位序号 */
    private String proofNo;
    /** 证明类型 key（fenhu/dibao...） */
    private String proofType;
    /** 被证明人姓名 */
    private String personName;
    /** 被证明人身份证 */
    private String idCard;
    /** 被证明人组别 */
    private String personGroup;
    /** 正文内容（纯文本，支持换行） */
    private String content;
    /** 开具单位 */
    private String unit;
    /** 开具日期（yyyy-MM-dd） */
    private String issueDate;
    /** 开具人/操作员 */
    private String operator;
    /** 样式配置 JSON（标题/正文/落款的字体字号间距等） */
    private String styleJson;
    private LocalDateTime createTime;
}