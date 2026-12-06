// 文件: src/main/java/com/hp/house/mapper/DibaoInfoMapper.java
package com.hp.house.mapper;

import com.hp.house.entity.DibaoInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

@Mapper
public interface DibaoInfoMapper {

    DibaoInfo findByIdCard(@Param("idCard") String idCard);

    /** 户主行：id_card = dibao_head_id_card 的那一行，户级信息的唯一载体 */
    DibaoInfo findHeadRow(@Param("headIdCard") String headIdCard);

    List<DibaoInfo> findAll();

    /** 分页单位为户：命中任一成员即整户入选，先取本页的户主键 */
    List<String> listHeadKeys(@Param("keyword") String keyword, @Param("type") String type,
                              @Param("category") String category, @Param("status") String status,
                              @Param("group") String group, @Param("onlyFunded") Boolean onlyFunded,
                              @Param("offset") int offset, @Param("size") int size);

    int countHeads(@Param("keyword") String keyword, @Param("type") String type,
                   @Param("category") String category, @Param("status") String status,
                   @Param("group") String group, @Param("onlyFunded") Boolean onlyFunded);

    /** 按户主键批量取全户成员，户主行在前；onlyFunded=true 时过滤没金额的边缘户成员 */
    List<DibaoInfo> findByHeads(@Param("heads") List<String> heads, @Param("onlyFunded") Boolean onlyFunded);

    /** 全量汇总：户级列只存在户主行，直接 SUM 即按户去重，且不受分页影响 */
    Map<String, Object> summary(@Param("keyword") String keyword, @Param("type") String type,
                                @Param("category") String category, @Param("status") String status,
                                @Param("group") String group, @Param("onlyFunded") Boolean onlyFunded);

    /** 按户主 category（整户保/单人保）分桶统计户数和人数，排除低保边缘户，与 summary SQL 口径一致 */
    List<Map<String, Object>> summaryByHeadCategory();

    /** 某户剩余成员身份证（删除户主行后自动转户主用） */
    List<String> listMemberIdCards(@Param("headIdCard") String headIdCard);

    /** 按身份证批量反推低保身份（首页 index 用它把「低保/底边」标签从 dibao_info 现算出来） */
    List<java.util.Map<String, Object>> findCategoryStatusByIdCards(@Param("idCards") List<String> idCards);

    int insert(DibaoInfo dibaoInfo);

    int update(DibaoInfo dibaoInfo);

    int deleteByIdCard(@Param("idCard") String idCard);

    /** 整组改归类键：oldHead -> newHead */
    int updateHeadKey(@Param("oldHead") String oldHead, @Param("newHead") String newHead);

    /** 🆕 户级审批后：批量更新该户所有审核中成员的 dibao_status */
    int updateStatusByHeadIdCard(@Param("headIdCard") String headIdCard,
                                 @Param("newStatus") String newStatus,
                                 @Param("fromStatus") String fromStatus);
}