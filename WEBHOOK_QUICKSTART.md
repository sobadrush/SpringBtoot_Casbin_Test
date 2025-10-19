# 🚀 WebhookController 改進 - 快速開始指南

## 📋 改進摘要

您的 `WebhookController` 已升級，從**靜態重新載入**改為**動態權限管理**。

### 問題 ❌ → 解決方案 ✅

| 問題 | 舊實作 | 新實作 |
|------|-------|-------|
| Casdoor 角色變更無法同步 | `loadPolicy()` 只重讀相同檔案 | 直接調用 Enforcer API，即時更新 |
| 支持的操作 | 無 | 7 種操作（add/update/delete 角色、權限、角色映射） |
| 錯誤處理 | 基礎 | 完整驗證、日誌、錯誤捕獲 |
| 響應格式 | 純文本 | 結構化 JSON（success/message） |

---

## 🎯 核心功能

### 支持的 7 種操作

1. **add-role** - 創建新角色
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

2. **update-role** - 更新角色權限
   ```bash
   {
     "action": "update-role",
     "roleName": "user",
     "permissions": [
       {"resource": "/HelloController/api_001", "action": "GET"},
       {"resource": "/HelloController/api_002", "action": "GET"}
     ]
   }
   ```

3. **delete-role** - 刪除角色
   ```bash
   {
     "action": "delete-role",
     "roleName": "viewer"
   }
   ```

4. **add-permission** - 為角色添加權限
   ```bash
   {
     "action": "add-permission",
     "roleName": "user",
     "resource": "/HelloController/api_003",
     "method": "GET"
   }
   ```

5. **delete-permission** - 移除權限
   ```bash
   {
     "action": "delete-permission",
     "roleName": "user",
     "resource": "/HelloController/api_003",
     "method": "GET"
   }
   ```

6. **add-user-role** - 為使用者分配角色
   ```bash
   {
     "action": "add-user-role",
     "userId": "alice",
     "roleName": "admin"
   }
   ```

7. **remove-user-role** - 撤銷使用者角色
   ```bash
   {
     "action": "remove-user-role",
     "userId": "alice",
     "roleName": "admin"
   }
   ```

---

## 🧪 測試步驟

### 方法 1：使用 HTTP 測試檔案（推薦）

1. 啟動應用
   ```bash
   ./mvnw spring-boot:run
   ```

2. 在 VS Code 中開啟 `httpTest/webhook-test.http`

3. 點擊每個請求旁的「Send Request」按鈕

4. 檢查應用日誌確認權限已更新

### 方法 2：使用 curl 手動測試

#### 測試流程

```bash
# 1️⃣ 創建新角色
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-role",
    "roleName": "editor",
    "permissions": [
      {"resource": "/HelloController/api_001", "action": "GET"}
    ]
  }'

# 2️⃣ 為使用者分配角色
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "add-user-role",
    "userId": "iris",
    "roleName": "editor"
  }'

# 3️⃣ 驗證權限已生效
curl -X GET http://localhost:8080/casbinTest/HelloController/api_001 \
  -H "user: iris"
# 預期：200 OK {"message":"API 001"}

# 4️⃣ 驗證沒有的權限被拒絕
curl -X GET http://localhost:8080/casbinTest/HelloController/api_002 \
  -H "user: iris"
# 預期：403 Forbidden {"error":"權限不足",...}

# 5️⃣ 更新角色，添加更多權限
curl -X POST http://localhost:8080/casbinTest/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{
    "action": "update-role",
    "roleName": "editor",
    "permissions": [
      {"resource": "/HelloController/api_001", "action": "GET"},
      {"resource": "/HelloController/api_002", "action": "GET"}
    ]
  }'

# 6️⃣ 驗證新權限立即生效
curl -X GET http://localhost:8080/casbinTest/HelloController/api_002 \
  -H "user: iris"
# 預期：200 OK {"message":"API 002"}
```

---

## 📊 應用日誌

### 成功執行的日誌

```log
INFO  Casdoor webhook - action: add-role, operationType: add, payload: {...}
INFO  新增角色: editor
INFO  角色 editor 已添加權限: GET /HelloController/api_001
INFO  Casbin 權限策略已保存
INFO  權限已成功更新
```

### 需要注意的日誌

```log
WARN  角色 editor 權限已存在或添加失敗: GET /HelloController/api_001
WARN  保存權限策略失敗（使用記憶體模式）: 無法寫入檔案...
```

---

## 🔑 API 金鑰管理

### 安全驗證

所有 webhook 請求**必須**包含正確的 `x-api-key` Header：

