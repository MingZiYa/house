package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 低保户电费号（一户一条，householdId 唯一）。
 */
@Data
public class DibaoElectric {

    private Long id;

    /** 关联 dibao_household.householdId（一户唯一） */
    private Long householdId;

    private String ownerName;
    private String ownerIdCard;
    private String electricNo;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}