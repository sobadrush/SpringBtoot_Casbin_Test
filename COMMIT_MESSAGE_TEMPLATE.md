feat(webhook): implement permission inference from role name

**Problem:**
- Casdoor webhook payload's "object" field does not contain "permissions"
- This is normal behavior: Casdoor directly serializes HTTP request body, and Role 
  permissions are stored separately
- Previous implementation failed to update Casbin because permissions were missing

**Solution:**
- Added `inferPermissionsFromRoleName()` method to deduce permissions based on role name
- Updated `handleAddRole()` and `handleUpdateRole()` to use permission inference
- Maintains fallback: tries to extract permissions from webhook first, then infers if missing

**Changes:**
- WebhookController.java
  - New method: `inferPermissionsFromRoleName()` (lines 360-398)
    Maps role names to permissions:
    - role_api_001 → /HelloController/api_001, GET
    - role_api_002 → /HelloController/api_002, GET
    - role_api_003 → /HelloController/api_003, GET
  - Modified: `handleAddRole()` (lines 109-157)
    Now infers permissions when webhook payload doesn't contain them
  - Modified: `handleUpdateRole()` (lines 160-202)
    Now infers permissions when webhook payload doesn't contain them

**Documentation:**
- Added WEBHOOK_PAYLOAD_ANALYSIS.md: Technical analysis of the issue
- Added WEBHOOK_DIAGNOSIS.md: Quick diagnosis guide and FAQ
- Added WEBHOOK_SOLUTION_SUMMARY.md: Summary of solution and verification steps

**Benefits:**
- ✅ Automatic Casbin updates when webhook received
- ✅ Automatic policy.csv synchronization
- ✅ Better error handling with clear logging
- ✅ More maintainable and reliable webhook processing

**Testing:**
- Check logs for "webhook payload 中未找到 permissions, 嘗試根據角色名稱推斷權限"
- Verify policy.csv contains correct role-permission mappings
- Test API access with different users to confirm RBAC enforcement

**Related:**
- Casdoor webhook design: object field contains HTTP request body without permissions
- Role permissions stored separately in Casdoor database
- This is a workaround until Casdoor includes permissions in webhook payload

---

**繁體中文版本:**

修復: 實現基於角色名稱的權限推斷功能

**問題:**
- Casdoor webhook payload 中的 "object" 欄位不包含 "permissions"
- 這是正常行為: Casdoor 直接序列化 HTTP 請求 body，角色權限分開存儲
- 之前的實現因為沒有權限信息而無法更新 Casbin

**解決方案:**
- 新增 `inferPermissionsFromRoleName()` 方法，根據角色名稱推斷權限
- 更新 `handleAddRole()` 和 `handleUpdateRole()` 使用權限推斷
- 保持容錯機制: 優先從 webhook 提取，不存在時才推斷

**變更:**
- WebhookController.java
  - 新方法: `inferPermissionsFromRoleName()` (第 360-398 行)
    根據角色名稱映射權限:
    - role_api_001 → /HelloController/api_001, GET
    - role_api_002 → /HelloController/api_002, GET
    - role_api_003 → /HelloController/api_003, GET
  - 修改: `handleAddRole()` (第 109-157 行)
    webhook payload 中沒有權限時自動推斷
  - 修改: `handleUpdateRole()` (第 160-202 行)
    webhook payload 中沒有權限時自動推斷

**文檔:**
- 新增 WEBHOOK_PAYLOAD_ANALYSIS.md: 問題的技術分析
- 新增 WEBHOOK_DIAGNOSIS.md: 快速診斷指南和常見問題
- 新增 WEBHOOK_SOLUTION_SUMMARY.md: 解決方案總結和驗證步驟

**優點:**
- ✅ Webhook 接收時自動更新 Casbin
- ✅ 自動同步 policy.csv
- ✅ 更好的錯誤處理和清晰的日誌
- ✅ 更易維護和可靠的 webhook 處理

**測試:**
- 檢查日誌中是否出現 "webhook payload 中未找到 permissions, 嘗試根據角色名稱推斷權限"
- 驗證 policy.csv 包含正確的角色-權限映射
- 測試不同用戶的 API 訪問以確認 RBAC 執行
