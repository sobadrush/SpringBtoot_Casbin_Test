# Casdoor API 集成實施細節

## 🎯 目標達成

✅ 實現了 **直接調用 Casdoor REST API** 的方案，替代了權限推論方法
✅ 所有 8 個 Java 源文件編譯成功
✅ 完全集成了 OkHttpClient 4.11.0 進行 HTTP 通訊

---

## 📁 修改文件詳情

### 1. `pom.xml` - 依賴管理

**變更**：新增 OkHttpClient 依賴

```xml
<!-- 新增依賴 -->
<dependency>
    <groupId>com.squareup.okhttp3</groupId>
    <artifactId>okhttp</artifactId>
    <version>4.11.0</version>
</dependency>
```

**用途**：提供高性能 HTTP 客户端，用於調用 Casdoor REST API

---

### 2. `application.properties` - 應用配置

**變更**：新增 Casdoor 服務器配置

```properties
# Casdoor Configuration
casdoor.server-url=http://localhost:8000
casdoor.client-id=
casdoor.client-secret=
casdoor.organization=built-in
```

**配置說明**：
| 屬性 | 說明 | 示例值 |
|-----|------|--------|
| `casdoor.server-url` | Casdoor 服務器地址 | `http://localhost:8000` |
| `casdoor.client-id` | OAuth 客户端 ID（若需認證） | `your-client-id` |
| `casdoor.client-secret` | OAuth 客户端密鑰（若需認證） | `your-client-secret` |
| `casdoor.organization` | 預設組織 | `built-in` |

---

### 3. `CasdoorProperties.java` - 新建配置類

**位置**：`src/main/java/com/roger/springbtoot_casbin_test/config/CasdoorProperties.java`

**功能**：Spring Boot 配置屬性類，自動綁定 `application.properties` 中的 casdoor.* 配置

**完整代碼結構**：
```java
@Configuration
@ConfigurationProperties(prefix = "casdoor")
public class CasdoorProperties {
    private String serverUrl;
    private String clientId;
    private String clientSecret;
    private String organization;
    
    // Getters and Setters
}
```

**依賴注入**：在 `CasdoorApiClient` 中通過 `@Autowired` 或構造器注入

---

### 4. `CasdoorApiClient.java` - 新建 API 客户端

**位置**：`src/main/java/com/roger/springbtoot_casbin_test/service/CasdoorApiClient.java`

#### 核心功能

**方法簽名**：
```java
public CasdoorRole getRoleWithPermissions(String organization, String roleName)
```

**工作流程**：
1. 構建 API URL：`{serverUrl}/api/get-role?id={organization}/{roleName}`
2. 使用 OkHttpClient 發送 GET 請求
3. 解析 JSON 響應，提取 "data" 字段（Casdoor API 標準格式）
4. 返回 `CasdoorRole` 對象（包含 permissions 列表）

**示例 API 調用**：
```
GET http://localhost:8000/api/get-role?id=built-in/admin

Response:
{
  "status": 200,
  "data": {
    "owner": "built-in",
    "name": "admin",
    "displayName": "Administrator",
    "description": "Administrator role",
    "permissions": [
      {
        "owner": "built-in",
        "name": "admin-view",
        "resource": "/HelloController/api_001",
        "action": "GET",
        "effect": "allow",
        ...
      },
      {
        "owner": "built-in",
        "name": "admin-edit",
        "resource": "/HelloController/api_002",
        "action": "POST",
        "effect": "allow",
        ...
      }
    ],
    ...
  }
}
```

#### 內部數據類

**`CasdoorRole`** - 角色信息
```java
public static class CasdoorRole {
    private String owner;           // 組織名稱
    private String name;            // 角色名稱
    private String displayName;     // 顯示名稱
    private String description;     // 角色描述
    private List<CasdoorPermission> permissions;  // 權限列表
    private List<String> users;     // 使用者列表
    private List<String> groups;    // 群組列表
    private List<String> roles;     // 角色列表（角色層級）
    private List<String> domains;   // 域列表
    private Boolean isEnabled;      // 是否啟用
}
```

