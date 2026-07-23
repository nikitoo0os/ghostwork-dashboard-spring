package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import io.nikitoo0os.GhostWorkReport;
import io.nikitoo0os.OperationView;
import io.nikitoo0os.TaskView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/ghostwork/api")
public class GhostWorkDashboardController {

    private final GhostWork ghostWork;
    private final GhostWorkDashboardProperties properties;

    public GhostWorkDashboardController(
            GhostWork ghostWork,
            GhostWorkDashboardProperties properties
    ) {
        this.ghostWork = Objects.requireNonNull(ghostWork, "GhostWork must not be null");
        this.properties = Objects.requireNonNull(properties, "Properties must not be null");
    }

    @GetMapping("/report")
    public DashboardReport report(
            @RequestParam(name = "stuckThresholdSeconds", required = false)
            Long stuckThresholdSeconds
    ) {
        long thresholdSeconds = stuckThresholdSeconds == null
                ? properties.getDefaultStuckThresholdSeconds()
                : stuckThresholdSeconds;

        if (thresholdSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Stuck threshold must be positive"
            );
        }

        GhostWorkReport report =
                ghostWork.report(Duration.ofSeconds(thresholdSeconds));

        Map<UUID, List<TaskView>> tasksByOperation = report.tasks()
                .stream()
                .collect(Collectors.groupingBy(TaskView::operationId));

        List<OperationRow> operations = report.operations()
                .stream()
                .map(operation -> OperationRow.from(
                        operation,
                        tasksByOperation.getOrDefault(operation.id(), List.of())
                ))
                .sorted(Comparator.comparing(
                        OperationRow::startedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();

        List<TaskRow> tasks = report.tasks()
                .stream()
                .map(TaskRow::from)
                .sorted(Comparator.comparing(
                        TaskRow::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();

        List<TaskRow> ghostTasks = report.ghostTasks()
                .stream()
                .map(TaskRow::from)
                .toList();

        List<TaskRow> stuckTasks = report.stuckTasks()
                .stream()
                .map(TaskRow::from)
                .toList();

        return new DashboardReport(
                Instant.now(),
                thresholdSeconds,
                DashboardTotals.from(operations, tasks, ghostTasks, stuckTasks),
                operations,
                tasks,
                ghostTasks,
                stuckTasks
        );
    }

    public record DashboardReport(
            Instant generatedAt,
            long stuckThresholdSeconds,
            DashboardTotals totals,
            List<OperationRow> operations,
            List<TaskRow> tasks,
            List<TaskRow> ghostTasks,
            List<TaskRow> stuckTasks
    ) {
    }

    public record DashboardTotals(
            int operations,
            int runningOperations,
            int completedOperations,
            int failedOperations,
            int tasks,
            int runningTasks,
            int completedTasks,
            int failedTasks,
            int rejectedTasks,
            int cancelledTasks,
            int ghostTasks,
            int stuckTasks
    ) {
        static DashboardTotals from(
                List<OperationRow> operations,
                List<TaskRow> tasks,
                List<TaskRow> ghostTasks,
                List<TaskRow> stuckTasks
        ) {
            return new DashboardTotals(
                    operations.size(),
                    countOperations(operations, "RUNNING"),
                    countOperations(operations, "COMPLETED"),
                    countOperations(operations, "FAILED"),
                    tasks.size(),
                    countTasks(tasks, "RUNNING"),
                    countTasks(tasks, "COMPLETED"),
                    countTasks(tasks, "FAILED"),
                    countTasks(tasks, "REJECTED"),
                    countTasks(tasks, "CANCELLED"),
                    ghostTasks.size(),
                    stuckTasks.size()
            );
        }
    }

    public record OperationRow(
            String id,
            String name,
            String state,
            Instant startedAt,
            Instant finishedAt,
            long durationMillis,
            int taskCount,
            int runningTaskCount,
            int completedTaskCount,
            int failedTaskCount,
            int rejectedTaskCount,
            int cancelledTaskCount
    ) {
        static OperationRow from(
                OperationView operation,
                List<TaskView> tasks
        ) {
            return new OperationRow(
                    operation.id().toString(),
                    operation.name(),
                    operation.state().name(),
                    operation.startedAt(),
                    operation.finishedAt(),
                    GhostWorkDashboardController.durationMillis(
                            operation.startedAt(),
                            operation.finishedAt()
                    ),
                    tasks.size(),
                    countRawTasks(tasks, "RUNNING"),
                    countRawTasks(tasks, "COMPLETED"),
                    countRawTasks(tasks, "FAILED"),
                    countRawTasks(tasks, "REJECTED"),
                    countRawTasks(tasks, "CANCELLED")
            );
        }
    }

    public record TaskRow(
            String id,
            String name,
            String operationId,
            String state,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt,
            Long durationMillis
    ) {
        static TaskRow from(TaskView task) {
            return new TaskRow(
                    task.id().toString(),
                    task.name(),
                    task.operationId().toString(),
                    task.state().name(),
                    task.createdAt(),
                    task.startedAt(),
                    task.finishedAt(),
                    task.startedAt() == null
                            ? null
                            : GhostWorkDashboardController.durationMillis(
                                    task.startedAt(),
                                    task.finishedAt()
                            )
            );
        }
    }

    private static int countOperations(
            List<OperationRow> operations,
            String state
    ) {
        return (int) operations.stream()
                .filter(operation -> operation.state().equals(state))
                .count();
    }

    private static int countTasks(List<TaskRow> tasks, String state) {
        return (int) tasks.stream()
                .filter(task -> task.state().equals(state))
                .count();
    }

    private static int countRawTasks(List<TaskView> tasks, String state) {
        return (int) tasks.stream()
                .filter(task -> task.state().name().equals(state))
                .count();
    }

    private static long durationMillis(Instant startedAt, Instant finishedAt) {
        if (startedAt == null) {
            return 0;
        }
        Instant end = finishedAt == null ? Instant.now() : finishedAt;
        return Duration.between(startedAt, end).toMillis();
    }
}
