# 改進摘要：Webhook 動態權限管理

## 問題陳述

**舊實作的缺陷**：
- Casdoor 進行「add-role」「update-role」「delete-role」時發送 webhook
- 但 `permissionChanged()` 只是呼叫 `enforcer.loadPolicy()` 重新載入 policy.csv
- 因為 policy.csv 是靜態檔案，Casdoor 的變更無法寫入其中
- 導致權限更新完全無效 ❌

## 解決方案

### 核心改進

將 webhook handler 從**被動重新載入**改為**主動解析並應用變更**：

```
舊流程：webhook → loadPolicy() → (重讀相同檔案)
新流程：webhook → 解析 action type → 調用相應的 Enforcer API → savePolicy()
```

### 實現細節

#### 1️⃣ 支持 7 種操作類型

| 操作 | 方法 | 用途 |
|------|------|------|
| `add-role` | `handleAddRole()` | 創建新角色並指定權限 |
| `update-role` | `handleUpdateRole()` | 替換角色的全部權限 |
| `delete-role` | `handleDeleteRole()` | 刪除角色及其所有相關規則 |
| `add-permission` | `handleAddPermission()` | 為角色添加單個權限 |
| `delete-permission` | `handleDeletePermission()` | 移除角色的單個權限 |
| `add-user-role` | `handleAddUserRole()` | 為使用者分配角色 |
| `remove-user-role` | `handleRemoveUserRole()` | 撤銷使用者角色 |

#### 2️⃣ Enforcer API 使用

```java
// 權限管理
enforcer.addPolicy(roleName, resource, method);
enforcer.removePolicy(roleName, resource, method);
enforcer.removeFilteredPolicy(0, roleName);  // 刪除該角色的所有權限

// 角色映射
enforcer.addRoleForUser(userId, roleName);
enforcer.deleteRoleForUser(userId, roleName);
enforcer.removeFilteredGroupingPolicy(1, roleName);

// 持久化
enforcer.savePolicy();  // 保存到檔案或資料庫
```

#### 3️⃣ 詳細的日誌和錯誤處理

```java
log.info("新增角色: {}", roleName);
log.info("角色 {} 已添加權限: {} {}", roleName, action, resource);
log.warn("角色 {} 權限已存在或添加失敗", roleName);
```

#### 4️⃣ 回應格式標準化

```json
// 成功
{"success": true, "message": "Permission updated successfully"}

// 失敗
{"success": false, "message": "Error processing webhook: ..."}
```

## 使用範例

### 場景 1：添加新角色

```bash
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-role",
    "roleName": "viewer",
    "permissions": [
      {"resource": "/HelloController/api_001", "action": "GET"}
    ]
  }'
```

**結果**：
- ✅ viewer 角色立即創建
- ✅ 權限規則即時生效
- ✅ 可立即用 `user: <username>` + role mapping 驗證

### 場景 2：更新角色權限

```bash
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "update-role",
    "roleName": "user",
    "permissions": [
      {"resource": "/HelloController/api_001", "action": "GET"},
      {"resource": "/HelloController/api_002", "action": "GET"},
      {"resource": "/HelloController/api_003", "action": "GET"}
    ]
  }'
```

**結果**：
- ✅ 舊權限全部清除
- ✅ 新權限立即生效
- ✅ user 角色現在可訪問所有 API

### 場景 3：為使用者分配角色

```bash
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-user-role",
    "userId": "henry",
    "roleName": "admin"
  }'

# 立即測試
curl -X GET http://localhost:8080/casbinTest/HelloController/api_003 \
  -H "user: henry"
# 結果：✅ 成功（henry 擁有 admin 角色的所有權限）
```

## 檔案變更清單

### 修改檔案
- ✅ `src/main/java/.../controller/WebhookController.java`
  - 移除簡單的 `loadPolicy()` 呼叫
  - 添加 7 個 handler 方法
  - 新增詳細的日誌和錯誤處理
  - 改進響應格式

### 新增檔案
- ✅ `.github/copilot-instructions.md` - 已更新 webhook 章節
- ✅ `httpTest/webhook-test.http` - 完整的 webhook 測試用例
- ✅ `docs/WEBHOOK_GUIDE.md` - 詳細的實作指南
- ✅ `docs/WEBHOOK_CHANGES.md` - 此文件

## 測試步驟

1. **啟動應用**
   ```bash
   ./mvnw spring-boot:run
   ```

2. **使用 webhook-test.http 測試**
   - 在 VS Code 中開啟 `httpTest/webhook-test.http`
   - 點擊各個請求前的「Send Request」按鈕
   - 觀察日誌輸出確認權限已更新

3. **驗證權限變更**
   ```bash
   # 測試新角色
   curl -H "user: newuser" http://localhost:8080/casbinTest/HelloController/api_001
   ```

## 邊界情況和容錯

| 情況 | 處理方式 |
|------|---------|
| 重複添加相同權限 | 返回 false 但不拋異常，應用繼續運行 |
| payload 缺少必要欄位 | 早期返回，記錄警告，返回 200 OK |
| `savePolicy()` 失敗 | 捕獲異常，權限保留在記憶體中 |
| 無效 API 金鑰 | 返回 403 Forbidden，拒絕處理 |

## 長期改進方向

### 推薦方案 1：資料庫持久化

```java
// 使用 MySQL 適配器替代檔案
@Bean
public Enforcer enforcer(DataSource dataSource) {
    Adapter adapter = new MysqlAdapter(dataSource);
    return new Enforcer("clasbin/model.conf", adapter);
}
```

**優勢**：
- 應用重啟後保持權限變更
- 支持多實例部署
- 審計追蹤

### 推薦方案 2：非同步處理

```java
@Async
private void asyncProcessPermissionChange(Map<String, Object> payload) {
    // 長時間操作...
}
```

### 推薦方案 3：事件驅動

```java
eventPublisher.publishEvent(new PermissionChangedEvent(...));
```

## 性能考量

- **記憶體中的操作**：`addPolicy()` 等方法都是 O(1) 級別
- **`savePolicy()`**：取決於適配器
  - 檔案適配器：O(n) 其中 n = 規則數量
  - 資料庫適配器：取決於 DB，通常 < 100ms
- **無 API 呼叫延遲**：變更對 `enforcer.enforce()` 的影響是即時的

## 總結

✅ **改進前**：webhook 無法同步 Casdoor 的權限變更
✅ **改進後**：支持 7 種操作，即時更新，詳細日誌

下一步建議使用 MySQL 或 PostgreSQL 適配器來實現持久化。
