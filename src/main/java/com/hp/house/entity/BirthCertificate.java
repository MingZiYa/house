package com.hp.house.entity;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 新生儿出生医学证明管理。关联 household 用 household_no（新生儿没身份证时）；
 *  后来办了身份证填 id_card，可自动联动 household 表。 */
@Data
public class BirthCertificate {

    private Long id;

    // ========== 关联 ==========
    /** 户号（新生儿无身份证时用这个关联 household） */
    private String householdNo;
    /** 身份证号（办好后填入，自动联动 household） */
    private String idCard;

    // ========== 新生儿基本信息 ==========
    /** 新生儿姓名 */
    private String childName;
    /** 性别：男 / 女 */
    private String gender;
    /** 出生日期 */
    private LocalDate birthDate;
    /** 出生医学证明编号 */
    private String birthNo;
    /** 出生医院 */
    private String birthHospital;

    // ========== 父母信息 ==========
    private String fatherName;
    private String fatherIdcard;
    private String motherName;
    private String motherIdcard;

    // ========== 附加 ==========
    /** 组别 */
    private String groupName;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}