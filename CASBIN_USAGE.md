# Casbin 權限控管使用說明

## 功能概述

本專案已整合 Casbin 進行 API 權限控管，採用 RBAC（Role-Based Access Control）模型。

## 權限規則

### 角色與權限對照表

| API 端點                      | admin        | user | guest |
|-----------------------------|--------------|------|-------|
| `/HelloController/api_001`  | ✅            | ✅    | ✅     |
| `/HelloController/api_002`  | ✅            | ✅    | ❌     |
| `/HelloController/api_003`  | ✅            | ❌    | ❌     |
| `/HelloController/sayHello` | 不受控管（所有人可訪問） |

### 使用者角色映射

- `alice` → admin 角色
- `bob` → user 角色  
- `charlie` → guest 角色
- 未提供使用者 → guest 角色（預設）

## 使用方式

### 在 HTTP 請求中指定使用者

透過 HTTP Header `user` 來指定當前使用者：

```http
GET http://localhost:8080/casbinTest/HelloController/api_001
user: alice
```

### 測試案例

專案已提供完整的測試文件：`httpTest/test.http`

#### 測試 1：guest 訪問 api_001（應該成功）
```http
GET http://localhost:8080/casbinTest/HelloController/api_001
```

#### 測試 2：guest 訪問 api_002（應該被拒絕）
```http
GET http://localhost:8080/casbinTest/HelloController/api_002
user: charlie
```

#### 測試 3：admin 訪問所有 API（應該全部成功）
```http
GET http://localhost:8080/casbinTest/HelloController/api_003
user: alice
```

## 配置文件說明

### Model 配置（`casbin/model.conf`）

定義了 RBAC 權限模型：
- `[request_definition]`：請求格式（主體、對象、動作）
- `[policy_definition]`：策略格式
- `[role_definition]`：角色繼承關係
- `[matchers]`：匹配規則

### Policy 配置（`casbin/policy.csv`）

定義了具體的權限規則：

```csv
# 角色權限
p, admin, /HelloController/api_001, GET
p, admin, /HelloController/api_002, GET
p, admin, /HelloController/api_003, GET
p, user, /HelloController/api_001, GET
p, user, /HelloController/api_002, GET
p, guest, /HelloController/api_001, GET

# 使用者角色映射
g, alice, admin
g, bob, user
g, charlie, guest
```

## 核心組件

### 1. CasbinConfig
- 負責初始化 Casbin Enforcer
- 載入 model 和 policy 配置

### 2. CasbinInterceptor
- 攔截受控管的 API 請求
- 從 HTTP Header 獲取使用者身份
- 使用 Casbin Enforcer 驗證權限
- 權限不足時返回 403 Forbidden

### 3. WebMvcConfig
- 註冊 CasbinInterceptor
- 配置需要攔截的 API 路徑

## 日誌說明

### 權限驗證成功
```
權限驗證 - 使用者: alice, 路徑: /HelloController/api_001, 方法: GET
權限驗證通過 - 使用者: alice 訪問 GET /HelloController/api_001
```

### 權限驗證失敗
```
權限驗證 - 使用者: charlie, 路徑: /HelloController/api_002, 方法: GET
權限不足 - 使用者: charlie 無權訪問 GET /HelloController/api_002
```

## 動態權限管理

如需在運行時動態修改權限，可注入 Enforcer 並使用以下 API：

```java
@Autowired
private Enforcer enforcer;

// 添加權限
enforcer.addPolicy("user", "/HelloController/api_003", "GET");

// 移除權限
enforcer.removePolicy("user", "/HelloController/api_003", "GET");

// 為使用者分配角色
enforcer.addRoleForUser("david", "admin");

// 移除使用者角色
enforcer.deleteRoleForUser("david", "admin");

// 儲存變更到檔案（如果使用 FileAdapter）
enforcer.savePolicy();
```

## 擴展建議

### 1. 整合 JWT Token
建議將使用者身份驗證改為從 JWT Token 中提取：

```java
String token = request.getHeader("Authorization");
String user = JwtUtil.getUserFromToken(token);
```

### 2. 整合資料庫
可以將 policy 儲存到資料庫中，使用 Casbin 的 Adapter：
- MySQL Adapter
- PostgreSQL Adapter
- MongoDB Adapter

### 3. 細粒度權限控管
可以擴展 matcher 規則，支援更細粒度的權限控管：
- 資源 ID 層級控管
- 欄位層級控管
- 條件式權限

## 注意事項

1. **生產環境部署**：確保 policy.csv 配置正確且安全
2. **效能考量**：Casbin 會快取權限規則，效能影響很小
3. **安全性**：實際應用中應該使用 JWT 或 Session 進行身份驗證，而非簡單的 Header

