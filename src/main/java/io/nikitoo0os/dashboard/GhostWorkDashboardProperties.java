package io.nikitoo0os.dashboard;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ghostwork.dashboard")
public class GhostWorkDashboardProperties {

    private boolean enabled = true;
    private long defaultStuckThresholdSeconds = 60;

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
}

