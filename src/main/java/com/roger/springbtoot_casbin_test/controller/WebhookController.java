package com.roger.springbtoot_casbin_test.controller;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.roger.springbtoot_casbin_test.service.CasdoorApiClient;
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

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Webhook 接收器，用於處理來自 Casdoor 的通知
 * 
 * 工作流程：
 * 1. 接收 Casdoor webhook 事件（role add/update/delete 等）
 * 2. 從 webhook payload 中提取組織名稱和角色名稱
 * 3. 調用 Casdoor API 獲取該角色的完整權限信息
 * 4. 根據權限信息更新 Casbin enforcer
 * 5. 將變更保存到 policy.csv
 */
@Slf4j
@RestController
@RequestMapping("/webhook")
@RequiredArgsConstructor
public class WebhookController {

    private final Enforcer enforcer;
    private final CasdoorApiClient casdoorApiClient;
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() { }.getType();
    private static final Type LIST_OF_MAP_TYPE = new TypeToken<List<Map<String, Object>>>() { }.getType();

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
            Map<String, Object> normalizedPayload = normalizePayload(payload);
            String action = getString(normalizedPayload, "action");
            String operationType = getString(normalizedPayload, "operationType");
            
            log.info("Casdoor webhook - action: {}, operationType: {}, payload: {}", 
                    action, operationType, normalizedPayload);

