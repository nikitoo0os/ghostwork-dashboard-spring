package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(GhostWork.class)
@ConditionalOnBean(GhostWork.class)
@ConditionalOnProperty(prefix = "ghostwork.dashboard", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(GhostWorkDashboardProperties.class)
public class GhostWorkDashboardAutoConfiguration implements WebMvcConfigurer {

    @Bean
    @ConditionalOnMissingBean
    public GhostWorkDashboardController ghostWorkDashboardController(
            GhostWork ghostWork,
            GhostWorkDashboardProperties properties
    ) {
        return new GhostWorkDashboardController(ghostWork, properties);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/ghostwork", "/ghostwork/");
        registry.addViewController("/ghostwork/")
                .setViewName("forward:/ghostwork/index.html");
    }
}
