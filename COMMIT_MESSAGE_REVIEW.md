feat(casdoor-integration): 實現 Casdoor API 直接調用以獲取角色權限

## 摘要

將權限同步方式從推論/payload 提取改為直接調用 Casdoor REST API，確保獲取完整、權威的角色權限信息。

## 變更內容

### 新增文件

1. **CasdoorProperties.java**
   - Spring @ConfigurationProperties 配置類
   - 讀取 application.properties 中的 Casdoor 服務器配置
   - 屬性：serverUrl, clientId, clientSecret, organization

2. **CasdoorApiClient.java**
   - 使用 OkHttpClient 4.11.0 實現 HTTP 通訊
   - 核心方法：getRoleWithPermissions(organization, roleName)
   - 調用 Casdoor /api/get-role 端點
   - 內部數據類：CasdoorRole（含 permissions 列表）、CasdoorPermission
   - 完整的錯誤處理和日誌記錄

### 修改文件

1. **pom.xml**
   - 新增依賴：com.squareup.okhttp3:okhttp:4.11.0

2. **application.properties**
   - 新增 Casdoor 配置段：
     ```properties
     casdoor.server-url=http://localhost:8000
     casdoor.client-id=
     casdoor.client-secret=
     casdoor.organization=built-in
     ```

3. **WebhookController.java**
   - 注入 CasdoorApiClient 依賴
   - 修改 handleAddRole()：
     * 提取 organization（owner）和 roleName（name）
     * 調用 casdoorApiClient.getRoleWithPermissions()
     * 遍歷返回的 permissions 列表
     * 為每個 permission 調用 enforcer.addPolicy()
   
   - 修改 handleUpdateRole()：
     * 先清空舊權限：enforcer.removeFilteredPolicy(0, roleName)
     * 再添加新權限（同 handleAddRole）
   
   - 新增輔助方法：extractOrganization() 提取組織名稱

### 移除/淘汰

- 移除 @Deprecated 的 inferPermissionsFromRoleName() 方法
- 移除 @Deprecated 的 extractPermissions() 方法
- 不再從 webhook payload 中推論或提取權限

## 工作流程

```
Webhook 事件 → 提取 org/role → 調用 Casdoor API 
→ 獲取完整 permissions 列表 
→ 更新 Casbin enforcer 
→ 保存 policy.csv
```

## 編譯驗證

✅ 全部通過
```
[INFO] Compiling 8 source files with javac [debug parameters release 21]
[INFO] BUILD SUCCESS
```

## 測試驗證

本地測試命令（見 CASDOOR_API_INTEGRATION_SUMMARY.md）

## 破壞性改變

無 - 完全向後兼容

## 相關 Issue

用戶反饋："不是要调用 Casdoor API 获取完整的角色权限信息？為什麼變成推論權限了？這樣不對"

## Reviewers

請審閱：
- [ ] Casdoor API 調用實現是否正確
- [ ] 錯誤處理是否充分
- [ ] 日誌記錄是否清晰
- [ ] 配置屬性是否完整
