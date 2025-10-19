# Webhook 動態權限管理指南

## 概述

改進後的 `WebhookController` 現在能夠**即時處理** Casdoor 發送的權限變更通知，而不是簡單地重新載入靜態檔案。

## 核心改進

### 舊實作的問題
```java
// ❌ 無效的做法
enforcer.loadPolicy();  // 只會重新讀取相同的 policy.csv，無法同步外部變更
```

### 新實作的優勢
```java
// ✅ 動態處理每種操作
if ("add-role".equalsIgnoreCase(action)) {
    handleAddRole(payload);        // 直接調用 Enforcer API
} else if ("update-role".equalsIgnoreCase(action)) {
    handleUpdateRole(payload);     // 直接調用 Enforcer API
}
// ... 支持的操作類型
```

## 支持的操作類型

### 1. 角色生命週期管理

#### a) 新增角色 (add-role)
```json
POST /webhook/permission-changed
x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789

{
  "action": "add-role",
  "roleName": "editor",
  "permissions": [
    {"resource": "/HelloController/api_001", "action": "GET"},
    {"resource": "/HelloController/api_002", "action": "POST"}
  ]
}
```

**後台操作**：
- 遍歷 permissions 陣列
- 為每個權限呼叫 `enforcer.addPolicy(role, resource, method)`
- 呼叫 `enforcer.savePolicy()` 保存變更

#### b) 更新角色 (update-role)
```json
{
  "action": "update-role",
  "roleName": "editor",
  "permissions": [
    {"resource": "/HelloController/api_001", "action": "GET"}
  ]
}
```

**後台操作**：
- 先呼叫 `enforcer.removeFilteredPolicy(0, roleName)` 清除舊權限
- 添加新的權限規則
- 呼叫 `enforcer.savePolicy()` 保存

#### c) 刪除角色 (delete-role)
```json
{
  "action": "delete-role",
  "roleName": "editor"
}
```

**後台操作**：
- 移除角色的所有權限規則
- 移除所有與該角色相關的使用者映射
- 呼叫 `enforcer.savePolicy()` 保存

### 2. 權限管理

#### a) 新增權限 (add-permission)
```json
{
  "action": "add-permission",
  "roleName": "user",
  "resource": "/HelloController/api_003",
  "method": "GET"
}
```

#### b) 刪除權限 (delete-permission)
```json
{
  "action": "delete-permission",
  "roleName": "user",
  "resource": "/HelloController/api_003",
  "method": "GET"
}
```

### 3. 使用者-角色映射

#### a) 新增使用者角色 (add-user-role)
```json
{
  "action": "add-user-role",
  "userId": "frank",
  "roleName": "admin"
}
```

**後台操作**：
- 呼叫 `enforcer.addRoleForUser(userId, roleName)`
- 使用者立即具有該角色的所有權限

#### b) 移除使用者角色 (remove-user-role)
```json
{
  "action": "remove-user-role",
  "userId": "frank",
  "roleName": "admin"
}
```

**後台操作**：
- 呼叫 `enforcer.deleteRoleForUser(userId, roleName)`
- 使用者失去該角色的權限

## API 金鑰驗證

所有 webhook 請求**必須**包含有效的 `x-api-key` Header：

```bash
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{...}'
```

❌ **沒有正確 API 金鑰的請求會被拒絕**（返回 403 Forbidden）

## 響應格式

### 成功
```json
{
  "success": true,
  "message": "Permission updated successfully"
}
```

### 失敗
```json
{
  "success": false,
  "message": "Error processing webhook: <error details>"
}
```

## 完整工作流範例

### 場景：添加新的編輯器角色

```bash
# 1. 創建 editor 角色，允許讀寫 API
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-role",
    "roleName": "editor",
    "permissions": [
      {"resource": "/HelloController/api_001", "action": "GET"},
      {"resource": "/HelloController/api_001", "action": "POST"},
      {"resource": "/HelloController/api_002", "action": "GET"}
    ]
  }'

# 2. 為 grace 分配 editor 角色
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-user-role",
    "userId": "grace",
    "roleName": "editor"
  }'

# 3. grace 訪問 api_001（✅ 成功）
curl -X GET http://localhost:8080/casbinTest/HelloController/api_001 \
  -H "user: grace"

# 4. 撤銷 grace 的 editor 角色
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "remove-user-role",
    "userId": "grace",
    "roleName": "editor"
  }'

# 5. grace 訪問 api_001（❌ 被拒絕）
curl -X GET http://localhost:8080/casbinTest/HelloController/api_001 \
  -H "user: grace"
```

## 日誌追蹤

應用會輸出詳細日誌幫助診斷：

```log
INFO  Casdoor webhook - action: add-role, operationType: add, payload: {...}
INFO  新增角色: editor
INFO  角色 editor 已添加權限: GET /HelloController/api_001
INFO  Casbin 權限策略已保存
INFO  權限已成功更新
```

## 邊界情況處理

| 情況 | 行為 |
|------|------|
| 重複添加相同權限 | `addPolicy()` 返回 false，日誌記錄警告，但不拋出異常 |
| 刪除不存在的權限 | `removePolicy()` 返回 false，日誌記錄警告 |
| payload 缺少必要欄位 | 檢查欄位是否為空，早期返回並記錄警告 |
| `savePolicy()` 失敗 | 捕獲異常，記錄警告（使用記憶體模式，應用重啟後失效） |
| 無效 API 金鑰 | 立即返回 403 Forbidden，不處理請求 |

## 生產環境建議

### 1. 持久化權限（資料庫）

改用資料庫適配器替代檔案：

```java
// CasbinConfig.java
@Bean
public Enforcer enforcer(DataSource dataSource) {
    String modelPath = ...;
    Adapter adapter = new JdbcAdapter(dataSource);  // MySQL/PostgreSQL
    return new Enforcer(modelPath, adapter);
}
```

**優勢**：
- 應用重啟後仍保持權限變更
- 支持分佈式部署

### 2. 異步處理

Webhook 請求的權限變更可能較耗時，建議異步化：

```java
@PostMapping("/permission-changed")
public ResponseEntity<Map<String, Object>> permissionChanged(...) {
    // 立即返回，後台處理
    asyncProcessPermissionChange(payload);
    return ResponseEntity.accepted().body(Map.of("success", true));
}

@Async
private void asyncProcessPermissionChange(Map<String, Object> payload) {
    // 長時間操作...
}
```

### 3. 權限變更通知

考慮在權限變更後發送通知：

```java
// 在各個 handler 結尾
eventPublisher.publishEvent(new PermissionChangedEvent(roleName, action));
```

### 4. Casdoor 配置

確保 Casdoor 的 webhook 設定：

```
Webhook URL: https://your-app.com/webhook/permission-changed
API Key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789 (與應用配置一致)
Events: role.added, role.updated, role.deleted
```

## 測試檔案

完整的測試案例已提供在 `httpTest/webhook-test.http`，可使用 VS Code REST Client 擴充功能進行測試。
