package io.nikitoo0os.dashboard;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "ghostwork.dashboard")
public class GhostWorkDashboardProperties {

    private boolean enabled = false;

    @Min(1)
    private long defaultStuckThresholdSeconds = 60;

    @Min(1)
    private int defaultPageSize = 25;

    @Min(1)
    private int maxPageSize = 100;

    @Min(500)
    private long refreshIntervalMillis = 2000;

    @Min(1)
    private long slowTaskThresholdSeconds = 10;

    @Min(1)
    private long criticalTaskThresholdSeconds = 60;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getDefaultStuckThresholdSeconds() {
        return defaultStuckThresholdSeconds;
    }

    public void setDefaultStuckThresholdSeconds(long defaultStuckThresholdSeconds) {
        this.defaultStuckThresholdSeconds = defaultStuckThresholdSeconds;
    }

    public int getDefaultPageSize() {
        return defaultPageSize;
    }

    public void setDefaultPageSize(int defaultPageSize) {
        this.defaultPageSize = defaultPageSize;
    }

    public int getMaxPageSize() {
        return maxPageSize;
    }

    public void setMaxPageSize(int maxPageSize) {
        this.maxPageSize = maxPageSize;
    }

    public long getRefreshIntervalMillis() {
        return refreshIntervalMillis;
    }

    public void setRefreshIntervalMillis(long refreshIntervalMillis) {
        this.refreshIntervalMillis = refreshIntervalMillis;
    }

    public long getSlowTaskThresholdSeconds() {
        return slowTaskThresholdSeconds;
    }

    public void setSlowTaskThresholdSeconds(long slowTaskThresholdSeconds) {
        this.slowTaskThresholdSeconds = slowTaskThresholdSeconds;
    }

    public long getCriticalTaskThresholdSeconds() {
        return criticalTaskThresholdSeconds;
    }

    public void setCriticalTaskThresholdSeconds(long criticalTaskThresholdSeconds) {
        this.criticalTaskThresholdSeconds = criticalTaskThresholdSeconds;
    }

    @AssertTrue(message = "Default page size must not exceed maximum page size")
    public boolean isPageSizeRangeValid() {
        return defaultPageSize <= maxPageSize;
    }

    @AssertTrue(message = "Slow threshold must not exceed critical threshold")
    public boolean isTaskThresholdRangeValid() {
        return slowTaskThresholdSeconds <= criticalTaskThresholdSeconds;
    }
}
