# Casbin 權限控管測試專案

## 專案說明

本專案使用 Casbin 對 API 進行 RBAC（基於角色的訪問控制）權限管理。

## 權限配置

### 角色定義
- **admin**：擁有所有 API 的訪問權限
- **user**：可以訪問 api_001 和 api_002
- **guest**：只能訪問 api_001

### 使用者與角色映射
- alice -> admin
- bob -> user
- charlie -> guest
- 未提供使用者 -> guest（預設）

### API 權限表

| API                       | admin        | user | guest |
|---------------------------|--------------|------|-------|
| /HelloController/api_001  | ✅            | ✅    | ✅     |
| /HelloController/api_002  | ✅            | ✅    | ❌     |
| /HelloController/api_003  | ✅            | ❌    | ❌     |
| /HelloController/sayHello | 不控管（所有人都可訪問） |

## 測試方法

使用 HTTP Header `user` 來指定使用者：

```http
GET http://localhost:8080/casbinTest/HelloController/api_001
user: alice
```

## 問題排查

### 如果 request.getRequestURI() 和 request.getMethod() 為空字串

這個問題很罕見，可能的原因：

1. **請求被其他攔截器或過濾器修改**：檢查是否有其他攔截器在 CasbinInterceptor 之前執行
2. **使用了代理或包裝的 Request 物件**：某些框架會包裝原始的 HttpServletRequest
3. **Spring Security 的影響**：如果有配置 Spring Security，可能會影響 Request 物件

### 調試步驟

1. 查看完整的日誌輸出，特別注意：
    - Request 物件的類型
    - Context Path、Servlet Path 的值
    - Request URL 的值

2. 檢查 WebMvcConfig 的攔截器順序：
   ```java
   registry.addInterceptor(casbinInterceptor)
           .addPathPatterns("/HelloController/api_*")
           .order(0);  // 設置較高的優先級
   ```

3. 嘗試使用 ServletRequest 的其他方法：
    - `request.getServletPath()`
    - `request.getContextPath()`
    - `request.getRequestURL()`

## 配置文件位置

- Model 配置：`src/main/resources/casbin/model.conf`
- Policy 配置：`src/main/resources/casbin/policy.csv`

## 動態修改權限

如需在運行時修改權限，可以使用 Enforcer 的 API：

```java
// 添加權限
enforcer.addPolicy("role", "/path", "GET");

