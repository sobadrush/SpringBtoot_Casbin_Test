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
     * Casdoor webhook payload 範例：
     * {
     *   "action": "add-role",
     *   "operationType": "add",
     *   "roleName": "admin",
     *   "permissions": [
     *     {"resource": "/HelloController/api_001", "action": "GET"},
     *     {"resource": "/HelloController/api_002", "action": "GET"}
     *   ]
     * }
     *
     * @param payload 來自 webhook 的請求內容
     * @param xApiKey API 密鑰驗證
     * @return ResponseEntity
     */
    @PostMapping("/permission-changed")
    public ResponseEntity<Map<String, Object>> permissionChanged(@RequestBody Map<String, Object> payload,
                                                                  @RequestHeader("x-api-key") String xApiKey) {
        // 驗證 x-api-key
        String expectedApiKey = "aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789";
        if (!expectedApiKey.equals(xApiKey)) {
            log.warn("無效的 x-api-key，拒絕存取 webhook");
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("success", false, "message", "Invalid x-api-key"));
        }

        try {
            String action = payload.getOrDefault("action", "").toString();
            String operationType = payload.getOrDefault("operationType", "").toString();
            
            log.info("Casdoor webhook - action: {}, operationType: {}, payload: {}", 
                    action, operationType, payload);

            // 根據操作類型進行不同的處理
            if ("add-role".equalsIgnoreCase(action) || "add".equalsIgnoreCase(operationType)) {
                handleAddRole(payload);
            } else if ("update-role".equalsIgnoreCase(action) || "update".equalsIgnoreCase(operationType)) {
                handleUpdateRole(payload);
            } else if ("delete-role".equalsIgnoreCase(action) || "delete".equalsIgnoreCase(operationType)) {
                handleDeleteRole(payload);
            } else if ("add-permission".equalsIgnoreCase(action)) {
                handleAddPermission(payload);
            } else if ("delete-permission".equalsIgnoreCase(action)) {
                handleDeletePermission(payload);
            } else if ("add-user-role".equalsIgnoreCase(action)) {
                handleAddUserRole(payload);
            } else if ("remove-user-role".equalsIgnoreCase(action)) {
                handleRemoveUserRole(payload);
            } else {
                log.warn("未知的 webhook 操作類型: {}", action);
            }

            log.info("權限已成功更新，operationType: {}", operationType);
            return ResponseEntity.ok(Map.of("success", true, "message", "Permission updated successfully"));
            
        } catch (Exception e) {
            log.error("處理 Casdoor webhook 時發生錯誤", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("success", false, "message", "Error processing webhook: " + e.getMessage()));
        }
    }

    /**
     * 處理新增角色
     * 格式：{"action": "add-role", "roleName": "admin", "permissions": [...]}
     */
    private void handleAddRole(Map<String, Object> payload) {
        String roleName = payload.getOrDefault("roleName", "").toString();
        
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, String>> permissions = 
            (java.util.List<Map<String, String>>) payload.get("permissions");

        if (roleName.isEmpty()) {
            log.warn("roleName 為空，無法新增角色");
            return;
        }

        log.info("新增角色: {}", roleName);

        // 為新角色添加所有權限
        if (permissions != null && !permissions.isEmpty()) {
            for (Map<String, String> permission : permissions) {
                String resource = permission.get("resource");
                String action = permission.get("action");
                
                if (resource != null && action != null) {
                    boolean added = enforcer.addPolicy(roleName, resource, action);
                    if (added) {
                        log.info("角色 {} 已添加權限: {} {}", roleName, action, resource);
                    } else {
                        log.warn("角色 {} 權限已存在或添加失敗: {} {}", roleName, action, resource);
                    }
                }
            }
        }

        // 保存變更（如果使用文件適配器）
        try {
            enforcer.savePolicy();
            log.info("Casbin 權限策略已保存");
        } catch (Exception e) {
            log.warn("保存權限策略失敗（使用記憶體模式）: {}", e.getMessage());
        }
    }

    /**
     * 處理更新角色
     * 格式：{"action": "update-role", "roleName": "admin", "permissions": [...]}
     */
    private void handleUpdateRole(Map<String, Object> payload) {
        String roleName = payload.getOrDefault("roleName", "").toString();
        
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, String>> permissions = 
            (java.util.List<Map<String, String>>) payload.get("permissions");

        if (roleName.isEmpty()) {
            log.warn("roleName 為空，無法更新角色");
            return;
        }

        log.info("更新角色: {}", roleName);

        // 先移除該角色的所有現有權限
        enforcer.removeFilteredPolicy(0, roleName);
        log.info("已清空角色 {} 的現有權限", roleName);

        // 添加新的權限
        if (permissions != null && !permissions.isEmpty()) {
            for (Map<String, String> permission : permissions) {
                String resource = permission.get("resource");
                String action = permission.get("action");
                
                if (resource != null && action != null) {
                    boolean added = enforcer.addPolicy(roleName, resource, action);
                    if (added) {
                        log.info("角色 {} 已添加新權限: {} {}", roleName, action, resource);
                    }
                }
            }
        }

        // 保存變更
        try {
            enforcer.savePolicy();
            log.info("角色更新已保存");
        } catch (Exception e) {
            log.warn("保存權限策略失敗（使用記憶體模式）: {}", e.getMessage());
        }
    }

    /**
     * 處理刪除角色
     * 格式：{"action": "delete-role", "roleName": "admin"}
     */
    private void handleDeleteRole(Map<String, Object> payload) {
        String roleName = payload.getOrDefault("roleName", "").toString();

        if (roleName.isEmpty()) {
            log.warn("roleName 為空，無法刪除角色");
            return;
        }

        log.info("刪除角色: {}", roleName);

        // 移除該角色的所有權限規則
        enforcer.removeFilteredPolicy(0, roleName);
        
        // 移除所有使用此角色的角色映射
        enforcer.removeFilteredGroupingPolicy(1, roleName);
        
        log.info("角色 {} 已刪除及其相關權限規則", roleName);

        // 保存變更
        try {
            enforcer.savePolicy();
            log.info("角色刪除已保存");
        } catch (Exception e) {
            log.warn("保存權限策略失敗（使用記憶體模式）: {}", e.getMessage());
        }
    }

    /**
     * 處理新增權限到角色
     * 格式：{"action": "add-permission", "roleName": "admin", "resource": "/api/users", "method": "GET"}
     */
    private void handleAddPermission(Map<String, Object> payload) {
        String roleName = payload.getOrDefault("roleName", "").toString();
        String resource = payload.getOrDefault("resource", "").toString();
        String method = payload.getOrDefault("method", "GET").toString();

        if (roleName.isEmpty() || resource.isEmpty()) {
            log.warn("角色或資源為空，無法新增權限");
            return;
        }

        log.info("新增權限: 角色={}, 資源={}, 方法={}", roleName, resource, method);

        boolean added = enforcer.addPolicy(roleName, resource, method);
        if (added) {
            log.info("權限已添加");
        } else {
            log.warn("權限已存在或添加失敗");
        }

        try {
            enforcer.savePolicy();
        } catch (Exception e) {
            log.warn("保存權限策略失敗: {}", e.getMessage());
        }
    }

    /**
     * 處理刪除權限
     * 格式：{"action": "delete-permission", "roleName": "admin", "resource": "/api/users", "method": "GET"}
     */
    private void handleDeletePermission(Map<String, Object> payload) {
        String roleName = payload.getOrDefault("roleName", "").toString();
        String resource = payload.getOrDefault("resource", "").toString();
        String method = payload.getOrDefault("method", "GET").toString();

        if (roleName.isEmpty() || resource.isEmpty()) {
            log.warn("角色或資源為空，無法刪除權限");
            return;
        }

        log.info("刪除權限: 角色={}, 資源={}, 方法={}", roleName, resource, method);

        boolean removed = enforcer.removePolicy(roleName, resource, method);
        if (removed) {
            log.info("權限已刪除");
        } else {
            log.warn("權限不存在或刪除失敗");
        }

        try {
            enforcer.savePolicy();
        } catch (Exception e) {
            log.warn("保存權限策略失敗: {}", e.getMessage());
        }
    }

    /**
     * 處理新增使用者角色
     * 格式：{"action": "add-user-role", "userId": "alice", "roleName": "admin"}
     */
    private void handleAddUserRole(Map<String, Object> payload) {
        String userId = payload.getOrDefault("userId", "").toString();
        String roleName = payload.getOrDefault("roleName", "").toString();

        if (userId.isEmpty() || roleName.isEmpty()) {
            log.warn("使用者或角色為空，無法新增角色映射");
            return;
        }

        log.info("新增使用者角色: 使用者={}, 角色={}", userId, roleName);

        boolean added = enforcer.addRoleForUser(userId, roleName);
        if (added) {
            log.info("使用者 {} 已分配角色 {}", userId, roleName);
        } else {
            log.warn("角色映射已存在或添加失敗");
        }

        try {
            enforcer.savePolicy();
        } catch (Exception e) {
            log.warn("保存權限策略失敗: {}", e.getMessage());
        }
    }

    /**
     * 處理移除使用者角色
     * 格式：{"action": "remove-user-role", "userId": "alice", "roleName": "admin"}
     */
    private void handleRemoveUserRole(Map<String, Object> payload) {
        String userId = payload.getOrDefault("userId", "").toString();
        String roleName = payload.getOrDefault("roleName", "").toString();

        if (userId.isEmpty() || roleName.isEmpty()) {
            log.warn("使用者或角色為空，無法移除角色映射");
            return;
        }

        log.info("移除使用者角色: 使用者={}, 角色={}", userId, roleName);

        boolean removed = enforcer.deleteRoleForUser(userId, roleName);
        if (removed) {
            log.info("使用者 {} 的角色 {} 已移除", userId, roleName);
        } else {
            log.warn("角色映射不存在或移除失敗");
        }

        try {
            enforcer.savePolicy();
        } catch (Exception e) {
            log.warn("保存權限策略失敗: {}", e.getMessage());
        }
    }
}
