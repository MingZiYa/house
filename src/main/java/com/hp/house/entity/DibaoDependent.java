package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 低保抚养人/赡养人（一人一条，关联户级表）。
 */
@Data
public class DibaoDependent {

    private Long id;

    /** 关联 dibao_household.householdId */
    private Long householdId;

    private String name;
    private String idCard;

    /** 与户主关系：子女 / 儿媳 / 女婿 / 兄弟姐妹 / 其他亲属 / 非亲属 */
    private String relation;

    /** 抚养人家庭情况：工作、收入、自身负担等 */
    private String familyInfo;

    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}