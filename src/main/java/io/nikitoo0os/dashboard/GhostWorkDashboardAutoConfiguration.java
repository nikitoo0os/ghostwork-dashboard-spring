package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import io.nikitoo0os.observability.AlertRegistry;
import io.nikitoo0os.observability.LifecycleAlertEngine;
import org.springframework.beans.factory.ObjectProvider;
import io.micrometer.core.instrument.MeterRegistry;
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
    @ConditionalOnProperty(name = "ghostwork.dashboard.bot-token")
    @ConditionalOnMissingBean
    GhostWorkBotController ghostWorkBotController(
            GhostWorkDashboardController dashboard,
            @org.springframework.beans.factory.annotation.Value("${ghostwork.dashboard.bot-token}") String token
    ) {
        return new GhostWorkBotController(dashboard, token);
    }

    @Bean
    @ConditionalOnMissingBean
    public GhostWorkDashboardController ghostWorkDashboardController(
            GhostWork ghostWork,
            GhostWorkDashboardProperties properties
    ) {
        return new GhostWorkDashboardController(ghostWork, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    AlertRegistry ghostWorkDashboardAlertRegistry() {
        return new AlertRegistry(500);
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    LifecycleAlertEngine ghostWorkDashboardAlertEngine(
            GhostWork ghostWork,
            AlertRegistry alerts
    ) {
        return new LifecycleAlertEngine(ghostWork, alerts);
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @ConditionalOnProperty(
            prefix = "ghostwork.dashboard.live",
            name = "enabled",
            havingValue = "true",
            matchIfMissing = true
    )
    GhostWorkLiveEventStream ghostWorkLiveEventStream(
            GhostWork ghostWork,
            GhostWorkDashboardProperties properties
    ) {
        GhostWorkDashboardProperties.Live live = properties.getLive();
        return new GhostWorkLiveEventStream(
                ghostWork,
                live.getMaxClients(),
                live.getClientBufferSize(),
                live.getHeartbeatMillis()
        );
    }

    @Bean
    @ConditionalOnBean(GhostWorkLiveEventStream.class)
    @ConditionalOnMissingBean
    GhostWorkObservabilityController ghostWorkObservabilityController(
            AlertRegistry alerts,
            GhostWorkLiveEventStream liveEvents,
            ObjectProvider<MeterRegistry> meterRegistry
    ) {
        return new GhostWorkObservabilityController(
                alerts,
                liveEvents,
                meterRegistry
        );
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/ghostwork", "/ghostwork/");
        registry.addViewController("/ghostwork/")
                .setViewName("forward:/ghostwork/index.html");
    }
}
