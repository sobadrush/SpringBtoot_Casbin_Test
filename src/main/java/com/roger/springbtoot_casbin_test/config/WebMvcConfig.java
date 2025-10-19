package com.roger.springbtoot_casbin_test.config;

import com.roger.springbtoot_casbin_test.interceptor.CasbinInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置類 - 註冊攔截器
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final CasbinInterceptor casbinInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(casbinInterceptor)
                // 攔截需要權限控管的 API（攔截器路徑不需要包含 context-path）
                .addPathPatterns("/HelloController/api_001")
                .addPathPatterns("/HelloController/api_002")
                .addPathPatterns("/HelloController/api_003")
                .excludePathPatterns("/webhook/permission-changed"); // 明確排除 webhook 路徑
                // sayHello 不需要權限控管，所以不加入攔截
    }
}
