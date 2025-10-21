package com.roger.springbtoot_casbin_test.service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.roger.springbtoot_casbin_test.config.CasdoorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Casdoor API 客戶端服務
 * 
 * 用於調用 Casdoor 的 API 以獲取角色、權限等信息
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CasdoorApiClient {

    private final CasdoorProperties casdoorProperties;
    private final OkHttpClient okHttpClient = new OkHttpClient();
    private static final Gson GSON = new Gson();

    /**
     * 根據角色 ID 獲取完整的角色信息（包括權限）
     * 
     * @param organization 組織名稱
     * @param roleName 角色名稱
     * @return 角色信息，包含 permissions 列表
     */
    public CasdoorRole getRoleWithPermissions(String organization, String roleName) {
        try {
            String roleId = organization + "/" + roleName;
            String url = casdoorProperties.getServerUrl() + "/api/get-role?id=" + encodeUrl(roleId);
            
            log.info("調用 Casdoor API 獲取角色: {}", url);
            
            Request request = new Request.Builder()
                    .url(url)
                    .get()
                    .addHeader("Accept", "application/json")
                    .build();
            
            try (Response response = okHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    log.warn("從 Casdoor 獲取角色失敗，狀態碼: {}，消息: {}", 
                            response.code(), response.message());
                    return null;
                }
                
                String responseBody = response.body().string();
                log.debug("Casdoor API 響應: {}", responseBody);
                
                JsonObject jsonResponse = GSON.fromJson(responseBody, JsonObject.class);
                if (jsonResponse == null || !jsonResponse.has("data")) {
                    log.warn("Casdoor API 返回無效的響應結構");
                    return null;
                }
                
                JsonObject roleData = jsonResponse.getAsJsonObject("data");
                CasdoorRole role = GSON.fromJson(roleData, CasdoorRole.class);
                
                log.info("成功獲取角色 {} 的信息，包含 {} 個權限", 
                        roleName, 
                        role.getPermissions() != null ? role.getPermissions().size() : 0);
                
                return role;
                
            } catch (IOException e) {
                log.error("調用 Casdoor API 時發生 IO 錯誤: {}", e.getMessage(), e);
                return null;
            }
            
        } catch (Exception e) {
            log.error("獲取角色信息時發生錯誤: {}", e.getMessage(), e);
            return null;
        }
    }

    /**
     * 對 URL 進行編碼
     */
    private String encodeUrl(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            log.warn("URL 編碼失敗: {}", e.getMessage());
            return value;
        }
    }

    /**
     * Casdoor 角色信息模型
     */
    public static class CasdoorRole {
        private String owner;
        private String name;
        private String createdTime;
        private String displayName;
        private String description;
        private List<String> users;
        private List<String> groups;
        private List<String> roles;
        private List<String> domains;
        private List<CasdoorPermission> permissions;
        private boolean isEnabled;

        // Getters and Setters
        public String getOwner() { return owner; }
        public void setOwner(String owner) { this.owner = owner; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getCreatedTime() { return createdTime; }
        public void setCreatedTime(String createdTime) { this.createdTime = createdTime; }

        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public List<String> getUsers() { return users; }
        public void setUsers(List<String> users) { this.users = users; }

        public List<String> getGroups() { return groups; }
        public void setGroups(List<String> groups) { this.groups = groups; }

        public List<String> getRoles() { return roles; }
        public void setRoles(List<String> roles) { this.roles = roles; }

        public List<String> getDomains() { return domains; }
        public void setDomains(List<String> domains) { this.domains = domains; }

        public List<CasdoorPermission> getPermissions() { return permissions; }
        public void setPermissions(List<CasdoorPermission> permissions) { this.permissions = permissions; }

        public boolean isEnabled() { return isEnabled; }
        public void setEnabled(boolean enabled) { isEnabled = enabled; }
    }

    /**
     * Casdoor 權限信息模型
     */
    public static class CasdoorPermission {
        private String owner;
        private String name;
        private String createdTime;
        private String displayName;
        private String description;
        private String resourceType;
        private String resource;
        private String action;
        private String effect;
        private List<String> users;
        private List<String> roles;
        private List<String> domains;
        private boolean isEnabled;

        // Getters and Setters
        public String getOwner() { return owner; }
        public void setOwner(String owner) { this.owner = owner; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getCreatedTime() { return createdTime; }
        public void setCreatedTime(String createdTime) { this.createdTime = createdTime; }

        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getResourceType() { return resourceType; }
        public void setResourceType(String resourceType) { this.resourceType = resourceType; }

        public String getResource() { return resource; }
        public void setResource(String resource) { this.resource = resource; }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }

        public String getEffect() { return effect; }
        public void setEffect(String effect) { this.effect = effect; }

        public List<String> getUsers() { return users; }
        public void setUsers(List<String> users) { this.users = users; }

        public List<String> getRoles() { return roles; }
        public void setRoles(List<String> roles) { this.roles = roles; }

        public List<String> getDomains() { return domains; }
        public void setDomains(List<String> domains) { this.domains = domains; }

        public boolean isEnabled() { return isEnabled; }
        public void setEnabled(boolean enabled) { isEnabled = enabled; }

        /**
         * 將 Casdoor 權限轉換為 Casbin 格式
         */
        public Map<String, Object> toCasbinFormat() {
            Map<String, Object> permission = new HashMap<>();
            permission.put("resource", this.resource);
            permission.put("action", this.action);
            return permission;
        }
    }
}
