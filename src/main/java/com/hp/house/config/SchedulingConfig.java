package com.hp.house.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 全站唯一的定时任务开关；此前无任何 @Scheduled，也不动 HouseApplication。 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
