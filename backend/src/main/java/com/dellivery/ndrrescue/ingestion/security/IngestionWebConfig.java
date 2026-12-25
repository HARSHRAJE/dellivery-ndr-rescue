package com.dellivery.ndrrescue.ingestion.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class IngestionWebConfig implements WebMvcConfigurer {

    private final IngestionAuthorizationInterceptor authorizationInterceptor;
    private final NdrWebhookSecretInterceptor webhookSecretInterceptor;

    public IngestionWebConfig(
            IngestionAuthorizationInterceptor authorizationInterceptor,
            NdrWebhookSecretInterceptor webhookSecretInterceptor
    ) {
        this.authorizationInterceptor = authorizationInterceptor;
        this.webhookSecretInterceptor = webhookSecretInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorizationInterceptor)
                .addPathPatterns("/api/ingestion/ndr");
        registry.addInterceptor(webhookSecretInterceptor)
                .addPathPatterns("/api/webhooks/ndr/**");
    }
}
