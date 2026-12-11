package com.example.dddecommerce;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 启动类：扫描 com.example.dddecommerce 及其子包，
 * 把四层模块中的所有 Spring 组件（应用服务/仓储实现/控制器/事件监听）装配起来。
 */
@SpringBootApplication
public class ECommerceApplication {

    public static void main(String[] args) {
        var application = SpringApplication.run(ECommerceApplication.class, args);
        if (application.getEnvironment().matchesProfiles("payment-statements")) {
            application.close();
        }
    }
}
