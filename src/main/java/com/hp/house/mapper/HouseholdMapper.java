package com.hp.house.mapper;

import com.hp.house.entity.Household;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 住户信息 Mapper 接口
 * 提供数据库 CRUD 操作
 *
 * @author house
 * @since 1.0.0
 */
@Mapper
public interface HouseholdMapper {

    /**
     * 查询所有住户记录
     *
     * @return 住户列表
     */
    List<Household> findAll();

    /**
     * 根据姓名或身份证号模糊查询
     *
     * @param keyword 搜索关键词（姓名、身份证号或手机号）
     * @return 匹配的住户列表
     */
    List<Household> findByNameOrIdCard(@Param("keyword") String keyword);

    /**
     * 根据多条件组合查询
     *
     * @param keyword 搜索关键词（可选）
     * @param group 组别筛选（可选）
     * @param role 身份筛选（可选）
     * @param status 状态筛选（可选）
     * @return 符合条件的住户列表
     */
    List<Household> findByConditions(@Param("keyword") String keyword,
                                     @Param("group") String group,
                                     @Param("role") String role,
                                     @Param("status") String status,
                                     @Param("ins") String ins);

    /** 按户号查询同户所有成员
     *
     * @param householdNo 户号
     * @return 该户所有成员列表
     */
    List<Household> findByHouseholdNo(@Param("householdNo") String householdNo);

    /**
     * 按「村组 + 直系亲属关系」查询候选联系人。
     * 用于家庭成员联系人自动匹配：有些亲属（如嫁出的女儿）户口不在同户号，但仍在同村组且关系为直系。
     *
     * @param group       村组名
     * @param relations   允许匹配的关系值集合（如 儿子/女儿/配偶/父母）
     * @param excludeIdCard  排除的身份证号（申请人本人）
     * @return 符合条件的住户列表
     */
    List<Household> findByGroupAndRelations(@Param("group") String group,
                                            @Param("relations") List<String> relations,
                                            @Param("excludeIdCard") String excludeIdCard);

    /** 精确模式：DB 分页（单位=人） */
    List<Household> findPage(@Param("keyword") String keyword, @Param("group") String group,
                             @Param("role") String role, @Param("status") String status,
                             @Param("ins") String ins,
                             @Param("offset") int offset, @Param("size") int size);

    long countByConditions(@Param("keyword") String keyword, @Param("group") String group,
                           @Param("role") String role, @Param("status") String status,
                           @Param("ins") String ins);

    Map<String, Object> summaryByConditions(@Param("keyword") String keyword, @Param("group") String group,
                                            @Param("role") String role, @Param("status") String status,
                                            @Param("ins") String ins);

    /** 同户模式：按“户”分页取本页户号，再批量取整户成员 */
    List<String> listHouseholdNoPage(@Param("keyword") String keyword, @Param("group") String group,
                                     @Param("role") String role, @Param("status") String status,
                                     @Param("ins") String ins,
                                     @Param("offset") int offset, @Param("size") int size);

    long countMatchedHouseholds(@Param("keyword") String keyword, @Param("group") String group,
                                @Param("role") String role, @Param("status") String status,
                                @Param("ins") String ins);

    List<Household> findByHouseholdNos(@Param("nos") List<String> nos);

    Map<String, Object> summaryForHouseholds(@Param("keyword") String keyword, @Param("group") String group,
                                             @Param("role") String role, @Param("status") String status,
                                             @Param("ins") String ins);

    /**
     * 批量反查各户的户主（用于列表展示"户号 -> 户主姓名"）
     * 一次 IN 查询覆盖整页户号，避免逐行查库
     *
     * @param nos  本页涉及的户号集合（非空）
     * @param rels 被视为户主的 relation 取值集合
     * @return 户主行列表（只带 household_no / name / relation）
     */
    List<Household> findHeadMembersByNos(@Param("nos") List<String> nos,
                                         @Param("rels") List<String> rels);

    /** 即将满 80 岁（≤ 2 个月）且尚未办理高龄补贴的在册居民 */
    List<Map<String, Object>> findUpcoming80Birthday();

    /**
     * 专用：仅更新「与户主关系」，按身份证号定位。
     * 关系不通过 /update 修改（那里会强制置空），统一走本方法，便于做一户一主校验。
     *
     * @param idCard   身份证号（定位键）
     * @param relation 新的关系值（已 trim、非空）
     * @return 影响行数
     */
    int updateRelationByIdCard(@Param("idCard") String idCard,
                               @Param("relation") String relation);

    /**
     * 根据ID查询单条记录
     *
     * @param id 主键ID
     * @return 住户对象
     */
    Household findById(@Param("id") Long id);

    /**
     * 插入单条住户记录
     *
     * @param household 住户对象
     * @return 影响行数
     */
    int insert(Household household);

    /**
     * 批量插入住户记录
     *
     * @param list 住户列表
     * @return 影响行数
     */
    int batchInsert(@Param("list") List<Household> list);

    /**
     * 更新住户记录
     *
     * @param household 住户对象（必须包含id）
     * @return 影响行数
     */
    int update(Household household);

    /**
     * 根据ID删除住户记录
     *
     * @param id 主键ID
     * @return 影响行数
     */
    int deleteById(@Param("id") Long id);

    /**
     * 删除所有住户记录（清空表）
     *
     * @return 影响行数
     */
    int deleteAll();

    /**
     * 根据身份证号查询住户信息
     *
     * @param idCard 身份证号
     * @return 住户对象
     */
    Household findByIdCard(@Param("idCard") String idCard);

    /** 预警：新生儿档案待完善（household.status='新生儿'） */
    long countNewbornIncomplete();
    List<Household> findNewbornIncomplete();

    /** 根据户号查询同户所有成员 */
    List<Household> findByNo(@Param("householdNo") String householdNo);

    /**
     * 根据身份证号更新住户信息
     *
     * @param household 住户对象（必须包含idCard）
     * @return 影响行数
     */
    int updateByHousehold(Household household);

    /**
     * 专用：仅更新状态 / 死亡日期 / 备注。
     * deathDate 允许为 null（正常/迁出时清空），故不能走动态 <if>，需独立 SQL。
     *
     * @param idCard    身份证号（定位键）
     * @param status    状态：正常 / 死亡 / 迁出
     * @param deathDate 死亡日期（status=死亡 必填；其他状态传 null 会清空）
     * @param remark    备注（可为 null，null 时不改动）
     * @return 影响行数
     */
    int updateStatus(@Param("idCard") String idCard,
                     @Param("status") String status,
                     @Param("deathDate") LocalDate deathDate,
                     @Param("remark") String remark);

    /** 专用：仅更新电话，按身份证号定位；phone 传 null 表示清空 */
    int updatePhone(@Param("idCard") String idCard, @Param("phone") String phone);
}