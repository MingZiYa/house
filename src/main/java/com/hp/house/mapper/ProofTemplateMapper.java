package com.hp.house.mapper;

import com.hp.house.entity.ProofTemplate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProofTemplateMapper {
    List<ProofTemplate> findAll();
    List<ProofTemplate> findByProofType(@Param("proofType") String proofType);
    ProofTemplate findById(@Param("id") Long id);
    int insert(ProofTemplate t);
    int update(ProofTemplate t);
    int deleteById(@Param("id") Long id);
}
