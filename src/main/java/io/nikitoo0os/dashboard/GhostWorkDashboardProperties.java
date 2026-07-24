package io.nikitoo0os.dashboard;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ghostwork.dashboard")
public class GhostWorkDashboardProperties {

    private boolean enabled = false;
    private long defaultStuckThresholdSeconds = 60;
    private int defaultPageSize = 25;
    private int maxPageSize = 100;
    private long refreshIntervalMillis = 2000;
    private long slowTaskThresholdSeconds = 10;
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
        if (defaultStuckThresholdSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Default stuck threshold must be positive"
            );
        }
        this.defaultStuckThresholdSeconds = defaultStuckThresholdSeconds;
    }

    public int getDefaultPageSize() {
        return defaultPageSize;
    }

    public void setDefaultPageSize(int defaultPageSize) {
        if (defaultPageSize <= 0) {
            throw new IllegalArgumentException("Default page size must be positive");
        }
        this.defaultPageSize = defaultPageSize;
    }

    public int getMaxPageSize() {
        return maxPageSize;
    }

    public void setMaxPageSize(int maxPageSize) {
        if (maxPageSize <= 0) {
            throw new IllegalArgumentException("Maximum page size must be positive");
        }
        this.maxPageSize = maxPageSize;
    }

    public long getRefreshIntervalMillis() {
        return refreshIntervalMillis;
    }

    public void setRefreshIntervalMillis(long refreshIntervalMillis) {
        if (refreshIntervalMillis < 500) {
            throw new IllegalArgumentException("Refresh interval must be at least 500 ms");
        }
        this.refreshIntervalMillis = refreshIntervalMillis;
    }

    public long getSlowTaskThresholdSeconds() {
        return slowTaskThresholdSeconds;
    }

    public void setSlowTaskThresholdSeconds(long slowTaskThresholdSeconds) {
        if (slowTaskThresholdSeconds <= 0) {
            throw new IllegalArgumentException("Slow task threshold must be positive");
        }
        this.slowTaskThresholdSeconds = slowTaskThresholdSeconds;
    }

    public long getCriticalTaskThresholdSeconds() {
        return criticalTaskThresholdSeconds;
    }

    public void setCriticalTaskThresholdSeconds(long criticalTaskThresholdSeconds) {
        if (criticalTaskThresholdSeconds <= 0) {
            throw new IllegalArgumentException("Critical task threshold must be positive");
        }
        this.criticalTaskThresholdSeconds = criticalTaskThresholdSeconds;
    }
}
