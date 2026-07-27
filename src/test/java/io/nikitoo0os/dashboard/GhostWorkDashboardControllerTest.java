package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import io.nikitoo0os.OperationMetadata;
import io.nikitoo0os.OperationScope;
import io.nikitoo0os.CancellationCause;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;

class GhostWorkDashboardControllerTest {

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final GhostWork ghostWork = GhostWork.create(executor);
    private final GhostWorkDashboardProperties properties =
            new GhostWorkDashboardProperties();
    private final GhostWorkDashboardController controller =
            new GhostWorkDashboardController(ghostWork, properties);

    @AfterEach
    void shutdownExecutor() {
        executor.shutdownNow();
    }

    @Test
    void shouldPageOperationsAndNestTheirTasks() throws Exception {
        createCompletedOperation("Older sync", "Fetch older orders");
        createCompletedOperation("Middle sync", "Fetch middle orders");
        createCompletedOperation("Newest sync", "Fetch newest orders");

        GhostWorkDashboardController.DashboardReport report = report(
                0,
                2,
                "",
                "",
                "startedAt",
                "desc"
        );

        assertThat(report.page().number()).isZero();
        assertThat(report.page().size()).isEqualTo(2);
        assertThat(report.page().totalElements()).isEqualTo(3);
        assertThat(report.page().totalPages()).isEqualTo(2);
        assertThat(report.operations()).hasSize(2);
        assertThat(report.tasks()).hasSize(2);
        assertThat(report.operations())
                .allSatisfy(operation -> {
                    assertThat(operation.taskCount()).isEqualTo(1);
                    assertThat(operation.tasks()).hasSize(1);
                    assertThat(operation.tasks().getFirst().operationId())
                            .isEqualTo(operation.id());
                });
    }

    @Test
    void shouldExposeNestedTaskRelationship() throws Exception {
        ghostWork.call("WB Goods Import", () -> {
            ghostWork.executor()
                    .submit("Convert and enrich WB cards", () ->
                            ghostWork.executor()
                                    .submit(
                                            "Map WB card fields and attributes",
                                            () -> {
                                            }
                                    )
                                    .get(1, TimeUnit.SECONDS)
                    )
                    .get(1, TimeUnit.SECONDS);
            return null;
        });

        var tasks = report(
                0,
                25,
                "",
                "",
                "startedAt",
                "desc"
        ).operations().getFirst().tasks();
        var parent = tasks.stream()
                .filter(task -> task.name().equals("Convert and enrich WB cards"))
                .findFirst()
                .orElseThrow();
        var child = tasks.stream()
                .filter(task -> task.name().equals(
                        "Map WB card fields and attributes"
                ))
                .findFirst()
                .orElseThrow();

        assertThat(parent.parentTaskId()).isNull();
        assertThat(child.parentTaskId()).isEqualTo(parent.id());
    }

    @Test
    void shouldExposeTaskSourceExecutorAndWorkerThreadMetadata()
            throws Exception {
        createCompletedOperation("Metadata import", "Map marketplace cards");

        var task = report(
                0,
                25,
                "",
                "",
                "startedAt",
                "desc"
        ).operations().getFirst().tasks().getFirst();

        assertThat(task.executionMetadata()).isNotNull();
        assertThat(task.executionMetadata().executor()).isNotNull();
        assertThat(task.executionMetadata().thread()).isNotNull();
        assertThat(task.executionMetadata().source()).isNotNull();
        assertThat(task.executionMetadata().source().callTrace())
                .isNotEmpty();
        assertThat(task.executionMetadata().source().callTrace())
                .anySatisfy(location -> {
                    assertThat(location.className())
                            .isEqualTo(getClass().getName());
                    assertThat(location.methodName())
                            .isEqualTo("createCompletedOperation");
                    assertThat(location.fileName())
                            .isEqualTo(
                                    "GhostWorkDashboardControllerTest.java"
                            );
                    assertThat(location.lineNumber()).isPositive();
                });
    }

