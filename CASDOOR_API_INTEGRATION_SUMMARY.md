# Casdoor API 集成完成報告

## 概述

已成功實現 **Casdoor API 集成方案**，替代了原先的權限推論方法。根據用戶反饋「不是要调用 Casdoor API 获取完整的角色权限信息？為什麼變成推論權限了？這樣不對」，現在采用正確的方法：

**從 Casdoor 服務器透過 REST API 直接獲取完整的角色權限信息，而不是推論或從 webhook payload 中提取。**

---

## 實現細節

### 1. 新增依賴 (`pom.xml`)

```xml
<dependency>
    <groupId>com.squareup.okhttp3</groupId>
    <artifactId>okhttp</artifactId>
    <version>4.11.0</version>
</dependency>
```

**用途**：提供 HTTP 客户端，用於調用 Casdoor REST API

---

### 2. 配置屬性 (`application.properties`)

```properties
# Casdoor 服務器配置
casdoor.server-url=http://localhost:8000
casdoor.client-id=
casdoor.client-secret=
casdoor.organization=built-in
```

**說明**：
- `server-url`: Casdoor 服務器地址
- `client-id` 和 `client-secret`: OAuth 認證憑証（若 API 需要認證）
- `organization`: 預設組織（通常為 "built-in"）

---

### 3. 新增配置類 (`CasdoorProperties.java`)

```java
@Configuration
@ConfigurationProperties(prefix = "casdoor")
public class CasdoorProperties {
    private String serverUrl;
    private String clientId;
    private String clientSecret;
    private String organization;
    
    // Getters and setters...
}
```

**功能**：自動從 `application.properties` 讀取 Casdoor 配置

---

### 4. 新增 API 客户端 (`CasdoorApiClient.java`)

#### 核心方法

```java
public CasdoorRole getRoleWithPermissions(String organization, String roleName) {
    String apiUrl = String.format("%s/api/get-role?id=%s/%s", 
        casdoorProperties.getServerUrl(), organization, roleName);
    
    Request request = new Request.Builder()
        .url(apiUrl)
        .get()
        .build();
    
    try (Response response = okHttpClient.newCall(request).execute()) {
        // 解析 JSON 響應，獲取 role 信息（包含 permissions 陣列）
        // 返回 CasdoorRole 對象
    }
}
```

#### 內部數據類

**`CasdoorRole`**:
- `owner`: 組織名稱
- `name`: 角色名稱
- `displayName`: 顯示名稱
- `permissions`: `List<CasdoorPermission>` 權限列表

**`CasdoorPermission`**:
- `resource`: 資源路徑（如 `/HelloController/api_001`）
- `action`: HTTP 方法（如 `GET`、`POST`）
- `effect`: 效果（`allow` 或 `deny`）

#### 錯誤處理

- 網絡錯誤記錄警告日誌並返回 `null`
- 無效響應記錄錯誤日誌並返回 `null`
- 呼叫端需檢查返回值是否為 `null`

---

### 5. 修改 Webhook 控制器 (`WebhookController.java`)

#### 核心改變

**之前（推論方法）**：
```java
// 從角色名稱推論權限（錯誤方式）
List<Map<String, Object>> inferredPermissions = inferPermissionsFromRoleName(roleName);
```

**之後（API 調用方法）**：
```java
// 從 Casdoor API 獲取完整權限信息（正確方式）
CasdoorApiClient.CasdoorRole casdoorRole = 
    casdoorApiClient.getRoleWithPermissions(organization, roleName);

for (CasdoorApiClient.CasdoorPermission permission : casdoorRole.getPermissions()) {
    String resource = permission.getResource();
    String action = permission.getAction();
    enforcer.addPolicy(roleName, resource, action);
}
```

#### Webhook 處理流程

```
HTTP POST /webhook/permission-changed
    ↓
驗證 x-api-key 頭部
    ↓
提取 action 和 operationType
    ↓
根據操作類型路由：
  - add-role → handleAddRole()
  - update-role → handleUpdateRole()
  - delete-role → handleDeleteRole()
  - add-permission → handleAddPermission()
  - delete-permission → handleDeletePermission()
  - add-user-role → handleAddUserRole()
  - remove-user-role → handleRemoveUserRole()
    ↓
調用 Casdoor API 獲取完整角色信息
    ↓
更新 Casbin enforcer
    ↓
保存到 policy.csv
```

#### 關鍵方法

**`handleAddRole()`**:
1. 從 payload 提取 `organization`（owner）和 `roleName`（name）
2. 調用 `casdoorApiClient.getRoleWithPermissions(organization, roleName)`
3. 遍歷返回的 permissions，調用 `enforcer.addPolicy(roleName, resource, action)`
4. 調用 `enforcer.savePolicy()` 保存

**`handleUpdateRole()`**:
1. 同上，但在第 3 步之前先執行 `enforcer.removeFilteredPolicy(0, roleName)` 清空舊權限

**`handleDeleteRole()`**:
1. 移除角色所有權限規則
2. 移除角色映射
3. 保存

