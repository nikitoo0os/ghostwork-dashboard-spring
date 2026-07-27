package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import io.nikitoo0os.GhostWorkReport;
import io.nikitoo0os.OperationView;
import io.nikitoo0os.OperationDetails;
import io.nikitoo0os.OperationMetadata;
import io.nikitoo0os.TimelineEntry;
import io.nikitoo0os.TaskView;
import io.nikitoo0os.TaskDiagnostics;
import io.nikitoo0os.TaskCancellationView;
import io.nikitoo0os.TaskExecutionMetadata;
import io.nikitoo0os.OperationCancellationView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import io.nikitoo0os.scheduling.ScheduleExecutionQuery;
import io.nikitoo0os.scheduling.ScheduleExecutionState;
import io.nikitoo0os.scheduling.ScheduleExecutionView;
import io.nikitoo0os.scheduling.ScheduleId;
import io.nikitoo0os.scheduling.ScheduleQuery;
import io.nikitoo0os.scheduling.ScheduleState;
import io.nikitoo0os.scheduling.ScheduleView;

@RestController
@RequestMapping("/ghostwork/api")
public class GhostWorkDashboardController {

    private static final Set<String> OPERATION_STATES = Set.of(
            "RUNNING",
            "COMPLETED",
            "FAILED",
            "TIMED_OUT",
            "ABORTED",
            "CANCELLED"
    );
    private static final Set<String> SORT_FIELDS = Set.of(
            "startedAt",
            "duration",
            "name",
            "state",
            "tasks"
    );
    private static final Pattern HTTP_OPERATION_NAME = Pattern.compile(
            "^(GET|HEAD|POST|PUT|PATCH|DELETE|OPTIONS|TRACE|CONNECT)\\s+\\S+.*",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DASHBOARD_OPERATION_NAME = Pattern.compile(
            "^(GET|HEAD|POST|PUT|PATCH|DELETE|OPTIONS|TRACE|CONNECT)"
                    + "\\s+/ghostwork(?:/|$).*",
            Pattern.CASE_INSENSITIVE
    );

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
            Long stuckThresholdSeconds,
            @RequestParam(name = "page", defaultValue = "0")
            int page,
            @RequestParam(name = "size", required = false)
            Integer size,
            @RequestParam(name = "query", defaultValue = "")
            String query,
            @RequestParam(name = "state", defaultValue = "")
            String state,
            @RequestParam(name = "sort", defaultValue = "startedAt")
            String sort,
            @RequestParam(name = "direction", defaultValue = "desc")
            String direction,
            @RequestParam(name = "kind", defaultValue = "ALL")
            String kind
    ) {
        Query request = validateQuery(
                stuckThresholdSeconds,
                page,
                size,
                query,
                state,
                sort,
                direction,
                kind
        );
        Instant generatedAt = Instant.now();
        GhostWorkReport report = ghostWork.report(
                Duration.ofSeconds(request.stuckThresholdSeconds())
        );

        Set<UUID> ghostTaskIds = report.operations()
                .stream()
                .flatMap(operation -> ghostWork
                        .operationDetails(operation.id())
                        .ghostTasks()
                        .stream())
                .map(task -> task.taskId())
                .collect(Collectors.toUnmodifiableSet());
        Set<UUID> stuckTaskIds = taskIds(report.stuckTasks());
        Map<UUID, TaskDiagnostics> diagnosticsByTask = report.operations()
                .stream()
                .flatMap(operation -> ghostWork
                        .taskDiagnostics(operation.id())
                        .stream())
                .collect(Collectors.toMap(
                        TaskDiagnostics::taskId,
                        Function.identity()
                ));
        Map<UUID, List<TaskRow>> tasksByOperation = report.tasks()
                .stream()
                .map(task -> TaskRow.from(
                        task,
                        diagnosticsByTask.get(task.id()),
                        generatedAt,
                        ghostTaskIds.contains(task.id()),
                        stuckTaskIds.contains(task.id()),
                        properties
                ))
                .collect(Collectors.groupingBy(
                        task -> UUID.fromString(task.operationId())
                ));

        List<OperationRow> allOperations = report.operations()
                .stream()
                .map(operation -> OperationRow.from(
                        operation,
                        tasksByOperation.getOrDefault(operation.id(), List.of()),
                        generatedAt,
                        ghostWork.operationDetails(operation.id())
                ))
                .toList();
        List<OperationRow> visibleOperations = allOperations.stream()
                .filter(operation -> !isDashboardOperation(operation))
                .toList();

        List<OperationRow> matchingOperations = visibleOperations.stream()
                .filter(operation -> matches(operation, request))
                .sorted(operationComparator(request))
                .toList();

        int fromIndex = (int) Math.min(
                (long) request.page() * request.size(),
                matchingOperations.size()
        );
        int toIndex = Math.min(
                fromIndex + request.size(),
                matchingOperations.size()
        );
        List<OperationRow> pageOperations =
                matchingOperations.subList(fromIndex, toIndex);
        List<TaskRow> pageTasks = pageOperations.stream()
                .flatMap(operation -> operation.tasks().stream())
                .toList();
        int totalPages = matchingOperations.isEmpty()
                ? 0
                : (matchingOperations.size() + request.size() - 1) / request.size();

        return new DashboardReport(
                generatedAt,
                request.stuckThresholdSeconds(),
                properties.getRefreshIntervalMillis(),
                DashboardThresholds.from(properties),
                DashboardTotals.from(
                        visibleOperations,
                        visibleOperations.stream()
                                .mapToInt(OperationRow::taskCount)
                                .sum(),
                        visibleOperations.stream()
                                .mapToInt(OperationRow::ghostTaskCount)
                                .sum(),
                        visibleOperations.stream()
                                .flatMap(operation -> operation.tasks().stream())
                                .mapToInt(task -> task.stuck() ? 1 : 0)
                                .sum()
                ),
                new PageInfo(
                        request.page(),
                        request.size(),
                        matchingOperations.size(),
                        totalPages
                ),
                pageOperations,
                pageTasks
        );
    }

