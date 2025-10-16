package com.roger.springbtoot_casbin_test.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.casbin.jcasbin.main.Enforcer;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Casbin 權限驗證攔截器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CasbinInterceptor implements HandlerInterceptor {

    private final Enforcer enforcer;

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) throws Exception {
        // 取得原始請求 URI（包含 context path）和 HTTP 方法
        String rawUri = request.getRequestURI();
        String method = request.getMethod();

        // 移除 context path，得到與 policy.csv 定義一致的路徑（例如 /HelloController/api_001）
        String contextPath = request.getContextPath();
        String path = rawUri;
        if (contextPath != null && !contextPath.isEmpty() && rawUri.startsWith(contextPath)) {
            path = rawUri.substring(contextPath.length());
            if (path.isEmpty()) {
                path = "/"; // 保持至少一個根路徑
            }
        }

        // 取得使用者（示範：從 header 讀取，實務上可改為 JWT）
        String user = request.getHeader("user");
        // 如果沒有提供使用者，預設為 guest
        if (user == null || user.isEmpty()) {
            user = "guest";
        }

        log.info("權限驗證 - user={}, rawUri={}, checkPath={}, method={}", user, rawUri, path, method);

        // 使用 Casbin 檢查權限（注意：policy 中的 path 應與此 path 對齊）
        boolean allowed = enforcer.enforce(user, path, method);

        if (!allowed) {
            log.warn("權限不足 - 使用者: {} 無權訪問 {} {}", user, method, path);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\": \"權限不足\", \"message\": \"您沒有權限訪問此資源\"}");
            return false;
        }

        log.info("權限驗證通過 - 使用者: {} 訪問 {} {}", user, method, path);
        return true;
    }
}
