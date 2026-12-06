package com.hp.house;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot 应用启动类
 *
 * @SpringBootApplication 是三个注解的组合：
 * - @Configuration：标记为配置类
 * - @EnableAutoConfiguration：启用自动配置
 * - @ComponentScan：启用组件扫描
 *
 * @MapperScan 指定 MyBatis Mapper 接口所在的包
 *
 * @author house
 * @since 1.0.0
 */
@SpringBootApplication
@MapperScan("com.hp.house.mapper")
public class HouseApplication {

    /**
     * 应用程序入口
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        // 启动 Spring Boot 应用
        SpringApplication.run(HouseApplication.class, args);
    }

}