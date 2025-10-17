# Spring Boot 整合 Casbin 實現 RBAC 權限控管

本專案是一個範例，展示如何使用 Spring Boot 和 Casbin 實現一個基於角色的訪問控制（RBAC）系統。

## 專案架構

當一個 HTTP 請求到達時，`CasbinInterceptor` 會攔截該請求，並根據 Casbin 中定義的策略（Policy）來判斷當前使用者是否有權限訪問目標 API。

### 請求處理流程

```mermaid
sequenceDiagram
    participant User as 使用者
    participant SpringBoot as Spring Boot 應用
    participant CasbinInterceptor as 權限攔截器
    participant CasbinEnforcer as 權限執行器
    participant HelloController as API 控制器

    User->>SpringBoot: HTTP 請求 (e.g., GET /api/hello)
    SpringBoot->>CasbinInterceptor: 攔截請求
    CasbinInterceptor->>CasbinEnforcer: 檢查權限 enforce(使用者, 資源, 操作)
    CasbinEnforcer-->>CasbinInterceptor: 回傳授權結果 (Permit / Deny)
    
    alt 權限允許 (Permit)
        CasbinInterceptor->>HelloController: 轉發請求
        HelloController-->>User: 回應 HTTP 200 OK
    else 權限拒絕 (Deny)
        CasbinInterceptor-->>User: 回應 HTTP 403 Forbidden
    end
```

## 核心元件

### 1. `CasbinInterceptor`
- **位置**: `src/main/java/com/roger/springbtoot_casbin_test/interceptor/CasbinInterceptor.java`
- **作用**: 這是 Spring MVC 的一個攔截器，它會在請求到達 API `Controller` 之前執行。
- **邏輯**:
    1. 從 HTTP Header 的 `user` 欄位取得使用者名稱。如果未提供，則預設為 `guest`。
    2. 取得請求的 URI (`/HelloController/api_001`) 和方法 (`GET`)。
    3. 呼叫 Casbin 的 `enforcer.enforce(user, path, method)` 進行權限驗證。
    4. 如果驗證失敗，回傳 `403 Forbidden`。

### 2. Casbin 模型 (`model.conf`)
- **位置**: `src/main/resources/casbin/model.conf`
- **作用**: 定義了 RBAC 的抽象模型。
    - `request_definition`: 定義請求的格式 `sub` (Subject/使用者), `obj` (Object/資源), `act` (Action/操作)。
    - `policy_definition`: 定義策略規則的格式。
    - `role_definition`: 定義角色繼承關係，`g = _, _` 表示一個使用者可以屬於一個角色。
    - `matchers`: 定義如何匹配請求和策略。`g(r.sub, p.sub)` 表示如果請求的使用者繼承了策略中的角色，則匹配成功。

### 3. Casbin 策略 (`policy.csv`)
- **位置**: `src/main/resources/casbin/policy.csv`
- **作用**: 定義具體的權限規則和使用者角色。
- **權限規則 (Policy Rules)**:
  ```csv
  # 格式: p, 角色, 資源路徑, 請求方法
  p, admin, /HelloController/api_001, GET
  p, user, /HelloController/api_001, GET
  p, guest, /HelloController/api_001, GET
  ```
- **使用者與角色映射 (Role Assignments)**:
  ```csv
  # 格式: g, 使用者, 角色
  g, alice, admin
  g, bob, user
  g, charlie, guest
  ```

## 如何啟動專案

1.  確保您已安裝 Java 和 Maven。
2.  在專案根目錄下執行：
    ```bash
    ./mvnw spring-boot:run
    ```
3.  應用程式將會啟動在 `http://localhost:8080`。

## 如何測試

您可以使用 `curl` 或 `httpTest/test.http` 檔案來測試 API。所有受保護的 API 都需要透過 HTTP Header `user` 來傳遞使用者名稱。

### 範例 1：Admin 使用者 (`alice`)
`alice` 屬於 `admin` 角色，擁有所有 API 的權限。

```bash
# 訪問 api_003 (成功)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_003 -H "user: alice"
# 預期回應: {"message":"API 003"}
```

### 範例 2：一般使用者 (`bob`)
`bob` 屬於 `user` 角色，只能訪問 `api_001` 和 `api_002`。

```bash
# 訪問 api_002 (成功)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_002 -H "user: bob"
# 預期回應: {"message":"API 002"}

# 訪問 api_003 (失敗)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_003 -H "user: bob"
# 預期回應: {"error":"權限不足","message":"您沒有權限訪問此資源"}
```

### 範例 3：訪客 (`guest` 或匿名)
未提供 `user` 或 `user` 為 `charlie` 時，角色為 `guest`，只能訪問 `api_001`。

```bash
# 匿名訪問 api_001 (成功)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_001
# 預期回應: {"message":"API 001"}

# 匿名訪問 api_002 (失敗)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_002
# 預期回應: {"error":"權限不足","message":"您沒有權限訪問此資源"}
```