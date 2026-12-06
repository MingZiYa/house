package com.hp.house.config;

import com.hp.house.service.MedicalInsuranceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * 启动后自动做一次「参保类型全量对账」，让 household.insurance_type 始终反映 house.current-year。
 *
 * 该列是「当前年度 + 正常参保」的派生缓存，只在有人改动某人的医保记录时单人重算；
 * 切换 house.current-year 不产生任何医保记录改动，于是全表缓存整体滞后一年，
 * 表现为「筛已参保却捞出去年参保、今年断保的人」。
 * 改年度必然要改配置、改配置必然要重启，挂在启动流程上即可闭环。
 */
@Component
public class InsuranceTypeSyncRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InsuranceTypeSyncRunner.class);

    @Autowired
    private MedicalInsuranceService medicalInsuranceService;

    @Override
    public void run(ApplicationArguments args) {
        CompletableFuture.runAsync(() -> {
            try {
                int n = medicalInsuranceService.recomputeAllInsuranceTypes().size();
                log.info("[启动对账] 参保类型已与医保台账对齐，本次修正 {} 人", n);
            } catch (Exception e) {
                log.warn("[启动对账] 参保类型对账失败，居民页医保列可能滞后：{}", e.getMessage(), e);
            }
        });
    }
}
