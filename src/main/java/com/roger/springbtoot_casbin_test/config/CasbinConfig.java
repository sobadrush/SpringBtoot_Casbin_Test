package com.roger.springbtoot_casbin_test.config;

import org.casbin.jcasbin.main.Enforcer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;

/**
 * Casbin 權限控管配置類
 */
@Configuration
public class CasbinConfig {

    /**
     * 創建 Casbin Enforcer Bean
     * @return Enforcer 實例
     */
    @Bean
    public Enforcer enforcer() {
        try {
            // 載入 model 和 policy 文件
            String modelPath = new ClassPathResource("casbin/model.conf").getFile().getAbsolutePath();
            String policyPath = new ClassPathResource("casbin/policy.csv").getFile().getAbsolutePath();

            Enforcer enforcer = new Enforcer(modelPath, policyPath);

            // 啟用日誌輸出（可選，用於調試）
            enforcer.enableLog(true);

            return enforcer;
        } catch (IOException e) {
            throw new RuntimeException("初始化 Casbin Enforcer 失敗", e);
        }
    }
}