**`CasdoorPermission`** - 權限信息
```java
public static class CasdoorPermission {
    private String owner;       // 組織名稱
    private String name;        // 權限名稱
    private String resource;    // 資源路徑（如 /api/users）
    private String action;      // 操作（GET, POST, PUT, DELETE 等）
    private String effect;      // 效果（allow / deny）
    private List<String> users; // 使用者列表
    private List<String> roles; // 角色列表
    private List<String> domains; // 域列表
    private Boolean isEnabled;  // 是否啟用
}
```

#### 錯誤處理

```java
try {
    // API 調用...
} catch (IOException e) {
    log.warn("Casdoor API 調用失敗: {}", e.getMessage());
    return null;  // 返回 null 表示調用失敗
}

// 呼叫端需檢查：
if (casdoorRole != null && casdoorRole.getPermissions() != null) {
    // 處理權限...
}
```

---

### 5. `WebhookController.java` - 修改 Webhook 處理

**位置**：`src/main/java/com/roger/springbtoot_casbin_test/controller/WebhookController.java`

#### 核心改變

**新增字段**：
```java
@RequiredArgsConstructor  // Lombok 注解自動生成構造器
private final CasdoorApiClient casdoorApiClient;
```

**修改 handleAddRole() 方法**：

```java
private void handleAddRole(Map<String, Object> payload) {
    // 1. 提取組織名稱（owner）和角色名稱（name）
    String organization = extractOrganization(payload);  // 新增方法
    String roleName = extractRoleName(payload);
    
    if (organization.isEmpty() || roleName.isEmpty()) {
        log.warn("organization 或 roleName 為空，無法新增角色");
        return;
    }

    log.info("新增角色: {}/{}", organization, roleName);

    // 2. 調用 Casdoor API 獲取完整角色信息（包含權限）
    CasdoorApiClient.CasdoorRole casdoorRole = 
        casdoorApiClient.getRoleWithPermissions(organization, roleName);
    
    if (casdoorRole == null || casdoorRole.getPermissions() == null) {
        log.warn("無法從 Casdoor 獲取角色權限信息");
        return;
    }

    // 3. 遍歷權限列表並添加到 Casbin enforcer
    for (CasdoorApiClient.CasdoorPermission permission : casdoorRole.getPermissions()) {
        String resource = permission.getResource();
        String action = permission.getAction();
        
        if (resource != null && !resource.isEmpty() && action != null && !action.isEmpty()) {
            boolean added = enforcer.addPolicy(roleName, resource, action);
            if (added) {
                log.info("角色 {} 已添加權限: {} {}", roleName, action, resource);
            }
        }
    }

    // 4. 保存變更到 policy.csv
    try {
        enforcer.savePolicy();
        log.info("Casbin 權限策略已保存");
    } catch (Exception e) {
        log.warn("保存權限策略失敗: {}", e.getMessage());
    }
}
```

**修改 handleUpdateRole() 方法**：

```java
private void handleUpdateRole(Map<String, Object> payload) {
    String organization = extractOrganization(payload);
    String roleName = extractRoleName(payload);
    
    // ... 驗證和 API 調用（同上）...
    
    CasdoorApiClient.CasdoorRole casdoorRole = 
        casdoorApiClient.getRoleWithPermissions(organization, roleName);
    
    // 關鍵改變：先清空舊權限
    enforcer.removeFilteredPolicy(0, roleName);
    log.info("已清空角色 {} 的現有權限", roleName);
    
    // 再添加新權限
    for (CasdoorApiClient.CasdoorPermission permission : casdoorRole.getPermissions()) {
        String resource = permission.getResource();
        String action = permission.getAction();
        
        if (resource != null && !resource.isEmpty() && action != null && !action.isEmpty()) {
            enforcer.addPolicy(roleName, resource, action);
        }
    }
    
    enforcer.savePolicy();
}
```

