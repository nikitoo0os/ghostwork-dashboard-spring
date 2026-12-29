package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GhostWorkDashboardAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner =
            new WebApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(
                            JacksonAutoConfiguration.class,
                            HttpMessageConvertersAutoConfiguration.class,
                            WebMvcAutoConfiguration.class,
                            GhostWorkDashboardAutoConfiguration.class
                    ));

    @Test
    void botReportRequiresItsOwnToken() {
        String token = "a".repeat(32);
        contextRunner.withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true", "ghostwork.dashboard.bot-token=" + token)
                .run(context -> {
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
                    String url = "/ghostwork/api/bot/report";
                    mvc.perform(get(url)).andExpect(status().isUnauthorized());
                    mvc.perform(get(url).header("Authorization", "Bearer wrong"))
                            .andExpect(status().isUnauthorized());
                    mvc.perform(get(url).header("Authorization", "Bearer " + token))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.operations").isArray())
                            .andExpect(jsonPath("$.page.totalPages").exists())
                            .andExpect(jsonPath("$.tasks").doesNotExist());
                });
    }

    @Test
    void shouldEnableAutoConfigurationWhenGhostWorkBeanExistsAndPropertyIsEnabled() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GhostWorkBotController.class)
                        .hasSingleBean(GhostWorkDashboardController.class)
                        .hasSingleBean(GhostWorkLiveEventStream.class)
                        .hasSingleBean(GhostWorkObservabilityController.class));
    }

    @Test
    void shouldDisableAutoConfigurationWhenPropertyIsMissing() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GhostWorkDashboardController.class));
    }

    @Test
    void shouldDisableAutoConfigurationWhenPropertyIsFalse() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GhostWorkDashboardController.class));
    }

    @Test
    void shouldBackOffWhenGhostWorkBeanIsMissing() {
        contextRunner
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GhostWorkDashboardController.class));
    }

    @Test
    void shouldBindDashboardProperties() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues(
                        "ghostwork.dashboard.enabled=true",
                        "ghostwork.dashboard.default-stuck-threshold-seconds=15",
                        "ghostwork.dashboard.default-page-size=50",
                        "ghostwork.dashboard.max-page-size=75",
                        "ghostwork.dashboard.refresh-interval-millis=1500",
                        "ghostwork.dashboard.slow-task-threshold-seconds=5",
                        "ghostwork.dashboard.critical-task-threshold-seconds=30",
                        "ghostwork.dashboard.live.max-clients=7",
                        "ghostwork.dashboard.live.client-buffer-size=32",
                        "ghostwork.dashboard.live.heartbeat-millis=5000"
                )
                .run(context -> {
                    GhostWorkDashboardProperties properties =
                            context.getBean(GhostWorkDashboardProperties.class);

                    assertThat(properties.getDefaultStuckThresholdSeconds()).isEqualTo(15);
                    assertThat(properties.getDefaultPageSize()).isEqualTo(50);
                    assertThat(properties.getMaxPageSize()).isEqualTo(75);
                    assertThat(properties.getRefreshIntervalMillis()).isEqualTo(1500);
                    assertThat(properties.getSlowTaskThresholdSeconds()).isEqualTo(5);
                    assertThat(properties.getCriticalTaskThresholdSeconds()).isEqualTo(30);
                    assertThat(properties.getLive().getMaxClients()).isEqualTo(7);
                    assertThat(properties.getLive().getClientBufferSize()).isEqualTo(32);
                    assertThat(properties.getLive().getHeartbeatMillis()).isEqualTo(5000);
                });
    }

    @Test
    void shouldDisableLiveStreamIndependently() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues(
                        "ghostwork.dashboard.enabled=true",
                        "ghostwork.dashboard.live.enabled=false"
                )
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GhostWorkLiveEventStream.class)
                        .doesNotHaveBean(GhostWorkObservabilityController.class));
    }

    @Test
    void shouldRejectDefaultPageSizeAboveMaximum() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues(
                        "ghostwork.dashboard.enabled=true",
                        "ghostwork.dashboard.default-page-size=101",
                        "ghostwork.dashboard.max-page-size=100"
                )
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldRejectSlowThresholdAboveCriticalThreshold() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues(
                        "ghostwork.dashboard.enabled=true",
                        "ghostwork.dashboard.slow-task-threshold-seconds=61",
                        "ghostwork.dashboard.critical-task-threshold-seconds=60"
                )
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldRejectRefreshIntervalsBelowFiveHundredMilliseconds() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues(
                        "ghostwork.dashboard.enabled=true",
                        "ghostwork.dashboard.refresh-interval-millis=499"
                )
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldAllowUserControllerOverride() {
        contextRunner
                .withUserConfiguration(
                        GhostWorkTestConfiguration.class,
                        CustomDashboardControllerConfiguration.class
                )
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> assertThat(context)
                        .hasSingleBean(GhostWorkDashboardController.class)
                        .getBean(GhostWorkDashboardController.class)
                        .isSameAs(context.getBean("customGhostWorkDashboardController")));
    }

    @Test
    void shouldExposeReportEndpoint() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> {
                    MockMvc mockMvc =
                            MockMvcBuilders.webAppContextSetup(context)
                                    .build();

                    mockMvc.perform(get("/ghostwork/api/report"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.totals.operations").value(0))
                            .andExpect(jsonPath("$.stuckThresholdSeconds").value(60));
                });
    }

    @Test
    void shouldExposeDashboardPage() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> {
                    MockMvc mockMvc =
                            MockMvcBuilders.webAppContextSetup(context)
                                    .build();

                    mockMvc.perform(get("/ghostwork/"))
                            .andExpect(status().isOk())
                            .andExpect(forwardedUrl("/ghostwork/index.html"));

                    mockMvc.perform(get("/ghostwork/index.html"))
                            .andExpect(status().isOk())
                            .andExpect(content().string(org.hamcrest.Matchers.containsString("Live execution tree")))
                            .andExpect(content().string(org.hamcrest.Matchers.containsString("Operation kind")))
                            .andExpect(content().string(org.hamcrest.Matchers.not(
                                    org.hamcrest.Matchers.containsString("Show dashboard requests")
                            )));
                });
    }

    @Test
    void shouldExposeBoundedAlertsAndOptionalMetrics() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> {
                    MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                            .build();

                    mockMvc.perform(get("/ghostwork/api/alerts").param("limit", "10"))
                            .andExpect(status().isOk())
                            .andExpect(content().json("[]"));
                    mockMvc.perform(get("/ghostwork/api/metrics"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.available").value(false))
                            .andExpect(jsonPath("$.liveClients").value(0));
                    mockMvc.perform(get("/ghostwork/api/alerts").param("limit", "501"))
                            .andExpect(status().isBadRequest());
                });
    }

    @Configuration
    static class GhostWorkTestConfiguration {

        @Bean(destroyMethod = "shutdown")
        ExecutorService executorService() {
            return Executors.newSingleThreadExecutor();
        }

        @Bean
        GhostWork ghostWork(ExecutorService executorService) {
            return GhostWork.create(executorService);
        }
    }

    @Configuration
    static class CustomDashboardControllerConfiguration {

        @Bean
        GhostWorkDashboardController customGhostWorkDashboardController(
                GhostWork ghostWork,
                GhostWorkDashboardProperties properties
        ) {
            return new GhostWorkDashboardController(ghostWork, properties);
        }
    }
}
