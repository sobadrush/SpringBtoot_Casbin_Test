# 變更摘要 (Conventional Commits 格式)

## feat(webhook): 實現 Casdoor webhook 動態權限管理

**類型**: feat (新功能)
**範圍**: webhook  
**日期**: 2025-10-19

### 描述

實現 Casdoor webhook 的完整動態權限管理功能，支持即時同步角色、權限和使用者-角色映射變更。

### 舊行為 ❌

- webhook 端點只執行 `enforcer.loadPolicy()` 重新載入靜態 policy.csv
- Casdoor 的權限變更無法同步到應用
- 權限管理功能形同虛設

### 新行為 ✅

- 解析 webhook payload 中的 action 類型
- 根據不同操作（add-role/update-role/delete-role 等）調用相應的 Enforcer API
- 權限變更立即生效，無需重啟應用
- 提供詳細的日誌和錯誤處理

### 支持的操作

1. **add-role**: 創建新角色並指定初始權限
2. **update-role**: 更新角色的全部權限
3. **delete-role**: 完全刪除角色及其相關規則
4. **add-permission**: 為角色添加單個權限
5. **delete-permission**: 移除角色的單個權限
6. **add-user-role**: 為使用者分配角色
7. **remove-user-role**: 撤銷使用者角色

### 技術改進

1. **Enforcer API 直接調用**
   - `enforcer.addPolicy()` / `removePolicy()` - 權限管理
   - `enforcer.removeFilteredPolicy()` - 批量刪除
   - `enforcer.addRoleForUser()` / `deleteRoleForUser()` - 角色映射
   - `enforcer.savePolicy()` - 持久化變更

2. **完整的錯誤處理**
   - 驗證 API 金鑰（x-api-key Header）
   - 檢查必要欄位是否為空
   - 捕獲異常並記錄詳細的錯誤信息

3. **標準化響應格式**
   ```json
   {"success": true/false, "message": "..."}
   ```

4. **詳細的日誌追蹤**
   - INFO 級別：操作詳情和成功結果
   - WARN 級別：邊界情況（如重複添加、不存在的規則等）
   - ERROR 級別：異常和系統錯誤

### 新增檔案

1. `docs/WEBHOOK_GUIDE.md` - 詳細的實作指南
   - 支持的操作類型說明
   - 完整的 curl 範例
   - 生產環境建議

2. `docs/WEBHOOK_CHANGES.md` - 改進摘要
   - 問題陳述和解決方案
   - 使用範例
   - 測試步驟

3. `httpTest/webhook-test.http` - 完整測試用例
   - 7 種基本操作測試
   - 完整的工作流程測試

### 修改檔案

1. `src/main/java/.../controller/WebhookController.java`
   - 重寫 `permissionChanged()` 方法
   - 新增 7 個私有 handler 方法
   - 改進響應類型和日誌

2. `.github/copilot-instructions.md`
   - 更新 webhook 實現說明
   - 補充完整的 handler 列表

### 測試驗證

✅ Maven 編譯通過（無語法錯誤）
✅ 所有 handler 方法已實現並記錄日誌
✅ 提供完整的 HTTP 測試用例

### 向後相容性

⚠️ **API 變更**（不相容）
- 舊的簡單 webhook 實現已完全替換
- Casdoor webhook 配置無需更改，但 payload 格式應符合新的 action 類型定義

### 下一步建議

1. **資料庫持久化**（推薦）
   - 使用 MySQL/PostgreSQL 適配器替代檔案
   - 確保應用重啟後權限持久化

2. **非同步處理**（可選）
   - 使用 `@Async` 異步處理 webhook 以避免阻塞

3. **事件驅動**（可選）
   - 發布 `PermissionChangedEvent` 通知其他服務

---

## 相關 Issues

- 解決：Casdoor webhook 無法同步權限變更
- 改進：從被動重新載入改為主動解析應用

## Breaking Changes

無直接的 breaking changes，但 webhook 的實現邏輯完全改變。
確保 Casdoor 的 webhook 配置包含正確的 action 字段。
