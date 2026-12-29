package io.nikitoo0os.dashboard;

import io.nikitoo0os.TaskSourceMetadata;
import io.nikitoo0os.dashboard.GhostWorkDashboardController.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
@ConditionalOnProperty(name = "ghostwork.dashboard.bot-token")
final class GhostWorkBotController {
    private final GhostWorkDashboardController dashboard;
    private final byte[] expected;

    GhostWorkBotController(GhostWorkDashboardController dashboard,
            @org.springframework.beans.factory.annotation.Value("${ghostwork.dashboard.bot-token}") String token) {
        if (!token.matches("[A-Za-z0-9._~-]{32,256}")) {
            throw new IllegalArgumentException("Invalid GhostWork bot token format");
        }
        this.dashboard = dashboard;
        this.expected = ("Bearer " + token).getBytes(UTF_8);
    }

    @GetMapping("${ghostwork.dashboard.bot-path:/ghostwork/api/bot/report}")
    ResponseEntity<Report> report(
            @RequestHeader(name = "Authorization", defaultValue = "") String authorization,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "stuckThresholdSeconds", required = false) Long threshold
    ) {
        if (!MessageDigest.isEqual(expected, authorization.getBytes(UTF_8))) {
            return ResponseEntity.status(401).header("WWW-Authenticate", "Bearer").build();
        }
        DashboardReport data = dashboard.report(threshold, page, size, "", "", "startedAt", "desc", "ALL");
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(
                new Report(data.generatedAt(), data.page(), data.operations().stream().map(Operation::from).toList()));
    }

    record Report(Instant generatedAt, PageInfo page, List<Operation> operations) {}

    record Operation(String id, String name, String state, Instant startedAt, Instant finishedAt,
                     long durationMillis, List<Task> tasks) {
        static Operation from(OperationRow row) {
            return new Operation(row.id(), row.name(), row.state(), row.startedAt(), row.finishedAt(),
                    row.durationMillis(), row.tasks().stream().map(Task::from).toList());
        }
    }

    record Task(String id, String name, String state, Instant startedAt, Instant finishedAt,
                Long durationMillis, boolean stuck, boolean ghost, TaskSourceMetadata source) {
        static Task from(TaskRow row) {
            return new Task(row.id(), row.name(), row.state(), row.startedAt(), row.finishedAt(),
                    row.durationMillis(), row.stuck(), row.ghost(),
                    row.executionMetadata() == null ? null : row.executionMetadata().source());
        }
    }
}
