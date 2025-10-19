# Copilot Instructions for SpringBoot Casbin Integration

## Project Overview

This is a Spring Boot 3.5.6 application demonstrating **RBAC (Role-Based Access Control)** using **jcasbin 1.55.0**. The architecture follows an **interceptor-based permission enforcement pattern** where all HTTP requests are intercepted before reaching controllers to validate access permissions.

## Architecture & Data Flow

### Permission Enforcement Chain

```
HTTP Request → CasbinInterceptor (extract user from header) 
  → Extract path & method 
  → Enforcer.enforce(user, path, method) 
  → Match against policy.csv rules 
  → [PERMIT] → proceed to controller OR [DENY] → 403 Forbidden
```

### Core Components

| Component | Location | Responsibility |
|-----------|----------|-----------------|
| **CasbinConfig** | `config/CasbinConfig.java` | Initializes Enforcer bean, loads `model.conf` & `policy.csv` from classpath |
| **CasbinInterceptor** | `interceptor/CasbinInterceptor.java` | Validates permissions via `preHandle()`, extracts user from HTTP `user` header (defaults to `guest` if missing) |
| **WebMvcConfig** | `config/WebMvcConfig.java` | Registers interceptor patterns; controls which paths require permission checks |
| **HelloController** | `controller/HelloController.java` | 4 endpoints: `/sayHello` (unprotected), `/api_001`, `/api_002`, `/api_003` (protected) |
| **WebhookController** | `controller/WebhookController.java` | Receives permission change notifications, triggers `enforcer.loadPolicy()` to reload rules |

### Permission Model Definition

**File**: `src/main/resources/casbin/model.conf`

- `[request_definition]`: Defines request format as `(subject, object, action)`
- `[role_definition]`: `g = _, _` enables user-to-role mapping
- `[matchers]`: `g(r.sub, p.sub) && r.obj == p.obj && r.act == p.act` means:
  - User's role must match policy's role (via role mapping)
  - Request path must exactly match policy path
  - Request method must exactly match policy method

### Policy & Role Assignments

**File**: `src/main/resources/casbin/policy.csv`

```csv
# Policy rules format: p, role, path, method
p, admin, /HelloController/api_001, GET    # admin can access all APIs
p, admin, /HelloController/api_002, GET
p, admin, /HelloController/api_003, GET
p, user, /HelloController/api_001, GET     # user limited to api_001 & api_002
p, user, /HelloController/api_002, GET
p, guest, /HelloController/api_001, GET    # guest only has api_001

# Role assignments format: g, username, role
g, alice, admin
g, bob, user
g, charlie, guest
```

## Critical Patterns & Implementation Details

### 1. User Identity Extraction

```java
// CasbinInterceptor.preHandle() extracts from HTTP header
String user = request.getHeader("user");
if (user == null || user.isEmpty()) {
    user = "guest";  // Default for anonymous requests
}
```

**Pattern**: User identity is **not** authenticated; it's simply extracted from the `user` header. In production, this should be replaced with JWT token validation or session-based authentication.

### 2. Path Normalization

```java
// Remove context path from request URI to match policy.csv paths
String rawUri = request.getRequestURI();
String contextPath = request.getContextPath();
String path = rawUri;
if (contextPath != null && !contextPath.isEmpty() && rawUri.startsWith(contextPath)) {
    path = rawUri.substring(contextPath.length());
}
```

**Why**: Policy rules are defined relative to context path (e.g., `/HelloController/api_001`), but `request.getRequestURI()` includes the full path with context prefix. Mismatch = false denials.

### 3. Selective Interceptor Registration

**File**: `WebMvcConfig.java`

```java
registry.addInterceptor(casbinInterceptor)
    .addPathPatterns("/HelloController/api_001")
    .addPathPatterns("/HelloController/api_002")
    .addPathPatterns("/HelloController/api_003")
    .excludePathPatterns("/webhook/permission-changed");
```

