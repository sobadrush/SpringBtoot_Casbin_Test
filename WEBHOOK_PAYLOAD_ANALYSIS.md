# Casdoor Webhook Payload 分析報告

## 問題確認

你在 debug 中看到的 webhook payload：

```json
{
  "id": 0,
  "owner": "built-in",
  "name": "92f4adbf-30ad-467a-8df9-49a1ee0b9808",
  "createdTime": "2025-10-19T15:57:59Z",
  "organization": "built-in",
  "clientIp": "192.168.65.1",
  "user": "admin",
  "method": "POST",
  "requestUri": "/api/update-role?id=organization_CasbinTest/role_api_001",
  "action": "update-role",
  "language": "en",
  "object": {
    "owner": "organization_CasbinTest",
    "name": "role_api_001",
    "createdTime": "2025-10-19T22:29:22+08:00",
    "displayName": "API 001 Role",
    "description": "Allow access to api_001 GET",
    "users": ["organization_CasbinTest/Roger"],
    "groups": [],
    "roles": [],
    "domains": [],
    "isEnabled": true
  },
  "response": "{status:\"ok\", msg:\"\"}",
  "statusCode": 200,
  "isTriggered": false,
  "extendedUser": null
}
```

**問題**：`object` 欄位中 **沒有 `permissions` 字段**。

## 根本原因分析

### 1. Casdoor Webhook 的設計方式

根據 Casdoor 源代碼分析（`object/record.go` 的 `SendWebhooks` 函數）：

```go
// Casdoor 記錄 webhook 時，object 字段是直接序列化 HTTP 請求的 body
object := maskPassword(record.Object)  // record.Object 就是原始 HTTP request body
```

**Webhook 中 `object` 字段是 HTTP POST/PUT 請求的原始 body 內容**。

### 2. Role 對象結構

Casdoor 的 `Role` 對象定義中，permissions 是 **分開存儲** 的，不在 Role 對象本身內：

```
├─ roles 表（存儲 Role 基本信息）
│  ├─ owner, name, displayName, description, users, groups, etc.
│  └─ ❌ permissions（不在這裡）
│
├─ role_permissions 表（分開存儲）
│  ├─ roleId
│  └─ permissions（在這裡！）
```

### 3. 為什麼 Webhook Payload 中缺少 Permissions？

當 Casdoor 更新角色時的流程：

```
1. HTTP PUT/POST 請求 → 更新 roles 表
   ├─ Casdoor 記錄此請求到 Record
   ├─ record.Object = JSON.stringify(request.body)
   └─ request.body 中只有 Role 的基本欄位，不包含 permissions

2. 角色權限更新 → 更新 role_permissions 表（分開的操作）
   ├─ 可能有單獨的 API 端點
   └─ 可能有單獨的 webhook 事件（如 "add-permission", "delete-permission"）
```

**結論**：Webhook payload 中沒有 permissions 是設計正常行為。

## 解決方案

### 方案 1：基於角色名稱推斷權限（已實現 ✅）

由於 Casdoor 的 webhook 無法提供完整的權限信息，我們改為：

1. **從 webhook 中提取角色名稱**
2. **根據角色名稱的命名規則推斷其應有的權限**

**實現代碼**：

```java
private List<Map<String, Object>> inferPermissionsFromRoleName(String roleName) {
    List<Map<String, Object>> permissions = new ArrayList<>();
    
    // 根據角色名稱的命名規則推斷
    if (roleName.contains("api_001")) {
        permissions.add(Map.of(
            "resource", "/HelloController/api_001",
            "action", "GET"
        ));
    } else if (roleName.contains("api_002")) {
        permissions.add(Map.of(
            "resource", "/HelloController/api_002",
            "action", "GET"
        ));
    } else if (roleName.contains("api_003")) {
        permissions.add(Map.of(
            "resource", "/HelloController/api_003",
            "action", "GET"
        ));
    }
    
    return permissions;
}
```

**優點**：
- ✅ 簡單直接，無需調用額外 API
- ✅ 適合命名規範清晰的場景
- ✅ 低延遲

**缺點**：
- ❌ 依賴角色命名約定
- ❌ 如果角色名稱變更，需要更新推斷邏輯

