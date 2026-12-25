package com.dellivery.ndrrescue.ingestion.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class IngestionWebConfig implements WebMvcConfigurer {

    private final IngestionAuthorizationInterceptor authorizationInterceptor;

    public IngestionWebConfig(IngestionAuthorizationInterceptor authorizationInterceptor) {
        this.authorizationInterceptor = authorizationInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorizationInterceptor)
                .addPathPatterns(
                        "/api/ingestion/ndr",
                        "/api/webhooks/ndr"
                );
    }
}
