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
    private final Live live = new Live();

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

    public Live getLive() {
        return live;
    }

    public static class Live {
        private boolean enabled = true;
        private int maxClients = 20;
        private int clientBufferSize = 128;
        private long heartbeatMillis = 15_000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getMaxClients() {
            return maxClients;
        }

        public void setMaxClients(int maxClients) {
            if (maxClients < 1 || maxClients > 1000) {
                throw new IllegalArgumentException("Live max clients must be between 1 and 1000");
            }
            this.maxClients = maxClients;
        }

        public int getClientBufferSize() {
            return clientBufferSize;
        }

        public void setClientBufferSize(int clientBufferSize) {
            if (clientBufferSize < 1 || clientBufferSize > 10_000) {
                throw new IllegalArgumentException("Live client buffer must be between 1 and 10000");
            }
            this.clientBufferSize = clientBufferSize;
        }

        public long getHeartbeatMillis() {
            return heartbeatMillis;
        }

        public void setHeartbeatMillis(long heartbeatMillis) {
            if (heartbeatMillis < 1000) {
                throw new IllegalArgumentException("Live heartbeat must be at least 1000ms");
            }
            this.heartbeatMillis = heartbeatMillis;
        }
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
