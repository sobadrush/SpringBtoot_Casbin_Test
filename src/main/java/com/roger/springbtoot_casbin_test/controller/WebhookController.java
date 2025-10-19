package com.roger.springbtoot_casbin_test.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.casbin.jcasbin.main.Enforcer;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Webhook 接收器，用於處理來自 Casdoor 的通知
 */
@Slf4j
@RestController
@RequestMapping("/webhook")
@RequiredArgsConstructor
public class WebhookController {

    private final Enforcer enforcer;

    /**
     * 接收 Casdoor 權限變更的通知
     *
     * @param payload 來自 webhook 的請求內容 (可選)
     * @return ResponseEntity
     */
    @PostMapping("/permission-changed")
    public ResponseEntity<String> permissionChanged(@RequestBody(required = false) Map<String, Object> payload,
                                                    @RequestHeader("x-api-key") String xApiKey) {
        // 驗證 x-api-key（請將 "your_expected_api_key" 替
        // 換成您在 Casdoor 設定的實際 API Key）
        String expectedApiKey = "aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789";
        if (!expectedApiKey.equals(xApiKey)) {
            log.warn("無效的 x-api-key，拒絕存取 webhook");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: Invalid x-api-key.");
        }

        log.info("接收到來自 Casdoor 的權限變更 webhook 通知");
        log.info("Webhook payload: {}", payload);

        try {
            // 重新從 policy.csv 載入權限規則
            enforcer.loadPolicy();
            log.info("Casbin 權限規則已成功重新載入");
            return ResponseEntity.ok("Webhook received and Casbin policy reloaded successfully.");
        } catch (Exception e) {
            log.error("重新載入 Casbin 權限規則時發生錯誤", e);
            return ResponseEntity.internalServerError().body("Error reloading Casbin policy.");
        }
    }
}
