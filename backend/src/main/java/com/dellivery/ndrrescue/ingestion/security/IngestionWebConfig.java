package com.dellivery.ndrrescue.ingestion.security;

import com.dellivery.ndrrescue.ndr.security.NdrReadAuthorizationInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class IngestionWebConfig implements WebMvcConfigurer {

    private final IngestionAuthorizationInterceptor authorizationInterceptor;
    private final NdrReadAuthorizationInterceptor ndrReadAuthorizationInterceptor;

    public IngestionWebConfig(
            IngestionAuthorizationInterceptor authorizationInterceptor,
            NdrReadAuthorizationInterceptor ndrReadAuthorizationInterceptor
    ) {
        this.authorizationInterceptor = authorizationInterceptor;
        this.ndrReadAuthorizationInterceptor = ndrReadAuthorizationInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorizationInterceptor)
                .addPathPatterns("/api/ingestion/ndr");
        registry.addInterceptor(ndrReadAuthorizationInterceptor)
                .addPathPatterns("/api/ndr", "/api/ndr/**", "/api/shipments/**");
    }
}
