package com.roger.springbtoot_casbin_test.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Casdoor 伺服器配置屬性
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "casdoor")
public class CasdoorProperties {
    
    /**
     * Casdoor 伺服器地址，例如 http://localhost:8000
     */
    private String serverUrl = "http://localhost:8000";
    
    /**
     * Casdoor 應用的客戶端 ID
     */
    private String clientId = "564b82421829a04529ed";
    
    /**
     * Casdoor 應用的客戶端密鑰
     */
    private String clientSecret = "539a9c4b27228def1ebea6b4e7401ef27ff74045";
    
    /**
     * Casdoor 組織名稱
     */
    private String organization = "built-in";
}
