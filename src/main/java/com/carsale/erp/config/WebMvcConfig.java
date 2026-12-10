package com.carsale.erp.config;

import com.carsale.erp.customer.PersonalImportLinkInterceptor;
import com.carsale.erp.shared.web.CompletedStageFormInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final PersonalImportLinkInterceptor personalImportLinkInterceptor;
    private final CompletedStageFormInterceptor completedStageFormInterceptor;

    public WebMvcConfig(
            PersonalImportLinkInterceptor personalImportLinkInterceptor,
            CompletedStageFormInterceptor completedStageFormInterceptor
    ) {
        this.personalImportLinkInterceptor = personalImportLinkInterceptor;
        this.completedStageFormInterceptor = completedStageFormInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(completedStageFormInterceptor)
                .addPathPatterns(
                        "/auction/*/edit",
                        "/shipping/*",
                        "/equipment/*",
                        "/jevic/*",
                        "/coi/*",
                        "/standards/*",
                        "/export/*",
                        "/grade/*",
                        "/photos/*",
                        "/worksheet/*",
                        "/declaration/*",
                        "/bl/*",
                        "/assessment/*",
                        "/workshop/*",
                        "/inspection/*",
                        "/yard/*",
                        "/sale/*"
                );
        registry.addInterceptor(personalImportLinkInterceptor)
                .addPathPatterns(
                        "/auction",
                        "/equipment/new",
                        "/export/new",
                        "/standards/new",
                        "/jevic/new",
                        "/shipping/new",
                        "/grade/new",
                        "/coi/new",
                        "/photos/new",
                        "/vehicle/basics"
                );
    }
}