```java
// WebhookController.java
String expectedApiKey = "aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789";
if (!expectedApiKey.equals(xApiKey)) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(Map.of("success", false, "message", "Invalid x-api-key"));
}
```

### 生產環境建議

❌ **不要**在程式碼中硬編碼密鑰：

```java
// 改為使用環境變數或配置檔
@Value("${casdoor.webhook.api-key}")
private String expectedApiKey;
```

---

## 🛠️ 響應格式

### 成功響應

```json
{
  "success": true,
  "message": "Permission updated successfully"
}
```
**HTTP 狀態碼**: 200 OK

### 失敗響應

```json
{
  "success": false,
  "message": "Error processing webhook: roleName 為空，無法新增角色"
}
```
**HTTP 狀態碼**: 500 Internal Server Error

### 未授權響應

```json
{
  "success": false,
  "message": "Invalid x-api-key"
}
```
**HTTP 狀態碼**: 403 Forbidden

---

## 📁 新增檔案清單

| 檔案 | 描述 |
|------|------|
| `docs/WEBHOOK_GUIDE.md` | 詳細的實作指南和完整 API 文檔 |
| `docs/WEBHOOK_CHANGES.md` | 改進摘要和測試步驟 |
| `httpTest/webhook-test.http` | 可直接執行的 HTTP 測試用例 |
| `COMMIT_MESSAGE.md` | Conventional Commits 格式的提交訊息 |

---

## ⚠️ 邊界情況

| 情況 | 行為 | 結果 |
|------|------|------|
| 重複添加相同權限 | `addPolicy()` 返回 false | 日誌警告，無異常 |
| 刪除不存在的權限 | `removePolicy()` 返回 false | 日誌警告，無異常 |
| payload 缺少必要欄位 | 檢查後早期返回 | 日誌警告，返回 200 OK |
| `savePolicy()` 失敗 | 捕獲異常 | 日誌警告，權限保留在記憶體中 |
| 無效 API 金鑰 | 立即拒絕 | 返回 403 Forbidden |

---

## 🚀 下一步改進方向

### 推薦方案 1：資料庫持久化 ⭐⭐⭐

```java
// CasbinConfig.java
@Bean
public Enforcer enforcer(DataSource dataSource) {
    String modelPath = ...;
    Adapter adapter = new MysqlAdapter(dataSource);  // 或 PostgreSQL
    return new Enforcer(modelPath, adapter);
}
```

**優勢**：
- 應用重啟後權限變更持久化
- 支持多實例/分佈式部署
- 便於審計追蹤

### 推薦方案 2：非同步處理 ⭐⭐

```java
@Async
private void asyncProcessPermissionChange(Map<String, Object> payload) {
    // 避免 webhook 被長時間操作阻塞
}
```

### 推薦方案 3：事件驅動 ⭐⭐

```java
eventPublisher.publishEvent(new PermissionChangedEvent(roleName, action));
// 其他組件可訂閱此事件做進一步處理
```

---

## 📞 常見問題

### Q: 權限變更後需要重啟應用嗎？

**A**: 不需要。權限立即在記憶體中生效。使用者下一次請求時會應用新規則。

### Q: 如果 webhook 調用失敗會怎樣？

**A**: 
- 返回 JSON 錯誤響應
- 日誌記錄詳細的錯誤信息
- 權限保持不變

### Q: 支持批量操作嗎？

**A**: 目前不支持。單次 webhook 呼叫只能執行一種操作。如需批量操作，請循環呼叫多次 webhook。

### Q: 應用重啟後權限會丟失嗎？

**A**: 是的（目前使用檔案適配器）。建議升級為資料庫適配器以持久化。

### Q: API 金鑰在哪裡定義？

**A**: 在 `WebhookController.java` 中，變數 `expectedApiKey`。生產環境應從環境變數或配置檔讀取。

---

## ✅ 驗收清單

- [ ] 應用已編譯通過（無語法錯誤）
- [ ] 應用已啟動（./mvnw spring-boot:run）
- [ ] 測試了至少 2 種操作（建議全部測試）
- [ ] 驗證了權限變更即時生效
- [ ] 檢查了應用日誌中的詳細信息
- [ ] 熟悉了各個新增/修改的檔案

---

## 📚 相關檔案參考

- 主實作：`src/main/java/.../controller/WebhookController.java`
- 測試用例：`httpTest/webhook-test.http`
- 詳細指南：`docs/WEBHOOK_GUIDE.md`
- 架構文檔：`.github/copilot-instructions.md`

---

祝您使用愉快！如有問題，請參考 `docs/WEBHOOK_GUIDE.md` 或檢查應用日誌。🎉
