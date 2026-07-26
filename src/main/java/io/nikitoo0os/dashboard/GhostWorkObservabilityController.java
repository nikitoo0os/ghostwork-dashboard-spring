package io.nikitoo0os.dashboard;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.nikitoo0os.observability.AlertRegistry;
import io.nikitoo0os.observability.AlertView;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ghostwork/api")
public final class GhostWorkObservabilityController {
    private final AlertRegistry alerts;
    private final GhostWorkLiveEventStream liveEvents;
    private final ObjectProvider<MeterRegistry> meterRegistry;

    public GhostWorkObservabilityController(
            AlertRegistry alerts,
            GhostWorkLiveEventStream liveEvents,
            ObjectProvider<MeterRegistry> meterRegistry
    ) {
        this.alerts = alerts;
        this.liveEvents = liveEvents;
        this.meterRegistry = meterRegistry;
    }

    @GetMapping("/events")
    public SseEmitter events() {
        return liveEvents.connect();
    }

    @GetMapping("/alerts")
    public List<AlertView> alerts(
            @RequestParam(name = "limit", defaultValue = "100") int limit
    ) {
        if (limit < 1 || limit > 500) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Alert limit must be between 1 and 500"
            );
        }
        return alerts.snapshot().stream().limit(limit).toList();
    }

    @GetMapping("/metrics")
    public MetricsSummary metrics() {
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry == null) {
            return new MetricsSummary(false, List.of(), liveEvents.clientCount(),
                    liveEvents.droppedEventCount());
        }
        List<MetricValue> values = registry.getMeters().stream()
                .filter(meter -> meter.getId().getName().startsWith("ghostwork."))
                .limit(200)
                .map(meter -> new MetricValue(
                        meter.getId().getName(),
                        meter.measure().iterator().hasNext()
                                ? meter.measure().iterator().next().getValue()
                                : 0
                ))
                .toList();
        return new MetricsSummary(
                true, values, liveEvents.clientCount(), liveEvents.droppedEventCount()
        );
    }

    public record MetricsSummary(
            boolean available,
            List<MetricValue> meters,
            int liveClients,
            long droppedEvents
    ) {
    }

    public record MetricValue(String name, double value) {
    }
}