    @GetMapping("/schedules")
    public SchedulePage schedules(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "state", defaultValue = "") String state
    ) {
        int pageSize = validatePage(page, size);
        Set<ScheduleState> states = enumFilter(
                state,
                ScheduleState.class,
                "schedule state"
        );
        long total = ghostWork.scheduleCount(states);
        int totalPages = total == 0
                ? 0
                : (int) ((total + pageSize - 1) / pageSize);
        return new SchedulePage(
                Instant.now(),
                new PageInfo(page, pageSize, total, totalPages),
                ghostWork.schedules(new ScheduleQuery(
                        states,
                        Math.multiplyExact(page, pageSize),
                        pageSize
                ))
        );
    }

    @GetMapping("/schedules/{scheduleId}/executions")
    public ScheduleExecutionPage scheduleExecutions(
            @PathVariable String scheduleId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "state", defaultValue = "") String state
    ) {
        int pageSize = validatePage(page, size);
        ScheduleId id = new ScheduleId(UUID.fromString(scheduleId));
        Set<ScheduleExecutionState> states = enumFilter(
                state,
                ScheduleExecutionState.class,
                "execution state"
        );
        long total = ghostWork.scheduleExecutionCount(id, states);
        int totalPages = total == 0
                ? 0
                : (int) ((total + pageSize - 1) / pageSize);
        return new ScheduleExecutionPage(
                Instant.now(),
                ghostWork.schedule(id),
                new PageInfo(page, pageSize, total, totalPages),
                ghostWork.scheduleExecutions(
                        id,
                        new ScheduleExecutionQuery(
                                states,
                                Math.multiplyExact(page, pageSize),
                                pageSize
                        )
                )
        );
    }

    private int validatePage(int page, Integer size) {
        int pageSize = size == null
                ? properties.getDefaultPageSize()
                : size;
        if (page < 0) {
            throw new IllegalArgumentException("Page must not be negative");
        }
        if (pageSize <= 0 || pageSize > properties.getMaxPageSize()) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and "
                            + properties.getMaxPageSize()
            );
        }
        return pageSize;
    }

    private static <E extends Enum<E>> Set<E> enumFilter(
            String value,
            Class<E> enumType,
            String label
    ) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        try {
            return Set.of(Enum.valueOf(
                    enumType,
                    value.trim().toUpperCase(Locale.ROOT)
            ));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(
                    "Unsupported " + label + ": " + value,
                    invalid
            );
        }
    }

    private Query validateQuery(
            Long threshold,
            int page,
            Integer size,
            String query,
            String state,
            String sort,
            String direction,
            String kind
    ) {
        long thresholdSeconds = threshold == null
                ? properties.getDefaultStuckThresholdSeconds()
                : threshold;
        int pageSize = size == null
                ? properties.getDefaultPageSize()
                : size;
        String normalizedState = state == null
                ? ""
                : state.trim().toUpperCase(Locale.ROOT);
        String normalizedSort = sort == null || sort.isBlank()
                ? "startedAt"
                : sort.trim();
        String normalizedDirection = direction == null
                ? "desc"
                : direction.trim().toLowerCase(Locale.ROOT);
        OperationKind operationKind = parseOperationKind(kind);

        if (thresholdSeconds <= 0) {
            throw new IllegalArgumentException("Stuck threshold must be positive");
        }
        if (page < 0) {
            throw new IllegalArgumentException("Page must not be negative");
        }
        if (pageSize <= 0 || pageSize > properties.getMaxPageSize()) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and " + properties.getMaxPageSize()
            );
        }
        if (!normalizedState.isEmpty() && !OPERATION_STATES.contains(normalizedState)) {
            throw new IllegalArgumentException("Unsupported operation state: " + normalizedState);
        }
        if (!SORT_FIELDS.contains(normalizedSort)) {
            throw new IllegalArgumentException("Unsupported sort field: " + normalizedSort);
        }
        if (!normalizedDirection.equals("asc") && !normalizedDirection.equals("desc")) {
            throw new IllegalArgumentException("Direction must be asc or desc");
        }

        return new Query(
                thresholdSeconds,
                page,
                pageSize,
                query == null ? "" : query.trim().toLowerCase(Locale.ROOT),
                normalizedState,
                normalizedSort,
                normalizedDirection,
                operationKind
        );
    }

    private static boolean matches(OperationRow operation, Query query) {
        if (!query.state().isEmpty() && !operation.state().equals(query.state())) {
            return false;
        }
        if (!matchesKind(operation, query.kind())) {
            return false;
        }
        if (query.query().isEmpty()) {
            return true;
        }
        if (operation.name().toLowerCase(Locale.ROOT).contains(query.query())) {
            return true;
        }
        return operation.tasks().stream()
                .anyMatch(task -> task.name()
                        .toLowerCase(Locale.ROOT)
                        .contains(query.query()));
    }

    private static OperationKind parseOperationKind(String kind) {
        String normalized = kind == null || kind.isBlank()
                ? OperationKind.ALL.name()
                : kind.trim().toUpperCase(Locale.ROOT);
        try {
            return OperationKind.valueOf(normalized);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(
                    "Unsupported operation kind: " + kind,
                    invalid
            );
        }
    }

    private static boolean matchesKind(
            OperationRow operation,
            OperationKind kind
    ) {
        boolean http = isHttpOperation(operation);
        boolean implicit = isImplicitOperation(operation);
        return switch (kind) {
            case ALL -> true;
            case BUSINESS -> !http && !implicit;
            case HTTP -> http;
            case IMPLICIT -> implicit;
        };
    }

    private static boolean isHttpOperation(OperationRow operation) {
        return HTTP_OPERATION_NAME.matcher(operation.name()).matches();
    }

    private static boolean isDashboardOperation(OperationRow operation) {
        return DASHBOARD_OPERATION_NAME.matcher(operation.name()).matches();
    }

    private static boolean isImplicitOperation(OperationRow operation) {
        return operation.name()
                .regionMatches(true, 0, "Implicit:", 0, "Implicit:".length());
    }

    private static Comparator<OperationRow> operationComparator(Query query) {
        Comparator<OperationRow> comparator = switch (query.sort()) {
            case "duration" -> Comparator.comparingLong(OperationRow::durationMillis);
            case "name" -> Comparator.comparing(
                    OperationRow::name,
                    String.CASE_INSENSITIVE_ORDER
            );
            case "state" -> Comparator.comparing(OperationRow::state);
            case "tasks" -> Comparator.comparingInt(OperationRow::taskCount);
            default -> Comparator.comparing(
                    OperationRow::startedAt,
                    Comparator.nullsFirst(Comparator.naturalOrder())
            );
        };
        return query.direction().equals("asc")
                ? comparator
                : comparator.reversed();
    }

    private static Set<UUID> taskIds(List<TaskView> tasks) {
        return tasks.stream()
                .map(TaskView::id)
                .collect(Collectors.toUnmodifiableSet());
    }

    public record DashboardReport(
            Instant generatedAt,
            long stuckThresholdSeconds,
            long refreshIntervalMillis,
            DashboardThresholds thresholds,
            DashboardTotals totals,
            PageInfo page,
            List<OperationRow> operations,
            List<TaskRow> tasks
    ) {
    }

    public record SchedulePage(
            Instant generatedAt,
            PageInfo page,
            List<ScheduleView> schedules
    ) {
    }

    public record ScheduleExecutionPage(
            Instant generatedAt,
            ScheduleView schedule,
            PageInfo page,
            List<ScheduleExecutionView> executions
    ) {
    }

    public record DashboardThresholds(
            long slowTaskMillis,
            long criticalTaskMillis
    ) {
        static DashboardThresholds from(GhostWorkDashboardProperties properties) {
            return new DashboardThresholds(
                    Duration.ofSeconds(properties.getSlowTaskThresholdSeconds()).toMillis(),
                    Duration.ofSeconds(properties.getCriticalTaskThresholdSeconds()).toMillis()
            );
        }
    }

    public record PageInfo(
            int number,
            int size,
            long totalElements,
            int totalPages
    ) {
    }

    public record DashboardTotals(
            int operations,
            int runningOperations,
            int completedOperations,
            int failedOperations,
            int cancelledOperations,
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
                int taskCount,
                int ghostTaskCount,
                int stuckTaskCount
        ) {
            List<TaskRow> tasks = operations.stream()
                    .flatMap(operation -> operation.tasks().stream())
                    .toList();
            return new DashboardTotals(
                    operations.size(),
                    count(operations, OperationRow::state, "RUNNING"),
                    count(operations, OperationRow::state, "COMPLETED"),
                    count(operations, OperationRow::state, "FAILED"),
                    count(operations, OperationRow::state, "CANCELLED"),
                    taskCount,
                    count(tasks, TaskRow::state, "RUNNING"),
                    count(tasks, TaskRow::state, "COMPLETED"),
                    count(tasks, TaskRow::state, "FAILED"),
                    count(tasks, TaskRow::state, "REJECTED"),
                    count(tasks, TaskRow::state, "CANCELLED"),
                    ghostTaskCount,
                    stuckTaskCount
            );
        }

        private static <T> int count(
                List<T> values,
                Function<T, String> state,
                String expected
        ) {
            return (int) values.stream()
                    .filter(value -> state.apply(value).equals(expected))
                    .count();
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
            int cancelledTaskCount,
            List<TaskRow> tasks,
            OperationMetadata requestMetadata,
            int ghostTaskCount,
            List<TimelineEntry> timeline,
            OperationCancellationView cancellation
    ) {
        static OperationRow from(
                OperationView operation,
                List<TaskRow> tasks,
                Instant generatedAt,
                OperationDetails details
        ) {
            List<TaskRow> sortedTasks = tasks.stream()
                    .sorted(Comparator.comparing(
                            TaskRow::createdAt,
                            Comparator.nullsLast(Comparator.naturalOrder())
                    ))
                    .toList();
            return new OperationRow(
                    operation.id().toString(),
                    operation.name(),
                    operation.state().name(),
                    operation.startedAt(),
                    operation.finishedAt(),
                    GhostWorkDashboardController.durationMillis(
                            operation.startedAt(),
                            operation.finishedAt(),
                            generatedAt
                    ),
                    tasks.size(),
                    countTaskState(tasks, "RUNNING"),
                    countTaskState(tasks, "COMPLETED"),
                    countTaskState(tasks, "FAILED"),
                    countTaskState(tasks, "REJECTED"),
                    countTaskState(tasks, "CANCELLED"),
                    sortedTasks,
                    details.metadata(),
                    (int) tasks.stream().filter(TaskRow::ghost).count(),
                    details.timeline(),
                    details.cancellation()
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
            Long durationMillis,
            Long queueMillis,
            boolean ghost,
            boolean stuck,
            String timing,
            String parentTaskId,
            TaskCancellationView cancellation,
            String classification,
            TaskExecutionMetadata executionMetadata
    ) {
        static TaskRow from(
                TaskView task,
                TaskDiagnostics diagnostics,
                Instant generatedAt,
                boolean ghost,
                boolean stuck,
                GhostWorkDashboardProperties properties
        ) {
            Long durationMillis = task.startedAt() == null
                    ? null
                    : GhostWorkDashboardController.durationMillis(
                            task.startedAt(),
                            task.finishedAt(),
                            generatedAt
                    );
            Long queueMillis = task.startedAt() == null
                    ? Duration.between(task.createdAt(), generatedAt).toMillis()
                    : Duration.between(task.createdAt(), task.startedAt()).toMillis();

            return new TaskRow(
                    task.id().toString(),
                    task.name(),
                    task.operationId().toString(),
                    task.state().name(),
                    task.createdAt(),
                    task.startedAt(),
                    task.finishedAt(),
                    durationMillis,
                    queueMillis,
                    ghost,
                    stuck,
                    timing(durationMillis, properties),
                    diagnostics == null || diagnostics.parentTaskId() == null
                            ? null
                            : diagnostics.parentTaskId().toString(),
                    diagnostics == null
                            ? TaskCancellationView.none(
                                    io.nikitoo0os.TaskCancellationMode.INHERIT
                            )
                            : diagnostics.cancellation(),
                    diagnostics == null
                            ? "NORMAL"
                            : diagnostics.classification().name(),
                    diagnostics == null
                            ? null
                            : diagnostics.executionMetadata()
            );
        }

        private static String timing(
                Long durationMillis,
                GhostWorkDashboardProperties properties
        ) {
            if (durationMillis == null) {
                return "QUEUED";
            }
            if (durationMillis >= Duration.ofSeconds(
                    properties.getCriticalTaskThresholdSeconds()
            ).toMillis()) {
                return "CRITICAL";
            }
            if (durationMillis >= Duration.ofSeconds(
                    properties.getSlowTaskThresholdSeconds()
            ).toMillis()) {
                return "SLOW";
            }
            return "NORMAL";
        }
    }

    private record Query(
            long stuckThresholdSeconds,
            int page,
            int size,
            String query,
            String state,
            String sort,
            String direction,
            OperationKind kind
    ) {
    }

    private enum OperationKind {
        ALL,
        BUSINESS,
        HTTP,
        IMPLICIT
    }

    private static int countTaskState(List<TaskRow> tasks, String state) {
        return (int) tasks.stream()
                .filter(task -> task.state().equals(state))
                .count();
    }

    private static long durationMillis(
            Instant startedAt,
            Instant finishedAt,
            Instant generatedAt
    ) {
        if (startedAt == null) {
            return 0;
        }
        Instant end = finishedAt == null ? generatedAt : finishedAt;
        return Math.max(0, Duration.between(startedAt, end).toMillis());
    }
}
