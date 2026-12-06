package com.hp.house.entity;

import java.time.LocalDateTime;

public class ProofTemplate {
    private Long id;
    private String name;        // 模板名称
    private String proofType;   // 关联证明类型 key
    private String typeLabel;   // 类型中文名（如"误工证明"）
    private String body;        // 正文模板（支持 {姓名} {身份证} {性别} {组别}）
    private String unit;        // 默认开具单位
    private Integer sortOrder;
    private LocalDateTime createTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProofType() { return proofType; }
    public void setProofType(String proofType) { this.proofType = proofType; }
    public String getTypeLabel() { return typeLabel; }
    public void setTypeLabel(String typeLabel) { this.typeLabel = typeLabel; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}