    @Test
    void shouldPageSchedulesAndTheirExecutions() throws Exception {
        ScheduledExecutorService scheduledDelegate =
                Executors.newSingleThreadScheduledExecutor();
        try {
            ghostWork.decorateScheduler(scheduledDelegate)
                    .schedule(
                            () -> "done",
                            0,
                            TimeUnit.MILLISECONDS
                    )
                    .get(1, TimeUnit.SECONDS);

            var schedules = controller.schedules(0, 10, "COMPLETED");
            assertThat(schedules.page().totalElements()).isEqualTo(1);
            assertThat(schedules.schedules()).singleElement()
                    .satisfies(schedule -> {
                        assertThat(schedule.state().name())
                                .isEqualTo("COMPLETED");
                        var executions = controller.scheduleExecutions(
                                schedule.id().toString(),
                                0,
                                10,
                                ""
                        );
                        assertThat(executions.schedule().id())
                                .isEqualTo(schedule.id());
                        assertThat(executions.executions()).singleElement()
                                .satisfies(execution -> {
                                    assertThat(execution.operationId())
                                            .isNotNull();
                                    assertThat(execution.rootTaskId())
                                            .isNotNull();
                                });
                    });
        } finally {
            scheduledDelegate.shutdownNow();
        }
    }

    @Test
    void shouldFindOperationByNestedTaskName() throws Exception {
        createCompletedOperation("Marketplace sync", "Fetch WB prices");
        createCompletedOperation("Marketplace sync", "Fetch Ozon prices");

        GhostWorkDashboardController.DashboardReport report = report(
                0,
                25,
                "ozon",
                "",
                "startedAt",
                "desc"
        );

        assertThat(report.page().totalElements()).isEqualTo(1);
        assertThat(report.operations()).singleElement()
                .satisfies(operation -> assertThat(operation.tasks())
                        .singleElement()
                        .extracting(GhostWorkDashboardController.TaskRow::name)
                        .isEqualTo("Fetch Ozon prices"));
    }

    @Test
    void shouldExcludeDashboardRequestsBeforePagination() throws Exception {
        createCompletedOperation(
                "GET /ghostwork/api/report",
                "Render dashboard report"
        );
        createCompletedOperation("Import products", "Fetch marketplace page");

        GhostWorkDashboardController.DashboardReport report =
                controller.report(
                        60L,
                        0,
                        1,
                        "",
                        "",
                        "startedAt",
                        "desc",
                        "ALL"
                );

        assertThat(report.totals().operations()).isEqualTo(1);
        assertThat(report.totals().tasks()).isEqualTo(1);
        assertThat(report.page().totalElements()).isEqualTo(1);
        assertThat(report.operations()).singleElement()
                .extracting(GhostWorkDashboardController.OperationRow::name)
                .isEqualTo("Import products");
    }

    @Test
    void shouldFilterOperationsByKind() throws Exception {
        createCompletedOperation("Import products", "Store products");
        createCompletedOperation("GET /products", "Load products");
        createCompletedOperation("Implicit:refresh cache", "Refresh cache");

        GhostWorkDashboardController.DashboardReport business =
                reportByKind("BUSINESS");
        GhostWorkDashboardController.DashboardReport http =
                reportByKind("HTTP");
        GhostWorkDashboardController.DashboardReport implicit =
                reportByKind("IMPLICIT");

        assertThat(business.operations())
                .extracting(GhostWorkDashboardController.OperationRow::name)
                .containsExactly("Import products");
        assertThat(http.operations())
                .extracting(GhostWorkDashboardController.OperationRow::name)
                .containsExactly("GET /products");
        assertThat(implicit.operations())
                .extracting(GhostWorkDashboardController.OperationRow::name)
                .containsExactly("Implicit:refresh cache");
    }

    @Test
    void shouldReturnEmptyPageForPageNumberBeyondAvailableData()
            throws Exception {
        createCompletedOperation("Marketplace sync", "Fetch prices");

        GhostWorkDashboardController.DashboardReport report = report(
                Integer.MAX_VALUE,
                100,
                "",
                "",
                "startedAt",
                "desc"
        );

        assertThat(report.page().totalElements()).isEqualTo(1);
        assertThat(report.operations()).isEmpty();
        assertThat(report.tasks()).isEmpty();
    }