**Pattern**: Only protected endpoints are registered. `/HelloController/sayHello` and `/webhook/permission-changed` bypass the interceptor entirely.

### 4. Dynamic Policy Reloading via Webhook

**File**: `WebhookController.java`

The webhook handler now directly processes Casdoor permission changes and updates Enforcer in memory:

```java
// Webhook receives action types and processes them:
// - add-role, update-role, delete-role: Role lifecycle
// - add-permission, delete-permission: Permission management
// - add-user-role, remove-user-role: User-role assignment

handleAddRole(payload);      // Add new role with permissions
handleUpdateRole(payload);   // Update role's permissions
handleDeleteRole(payload);   // Remove role completely
handleAddUserRole(payload);  // Assign role to user
```

**Use Case**: When Casdoor performs role/permission operations, webhook instantly updates in-memory Enforcer without restart. Changes are persisted via `enforcer.savePolicy()` if using file adapter.

## Build & Test Commands

### Build
```bash
./mvnw clean package
```

### Run Application
```bash
./mvnw spring-boot:run
# Application starts at http://localhost:8080
```

### Test via curl

```bash
# guest accessing api_001 (✅ allowed)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_001

# guest accessing api_002 (❌ forbidden - no user header)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_002

# bob (user role) accessing api_003 (❌ forbidden - not allowed)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_003 -H "user: bob"

# alice (admin role) accessing any API (✅ allowed)
curl -X GET http://localhost:8080/casbinTest/HelloController/api_003 -H "user: alice"

# Trigger policy reload
curl -X POST http://localhost:8080/webhook/permission-changed \
  -H "x-api-key: aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789" \
  -H "Content-Type: application/json" \
  -d '{}'
```

### Test File
Use `httpTest/test.http` with VS Code REST Client extension or Postman.

## Common Extension Points

### 1. Adding New Protected API

1. **Add endpoint** in `HelloController.java`
2. **Register in interceptor patterns** in `WebMvcConfig.java`
3. **Add policy rules** in `policy.csv`:
   ```csv
   p, admin, /HelloController/api_new, GET
   p, user, /HelloController/api_new, GET  # if user role should have access
   ```
4. **Reload policy** via webhook or restart application

### 2. Integrating JWT Authentication

Replace user extraction in `CasbinInterceptor.preHandle()`:

```java
// Before
String user = request.getHeader("user");

// After
String token = request.getHeader("Authorization");
String user = JwtUtil.extractUserFromToken(token);
```

### 3. Database-Backed Policies

Replace file-based adapter with database adapter:

```java
// In CasbinConfig.bean()
// Instead of: new Enforcer(modelPath, policyPath)
Adapter adapter = new DatabaseAdapter(dataSource);  // MySQL, PostgreSQL, etc.
Enforcer enforcer = new Enforcer(modelPath, adapter);
```

## Conventions & Gotchas

| Issue | Solution |
|-------|----------|
| Policy rules not enforced | Verify path in policy matches `WebMvcConfig` patterns exactly (context path excluded) |
| 403 after code changes | Restart app or trigger webhook to reload `policy.csv` |
| User always "guest" | Check `user` header is being passed; verify header name matches `"user"` exactly |
| Multiple roles per user | Use Casbin's `addRoleForUser()` in `enforcer` bean; role definition supports hierarchies |
| OIDC/OAuth integration | Replace header extraction with token-based auth; webhook can be triggered by OAuth provider |

## Key Files to Understand

- **`pom.xml`**: jcasbin 1.55.0 dependency; Spring Boot 3.5.6
- **`model.conf`**: RBAC model definition (don't modify unless changing permission logic)
- **`policy.csv`**: Dynamic permission rules (can be updated and reloaded via webhook)
- **`CasbinInterceptor.java`**: Core permission validation logic (add logging here for debugging)
- **`WebMvcConfig.java`**: Controls which paths are intercepted (add new patterns here for new protected endpoints)
