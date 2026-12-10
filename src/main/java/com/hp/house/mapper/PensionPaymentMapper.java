package com.hp.house.mapper;

import com.hp.house.entity.PensionPayment;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

public interface PensionPaymentMapper {

    List<PensionPayment> findPage(@Param("keyword") String keyword,
                                  @Param("year") Integer year,
                                  @Param("paymentType") Integer paymentType,
                                  @Param("payerType") Integer payerType,
                                  @Param("payerName") String payerName,
                                  @Param("group") String group,
                                  @Param("offset") int offset,
                                  @Param("size") int size);

    long countByConditions(@Param("keyword") String keyword,
                           @Param("year") Integer year,
                           @Param("paymentType") Integer paymentType,
                           @Param("payerType") Integer payerType,
                           @Param("payerName") String payerName,
                           @Param("group") String group);

    List<PensionPayment> findByIdCard(@Param("idCard") String idCard);
    PensionPayment findById(@Param("recordId") Long recordId);
    int insert(PensionPayment pp);
    int batchInsert(@Param("list") List<PensionPayment> list);
    int update(PensionPayment pp);
    int delete(@Param("recordId") Long recordId);

    List<Map<String, Object>> summaryByYear(@Param("year") Integer year,
                                             @Param("group") String group);
}