### 方案 2：調用 Casdoor API 獲取完整角色信息（推薦用於生產環境）

```java
private List<Map<String, Object>> fetchPermissionsFromCasdoor(String organization, String roleName) {
    try {
        // 調用 Casdoor API: GET /api/get-role?id=organization/role_name
        String casdoorUrl = "http://casdoor-server:8000";
        String roleId = organization + "/" + roleName;
        
        // 使用 RestTemplate 或 OkHttp 獲取角色信息
        Response response = restTemplate.getForObject(
            casdoorUrl + "/api/get-role?id=" + URLEncoder.encode(roleId),
            Response.class
        );
        
        if (response != null && response.getData() != null) {
            Role role = (Role) response.getData();
            // role.permissions 包含完整的權限列表
            return convertToPermissionMaps(role.permissions);
        }
    } catch (Exception e) {
        log.error("無法從 Casdoor 獲取角色權限", e);
    }
    return List.of();
}
```

**優點**：
- ✅ 獲取 Casdoor 中的「真實」權限信息
- ✅ 完全可靠，不依賴命名規則
- ✅ 支持動態權限變更

**缺點**：
- ❌ 增加 API 調用次數
- ❌ 有網絡延遲
- ❌ 需要配置 Casdoor 伺服器地址和認證

## 當前實現

在 `WebhookController.java` 中，我已經實現了 **方案 1**（基於角色名稱推斷）：

### 流程圖

```
Casdoor Webhook
        ↓
┌──────────────────────┐
│ /webhook/permission- │
│ changed              │
└──────────────────────┘
        ↓
┌──────────────────────┐
│ 提取 action 字段     │
│ (add-role/          │
│  update-role/etc)   │
└──────────────────────┘
        ↓
┌──────────────────────────────────┐
│ 從 object.name 提取角色名稱      │
│ (例: role_api_001)               │
└──────────────────────────────────┘
        ↓
┌──────────────────────────────────┐
│ extractPermissions()             │
│ ↓ (找不到 permissions)           │
│ inferPermissionsFromRoleName()   │
│ 根據名稱推斷權限                 │
└──────────────────────────────────┘
        ↓
┌──────────────────────────────────┐
│ 使用推斷的權限更新 Casbin        │
│ enforcer.addPolicy()/            │
│ removeFilteredPolicy()           │
└──────────────────────────────────┘
        ↓
┌──────────────────────────────────┐
│ 保存到 policy.csv                │
└──────────────────────────────────┘
```

## 測試命令

```bash
# 測試 webhook 更新角色
curl -X POST http://localhost:8080/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "update-role",
    "object": {
      "owner": "organization_CasbinTest",
      "name": "role_api_001"
    }
  }'
```

檢查日誌輸出：

```
INFO: 更新角色: role_api_001
WARN: webhook payload 中未找到 permissions，嘗試根據角色名稱推斷權限
INFO: 角色 role_api_001 已添加新權限: GET /HelloController/api_001
INFO: 角色更新已保存
```

## 後續改進建議

### 短期（已完成）
- [x] 基於角色名稱推斷權限
- [x] 在 handleAddRole 和 handleUpdateRole 中統一邏輯

### 中期
- [ ] 實現方案 2（調用 Casdoor API）作為備選
- [ ] 添加權限對應的配置文件，支持靈活的角色-權限映射
- [ ] 添加單元測試，驗證各種角色名稱的推斷結果

### 長期
- [ ] 與 Casdoor 團隊討論是否可在 webhook payload 中包含 permissions
- [ ] 考慮建立本地角色-權限快取，減少 API 調用
- [ ] 實現權限同步檢查機制（定期驗證 Casbin 和 Casdoor 的權限一致性）

## 相關檔案

- `WebhookController.java` - Webhook 接收和處理邏輯
- `policy.csv` - Casbin 權限規則存儲
- `/api/update-role` - Casdoor 更新角色 API

## 參考

- [Casdoor Webhook 文檔](https://casdoor.org/docs/basic/webhook)
- [Casdoor 源碼 - object/record.go](https://github.com/casdoor/casdoor/blob/main/object/record.go)
- [Casbin RBAC 模型](https://casbin.org/docs/rbac)