    @Test
    void shouldMarkTaskAsGhostWhenOperationFinishesWithoutWaitingForIt()
            throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?>[] detached = new Future<?>[1];

        ghostWork.run("Detached sync", () ->
                detached[0] = ghostWork.executor().submit(
                        "Long marketplace request",
                        () -> {
                            started.countDown();
                            await(release);
                        }
                )
        );

        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();

        GhostWorkDashboardController.DashboardReport report = report(
                0,
                25,
                "",
                "",
                "startedAt",
                "desc"
        );

        assertThat(report.totals().ghostTasks()).isEqualTo(1);
        assertThat(report.operations()).singleElement()
                .satisfies(operation -> assertThat(operation.tasks())
                        .singleElement()
                        .satisfies(task -> {
                            assertThat(task.ghost()).isTrue();
                            assertThat(task.state()).isEqualTo("RUNNING");
                        }));

        release.countDown();
        detached[0].get(1, TimeUnit.SECONDS);
    }

    @Test
    void shouldExposeOperationMetadataAndTimeline() {
        TestRequestMetadata metadata =
                new TestRequestMetadata("GET", "/orders/{id}");
        var handle = ghostWork.startOperation(
                "GET /orders/{id}",
                metadata
        );
        handle.complete();

        GhostWorkDashboardController.DashboardReport report = report(
                0,
                25,
                "",
                "",
                "startedAt",
                "desc"
        );

        assertThat(report.operations()).singleElement()
                .satisfies(operation -> {
                    assertThat(operation.requestMetadata())
                            .isEqualTo(metadata);
                    assertThat(operation.timeline())
                            .extracting(io.nikitoo0os.TimelineEntry::type)
                            .containsExactly(
                                    "OPERATION_STARTED",
                                    "OPERATION_FINISHED"
                            );
                });
    }

    @Test
    void shouldExposeOperationAndTaskCancellation() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var handle = ghostWork.startOperation("Cancelled import", null);
        try (OperationScope ignored = handle.openScope()) {
            ghostWork.executor().submit("Waiting request", () -> {
                started.countDown();
                await(release);
            });
        }
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();

        ghostWork.cancelOperation(
                handle.id(),
                CancellationCause.USER_REQUEST
        );

        GhostWorkDashboardController.DashboardReport report = report(
                0,
                25,
                "",
                "CANCELLED",
                "startedAt",
                "desc"
        );
        assertThat(report.totals().cancelledOperations()).isEqualTo(1);
        assertThat(report.operations()).singleElement()
                .satisfies(operation -> {
                    assertThat(operation.cancellation().requested()).isTrue();
                    assertThat(operation.cancellation().cause())
                            .isEqualTo(CancellationCause.USER_REQUEST);
                    assertThat(operation.tasks()).singleElement()
                            .satisfies(task -> {
                                assertThat(task.cancellation()
                                        .cancellationRequested()).isTrue();
                                assertThat(task.cancellation()
                                        .cancellationCause())
                                        .isEqualTo(
                                                CancellationCause.USER_REQUEST
                                        );
                            });
                });
        release.countDown();
    }

    private void createCompletedOperation(
            String operationName,
            String taskName
    ) throws Exception {
        ghostWork.call(operationName, () -> {
            ghostWork.executor()
                    .submit(taskName, () -> {
                    })
                    .get(1, TimeUnit.SECONDS);
            return null;
        });
    }

    private GhostWorkDashboardController.DashboardReport report(
            int page,
            int size,
            String query,
            String state,
            String sort,
            String direction
    ) {
        return controller.report(
                60L,
                page,
                size,
                query,
                state,
                sort,
                direction,
                "ALL"
        );
    }

    private GhostWorkDashboardController.DashboardReport reportByKind(
            String kind
    ) {
        return controller.report(
                60L,
                0,
                25,
                "",
                "",
                "name",
                "asc",
                kind
        );
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private record TestRequestMetadata(
            String method,
            String route
    ) implements OperationMetadata {
    }
}