            // 根據操作類型進行不同的處理
            if ("add-role".equalsIgnoreCase(action) || "add".equalsIgnoreCase(operationType)) {
                handleAddRole(normalizedPayload);
            } else if ("update-role".equalsIgnoreCase(action) || "update".equalsIgnoreCase(operationType)) {
                handleUpdateRole(normalizedPayload);
            } else if ("delete-role".equalsIgnoreCase(action) || "delete".equalsIgnoreCase(operationType)) {
                handleDeleteRole(normalizedPayload);
            } else if ("add-permission".equalsIgnoreCase(action)) {
                handleAddPermission(normalizedPayload);
            } else if ("delete-permission".equalsIgnoreCase(action)) {
                handleDeletePermission(normalizedPayload);
            } else if ("add-user-role".equalsIgnoreCase(action)) {
                handleAddUserRole(normalizedPayload);
            } else if ("remove-user-role".equalsIgnoreCase(action)) {
                handleRemoveUserRole(normalizedPayload);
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
     * 從 Casdoor API 獲取該角色的完整權限信息
     * 
     * 格式：{"action": "add-role", "object": {"owner": "org", "name": "role_name"}}
     */
    private void handleAddRole(Map<String, Object> payload) {
        String organization = extractOrganization(payload);
        String roleName = extractRoleName(payload);
        
        if (organization.isEmpty() || roleName.isEmpty()) {
            log.warn("organization 或 roleName 為空，無法新增角色");
            return;
        }

        log.info("新增角色: {}/{}", organization, roleName);

        // 從 Casdoor API 獲取完整的角色信息（包含權限）
        CasdoorApiClient.CasdoorRole casdoorRole = casdoorApiClient.getRoleWithPermissions(organization, roleName);
        
        if (casdoorRole == null || casdoorRole.getPermissions() == null || casdoorRole.getPermissions().isEmpty()) {
            log.warn("無法從 Casdoor 獲取角色 {}/{} 的權限信息", organization, roleName);
            return;
        }

        log.info("成功從 Casdoor 獲取角色 {}/{} 的 {} 個權限", 
                organization, roleName, casdoorRole.getPermissions().size());

        // 為新角色添加所有權限
        for (CasdoorApiClient.CasdoorPermission permission : casdoorRole.getPermissions()) {
            String resource = permission.getResource();
            String action = permission.getAction();
            
            if (resource != null && !resource.isEmpty() && action != null && !action.isEmpty()) {
                boolean added = enforcer.addPolicy(roleName, resource, action);
                if (added) {
                    log.info("角色 {} 已添加權限: {} {}", roleName, action, resource);
                } else {
                    log.warn("角色 {} 權限已存在或添加失敗: {} {}", roleName, action, resource);
                }
            }
        }

        // 保存變更
        try {
            enforcer.savePolicy();
            log.info("Casbin 權限策略已保存");
        } catch (Exception e) {
            log.warn("保存權限策略失敗（使用記憶體模式）: {}", e.getMessage());
        }
    }

    /**
     * 處理更新角色
     * 從 Casdoor API 獲取該角色的完整權限信息
     * 
     * 格式：{"action": "update-role", "object": {"owner": "org", "name": "role_name"}}
     */
    private void handleUpdateRole(Map<String, Object> payload) {
        String organization = extractOrganization(payload);
        String roleName = extractRoleName(payload);
        
        if (organization.isEmpty() || roleName.isEmpty()) {
            log.warn("organization 或 roleName 為空，無法更新角色");
            return;
        }

        log.info("更新角色: {}/{}", organization, roleName);

        // 從 Casdoor API 獲取完整的角色信息（包含權限）
        CasdoorApiClient.CasdoorRole casdoorRole = casdoorApiClient.getRoleWithPermissions(organization, roleName);
        
        if (casdoorRole == null || casdoorRole.getPermissions() == null || casdoorRole.getPermissions().isEmpty()) {
            log.warn("無法從 Casdoor 獲取角色 {}/{} 的權限信息", organization, roleName);
            return;
        }

        log.info("成功從 Casdoor 獲取角色 {}/{} 的 {} 個權限", 
                organization, roleName, casdoorRole.getPermissions().size());

        // 先移除該角色的所有現有權限
        enforcer.removeFilteredPolicy(0, roleName);
        log.info("已清空角色 {} 的現有權限", roleName);

        // 添加新的權限
        for (CasdoorApiClient.CasdoorPermission permission : casdoorRole.getPermissions()) {
            String resource = permission.getResource();
            String action = permission.getAction();
            
            if (resource != null && !resource.isEmpty() && action != null && !action.isEmpty()) {
                boolean added = enforcer.addPolicy(roleName, resource, action);
                if (added) {
                    log.info("角色 {} 已添加新權限: {} {}", roleName, action, resource);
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
        String roleName = extractRoleName(payload);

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
        String roleName = extractRoleName(payload);
        String resource = getString(payload, "resource");
        String method = getStringOrDefault(payload, "method", "GET");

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
        String roleName = extractRoleName(payload);
        String resource = getString(payload, "resource");
        String method = getStringOrDefault(payload, "method", "GET");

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
        String userId = getString(payload, "userId");
        String roleName = extractRoleName(payload);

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
        String userId = getString(payload, "userId");
        String roleName = extractRoleName(payload);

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

        // ==================== 輔助方法 ====================

    /**
     * 標準化 payload - 確保所有資料都被正確解析
     */
    private Map<String, Object> normalizePayload(Map<String, Object> payload) {
        return GSON.fromJson(GSON.toJson(payload), MAP_TYPE);
    }

    /**
     * 提取組織名稱（owner）
     */
    private String extractOrganization(Map<String, Object> payload) {
        Map<String, Object> objectMap = toMap(payload.get("object"));
        if (objectMap.isEmpty()) {
            log.warn("payload 缺少 object 節點或格式不符: {}", payload.keySet());
            return "";
        }

        Object owner = objectMap.get("owner");
        if (owner instanceof String ownerValue) {
            return ownerValue.trim();
        }

        log.warn("object 節點缺少 owner 欄位或型別非字串: {}", objectMap.keySet());
        return "";
    }

    /**
     * 提取角色名稱（name）
     */
    private String extractRoleName(Map<String, Object> payload) {
        Map<String, Object> objectMap = toMap(payload.get("object"));
        if (objectMap.isEmpty()) {
            log.warn("payload 缺少 object 節點或格式不符: {}", payload.keySet());
            return "";
        }

        Object name = objectMap.get("name");
        if (name instanceof String nameValue) {
            return nameValue.trim();
        }

        log.warn("object 節點缺少 name 欄位或型別非字串: {}", objectMap.keySet());
        return "";
    }

    /**
     * 從 map 中獲取字符串值
     */
    private String getString(Map<String, Object> source, String key) {
        Object value = source.get(key);
        return asTrimmedString(value);
    }

    /**
     * 從 map 中獲取字符串值，如果不存在則返回預設值
     */
    private String getStringOrDefault(Map<String, Object> source, String key, String defaultValue) {
        String value = getString(source, key);
        return value.isEmpty() ? defaultValue : value;
    }

    /**
     * 將任何值轉換為 trim 後的字符串
     */
    private String asTrimmedString(Object value) {
        if (value instanceof String stringValue) {
            return stringValue.trim();
        }
        if (value == null) {
            return "";
        }
        return value.toString().trim();
    }

    /**
     * 將對象轉換為 Map<String, Object>
     */
    private Map<String, Object> toMap(Object source) {
        if (source == null) {
            return Map.of();
        }
        if (source instanceof Map<?, ?> map) {
            Map<String, Object> normalized = new java.util.LinkedHashMap<>();
            map.forEach((key, value) -> {
                if (key != null) {
                    normalized.put(key.toString(), value);
                }
            });
            return normalized;
        }
        try {
            Map<String, Object> converted = GSON.fromJson((String) source, MAP_TYPE);
            return converted != null ? converted : Map.of();
        } catch (Exception e) {
            log.warn("無法轉換為 Map: {}", source, e);
            return Map.of();
        }
    }

    /**
     * 將對象轉換為 List<Map<String, Object>>
     */
    private List<Map<String, Object>> toListOfMap(Object source) {
        if (source == null) {
            return List.of();
        }
        if (source instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>(list.size());
            for (Object item : list) {
                Map<String, Object> map = toMap(item);
                if (!map.isEmpty()) {
                    result.add(map);
                }
            }
            return result;
        }
        try {
            List<Map<String, Object>> converted = GSON.fromJson(GSON.toJson(source), LIST_OF_MAP_TYPE);
            return converted != null ? converted : List.of();
        } catch (Exception e) {
            log.warn("無法轉換為 List<Map>: {}", source, e);
            return List.of();
        }
    }
}
