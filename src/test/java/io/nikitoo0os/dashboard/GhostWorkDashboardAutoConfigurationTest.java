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
    void shouldEnableAutoConfigurationWhenGhostWorkBeanExistsAndPropertyIsEnabled() {
        contextRunner
                .withUserConfiguration(GhostWorkTestConfiguration.class)
                .withPropertyValues("ghostwork.dashboard.enabled=true")
                .run(context -> assertThat(context)
                        .hasSingleBean(GhostWorkDashboardController.class));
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
                        "ghostwork.dashboard.default-stuck-threshold-seconds=15"
                )
                .run(context -> assertThat(context)
                        .getBean(GhostWorkDashboardProperties.class)
                        .extracting(GhostWorkDashboardProperties::getDefaultStuckThresholdSeconds)
                        .isEqualTo(15L));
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
                            .andExpect(content().string(org.hamcrest.Matchers.containsString("GhostWork Dashboard")));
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
