package com.hp.house.mapper;

import com.hp.house.entity.ProofRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface ProofRecordMapper {
    int insert(ProofRecord record);
    int update(ProofRecord record);
    int deleteById(@Param("id") Long id);
    List<ProofRecord> search(@Param("kw") String kw,
                             @Param("type") String type,
                             @Param("startDate") String startDate,
                             @Param("endDate") String endDate);
    ProofRecord findById(@Param("id") Long id);
    /** 查询当天的序号最大值（用于生成 proof_no） */
    int maxSeqToday();
}