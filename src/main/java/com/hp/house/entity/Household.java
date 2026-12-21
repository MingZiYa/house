package com.hp.house.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.time.LocalDate;

/**
 * 住户信息实体类
 * 对应数据库表: household
 *
 * @author house
 * @since 1.0.0
 */
@Data
public class Household {

    /** 主键ID，自增 */
    private Long id;

    // ========== 基础信息 ==========

    /** 户号，唯一标识一个家庭 */
    private String householdNo;

    /** 姓名 */
    private String name;

    /** 与户主关系（如：户主、配偶、子女等） */
    private String relation;

    /** 性别（男/女） */
    private String gender;

    /** 年龄（快照字段，不再写入；getAge() 动态计算覆盖） */
    private Integer age;

    /** 出生日期（权威字段，年龄由它动态计算；新生儿无身份证也能存） */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate birthDate;

    /** 组别（如：一组、二组等） */
    private String group;

    // ========== 住址（结构化分列存储；展示/导出用派生 fullAddress） ==========

    /** 省市县（区划级联串，'/' 分隔，仅用于前端回显） */
    private String region;

    /** 街道 / 镇 / 乡 */
    private String town;

    /** 详细地址（村组 / 门牌等） */
    private String detail;

    // ========== 联系信息 ==========

    /** 手机号码 */
    private String phone;

    /** 身份证号 */
    private String idCard;

    // ========== 状态信息 ==========

    /** 状态（正常/异常/死亡等） */
    private String status;

    /** 备注信息 */
    private String remark;

    /** 死亡日期（如果状态为死亡） */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate deathDate;

    /** 参保类型（职工医保/居民医保等） */
    private String insuranceType;

    // ========== 角色标识（12个布尔字段） ==========

    /** 是否低保（0-否，1-是） */
    private Integer isDibao;

    /** 是否低边（0-否，1-是） */
    private Integer isDibian;

    /** 是否特困（0-否，1-是） */
    private Integer isTekun;

    /** 是否重残（0-否，1-是） */
    private Integer isZhongcan;

    /** 是否退役军人（0-否，1-是） */
    private Integer isTuiyiren;

    /** 是否党员（0-否，1-是） */
    private Integer isDangyuan;

    /** 是否脱贫户（0-否，1-是） */
    private Integer isTuopinhu;

    /** 是否监测户（0-否，1-是） */
    private Integer isJiancehu;

    /** 是否高龄补贴（0-否，1-是） */
    private Integer isGaoling;

    /** 是否养老待遇（0-否，1-是） */
    private Integer isYanglao;

    /** 是否护理补贴（0-否，1-是） */
    private Integer isHuli;

    /** 是否生活补贴（0-否，1-是） */
    private Integer isShenghuo;

    /** 是否孤儿（0-否，1-是） */
    private Integer isGuer;

    /** 是否事实无人抚养儿童（0-否，1-是） */
    private Integer isWfry;

    /** 是否大学生（在读）（0-否，1-是） */
    private Integer isCollege;

    /** 是否已就业（0-否，1-是） */
    private Integer isEmployed;

    // ========== 角色标签 ==========

    /** 身份标签（多个标签用逗号分隔，如：低保,特困,退役军人） */
    private String roles;

    // ========== 低保反推字段（来自 dibao_info，非 household 表列，仅查询展示，不参与写入） ==========

    /** 保障身份：整户保 / 单人保 / 低保边缘户 —— 决定前端展示「低保」还是「底边」 */
    private String dibaoCategory;

    /** 保障状态：正常 / 停保 / 暂停 —— 停保则不显示标签 */
    private String dibaoStatus;

    // ========== 户主反查字段（非 household 表列，仅查询展示，不参与写入） ==========

    /** 该「户号」对应的户主姓名：由 relation 命中户主关键字的成员反查得到 */
    private String headName;

    // ========== 派生只读：覆盖 age getter，统一动态计算 ==========

    /**
     * 统一实时年龄计算入口，调用方零改动：
     *  1. birth_date 有值 → Period.between 精确周岁（新生儿没身份证也能算）
     *  2. birth_date 空 但 idCard 合法 → IdCardAgeUtil 从身份证号推
     *  3. 都没有 → 兜底数据库 age 快照（兼容老数据）
     */
    public Integer getAge() {
        if (birthDate != null) {
            int a = java.time.Period.between(birthDate, LocalDate.now()).getYears();
            return (a >= 0 && a <= 150) ? a : null;
        }
        Integer fromCard = com.hp.house.util.IdCardAgeUtil.age(this.idCard);
        if (fromCard != null) return fromCard;
        return this.age;
    }

    /** 完整住址（派生只读，不入库）：省市区(去掉'/') + 镇乡街道 + 详细地址，供展示与导出 */
    public String getFullAddress() {
        String r = region == null ? "" : region.replace("/", "");
        String t = town == null ? "" : town.trim();
        String d = detail == null ? "" : detail.trim();
        String full = (r + t + d).trim();
        return full.isEmpty() ? null : full;
    }
}