#### 新增輔助方法

**extractOrganization()**：提取組織名稱（owner）
```java
private String extractOrganization(Map<String, Object> payload) {
    Map<String, Object> objectMap = toMap(payload.get("object"));
    if (objectMap.isEmpty()) {
        return "";
    }
    Object owner = objectMap.get("owner");
    if (owner instanceof String ownerValue) {
        return ownerValue.trim();
    }
    return "";
}
```

#### 已淘汰方法

以下方法已移除或標記為 @Deprecated，不再使用：
- `inferPermissionsFromRoleName()` - 權限推論
- `extractPermissions()` - 從 payload 提取權限

---

## 🔄 工作流程更新

### 之前流程（推論方式 - 不正確）

```
Webhook 事件
  ↓
提取 roleName
  ↓
推論權限（根據角色名稱）❌ 不準確
  ↓
添加到 Casbin
```

### 之後流程（API 調用方式 - 正確）

```
Webhook 事件
  ↓
提取 organization（owner）和 roleName（name）
  ↓
調用 Casdoor API: GET /api/get-role?id=org/role ✅
  ↓
獲取完整、權威的 permissions 列表
  ↓
遍歷 permissions
  ↓
為每個 permission：enforcer.addPolicy(role, resource, action)
  ↓
enforcer.savePolicy() → policy.csv
```

---

## 📊 編譯和測試結果

### 編譯結果

```
✅ BUILD SUCCESS

[INFO] Compiling 8 source files with javac [debug parameters release 21]
[INFO] --- compiler:3.14.0:compile (default-compile) @ SpringBtoot_Casbin_Test ---
[INFO] Total time:  0.992 s
```

### 源文件清單

8 個 Java 源文件均已成功編譯：
1. SpringBtootCasbinTestApplication.java
2. CasbinConfig.java
3. WebMvcConfig.java
4. CasbinInterceptor.java
5. HelloController.java
6. WebhookController.java
7. CasdoorProperties.java ✨ 新建
8. CasdoorApiClient.java ✨ 新建

---

## 🧪 驗證清單

在應用程序投入生產之前，請驗證：

- [ ] Casdoor 服務器運行在 `http://localhost:8000`
- [ ] Casdoor `/api/get-role?id=org/role_name` 端點可訪問
- [ ] 測試 Webhook 端點：POST /webhook/permission-changed
- [ ] 確認日誌顯示 "成功從 Casdoor 獲取角色...的...個權限"
- [ ] 確認 policy.csv 被正確更新
- [ ] 測試實際權限驗證（訪問受保護資源）

---

## 💡 配置示例

### 完整的 application.properties 配置

```properties
# Spring Boot 基本配置
spring.application.name=SpringBtoot_Casbin_Test
server.servlet.context-path=/casbinTest

# Casdoor 配置
casdoor.server-url=http://localhost:8000
casdoor.client-id=
casdoor.client-secret=
casdoor.organization=built-in
```

### 測試 Casdoor API 連通性

```bash
# 直接測試 Casdoor API
curl http://localhost:8000/api/get-role?id=built-in/admin

# 預期響應格式
{
  "status": 200,
  "data": {
    "owner": "built-in",
    "name": "admin",
    "permissions": [...]
  }
}
```

---

## 🔐 安全說明

**當前實現**：
- Webhook 驗證依賴 `x-api-key` 頭部
- API 密鑰硬編碼在代碼中（開發用）

**生產環境建議**：
1. 將 API 密鑰移至環境變數或密鑰管理系統
2. 實現 Casdoor OAuth 認證（使用 client-id/client-secret）
3. 添加 HTTPS 強制
4. 實現率限制防止濫用

---

## 📚 參考文檔

- Casdoor API 文檔：https://casdoor.org/docs/api/
- jcasbin 文檔：https://github.com/casbin/jcasbin
- OkHttp 文檔：https://square.github.io/okhttp/