---

## 工作流程圖

```
┌─────────────────────┐
│  Casdoor Server     │
│  (localhost:8000)   │
└──────────┬──────────┘
           │
           │ REST API Call
           │ GET /api/get-role?id=org/role_name
           │
           ↓
┌─────────────────────────────────┐
│  CasdoorApiClient.java          │
│  getRoleWithPermissions()       │
│  → 返回 CasdoorRole             │
│    ├─ name: "admin"             │
│    └─ permissions: [            │
│      {resource: "/api_001",     │
│       action: "GET"},            │
│      {resource: "/api_002",     │
│       action: "GET"}             │
│    ]                             │
└──────────┬──────────────────────┘
           │
           ↓
┌────────────────────────────────┐
│  WebhookController             │
│  handleAddRole/handleUpdateRole│
│  遍歷 permissions 並調用       │
│  enforcer.addPolicy()          │
└──────────┬─────────────────────┘
           │
           ↓
┌────────────────────────────────┐
│  Casbin Enforcer               │
│  policy.csv                    │
│  p, admin, /api_001, GET       │
│  p, admin, /api_002, GET       │
│  ...                            │
└────────────────────────────────┘
```

---

## 編譯狀態

✅ **全部通過**

```
[INFO] Compiling 8 source files with javac [debug parameters release 21]
[INFO] BUILD SUCCESS
```

---

## 文件清單

| 文件 | 操作 | 狀態 |
|------|------|------|
| `pom.xml` | 新增 okhttp3 依賴 | ✅ |
| `application.properties` | 新增 Casdoor 配置 | ✅ |
| `CasdoorProperties.java` | 新建 | ✅ |
| `CasdoorApiClient.java` | 新建（含 OkHttpClient 集成）| ✅ |
| `WebhookController.java` | 修改（新增 CasdoorApiClient 注入、API 調用邏輯） | ✅ |

---

## 配置要點

### 在 Casdoor 中確認設置

1. **啟用 Webhook**
   - 在 Casdoor Admin 控制台 → Applications → 選擇應用
   - 添加 Webhook 端點：`http://localhost:8080/webhook/permission-changed`

2. **角色和權限設置**
   - 在 Casdoor Admin 控制台 → Roles 中創建角色
   - 為每個角色分配 permissions（資源和操作）

3. **測試 API 訪問**
   ```bash
   curl http://localhost:8000/api/get-role?id=built-in/admin
   ```
   應返回 JSON 格式的角色信息（包含 permissions 陣列）

---

## 測試指南

### 本地測試步驟

#### 1. 啟動應用

```bash
cd /Users/roger/Desktop/Program-workspace/java_workspace/SpringBtoot_Casbin_Test
./mvnw spring-boot:run
```

應用將在 `http://localhost:8080` 啟動

#### 2. 驗證 API 可訪問

```bash
# 查詢 Casdoor 角色（需確認 Casdoor 也在運行）
curl http://localhost:8000/api/get-role?id=built-in/admin

# 查詢角色對應資源（無需認證）
curl http://localhost:8080/casbinTest/HelloController/api_001

# 查詢受保護資源
curl -H "user: alice" http://localhost:8080/casbinTest/HelloController/api_003
```

#### 3. 觸發 Webhook（模擬 Casdoor 事件）

```bash
curl -X POST http://localhost:8080/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-role",
    "operationType": "add",
    "object": {
      "owner": "built-in",
      "name": "viewer"
    }
  }'
```

#### 4. 查看日誌

應用日誌將顯示：
```
[WebhookController] 調用 Casdoor API 獲取角色 built-in/viewer 的完整權限信息
[CasdoorApiClient] 成功調用 Casdoor API：http://localhost:8000/api/get-role?id=built-in/viewer
[WebhookController] 成功從 Casdoor 獲取角色 built-in/viewer 的 3 個權限
[WebhookController] 角色 viewer 已添加權限: GET /HelloController/api_001
[WebhookController] 角色 viewer 已添加權限: GET /HelloController/api_002
[WebhookController] 角色 viewer 已添加權限: GET /HelloController/api_003
```

---

## 已淘汰方法

已移除或標記為 `@Deprecated`：
- `inferPermissionsFromRoleName()` - 權限推論方法
- `extractPermissions()` - 從 payload 提取權限方法

這些方法不再使用，因為權限信息現在直接從 Casdoor API 獲取。

---

## 可能的後續改進

1. **緩存機制**：實現角色權限緩存，減少 API 調用
2. **非同步處理**：使用 `@Async` 異步處理 webhook，提升性能
3. **數據庫持久化**：將角色權限同步到本地數據庫作為備份
4. **監控和告警**：添加 API 調用失敗的監控和告警

---

## 總結

✅ **Casdoor API 集成完成**

核心改進：
1. 不再依賴推論或 payload 提取
2. 調用 Casdoor REST API 獲取完整、權威的角色權限信息
3. 確保 Casbin policy.csv 與 Casdoor 保持同步
4. 提高系統可維護性和可靠性

