# GhostWork Dashboard Spring

[![Build](https://github.com/nikitoo0os/ghostwork-dashboard-spring/actions/workflows/ci.yml/badge.svg)](https://github.com/nikitoo0os/ghostwork-dashboard-spring/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.nikitoo0os/ghostwork-dashboard-spring)](https://central.sonatype.com/artifact/io.github.nikitoo0os/ghostwork-dashboard-spring)
[![Latest release](https://img.shields.io/github/v/tag/nikitoo0os/ghostwork-dashboard-spring)](https://github.com/nikitoo0os/ghostwork-dashboard-spring/tags)
[![Java 21](https://img.shields.io/badge/Java-21%2B-007396)](https://adoptium.net/)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)

GhostWork Dashboard Spring adds live operation and task diagnostics to Spring
Boot applications using [GhostWork](https://github.com/nikitoo0os/ghostwork).

![GhostWork nested execution tree with task source metadata](docs/images/execution-tree.png)

The dashboard provides:

- a live operation-to-task execution tree with nested task hierarchy;
- HTTP request metadata and operation/task timelines;
- per-task duration, queue time, state, source call trace, executor, worker
  thread, and diagnostic details;
- duration colors for normal, slow, and critical tasks;
- separate stuck-task and ghost-task diagnostics;
- cancellation cause, policy, Future/interrupt attempts, observation, and
  grace-period status;
- explicit detached and cancellation-resistant task classification;
- server-side search, sorting, filtering, and pagination;
- a separate Schedules view with per-run timing, state, late, overlap, and
  long-running diagnostics;
- bounded SSE updates with heartbeat and polling fallback;
- an Observability view for deduplicated alerts and optional Micrometer meters;
- automatic exclusion of dashboard self-observation traffic;
- automatic refresh without loading every stored operation into the page.

## Requirements

- Java 21 or newer
- Spring Boot 3.4.x
- GhostWork 0.9.x
- Spring MVC application (WebFlux is not supported)

## Installation

```xml
<dependency>
    <groupId>io.github.nikitoo0os</groupId>
    <artifactId>ghostwork-dashboard-spring</artifactId>
    <version>0.9.1</version>
</dependency>
```

The application must provide a `GhostWork` bean:

```java
@Bean
GhostWork ghostWork(ExecutorService executorService) {
    return GhostWork.create(executorService);
}
```

Enable the dashboard:

```yaml
ghostwork:
  dashboard:
    enabled: true
    live:
      enabled: true
      max-clients: 20
      client-buffer-size: 128
      heartbeat-millis: 15000
```

Then open `http://localhost:8080/ghostwork/`.

## HTTP Request Operations

Add `ghostwork-spring-webmvc:0.9.1` to turn each Spring MVC request into an
operation automatically. No controller annotation or manual wrapper is
required. The dashboard then shows the normalized route, response status,
request identifiers, async lifecycle, child tasks, timeline, and tasks that
outlived the response.

The Operations view supports server-side filtering by state and operation kind
(`BUSINESS`, `HTTP`, or `IMPLICIT`). Dashboard-generated HTTP operations are
hidden by default to prevent diagnostics traffic from obscuring business work.

## Tracking Tasks

For non-HTTP work, `@TrackedOperation` creates the operation boundary.
Individual business steps become visible task nodes when they are submitted
through `GhostWork.executor()` while that operation is active.

```java
@TrackedOperation("Marketplace Product Sync")
public void synchronizeProducts() throws Exception {
    List<Product> products = ghostWork.executor()
            .submit("Load marketplace products", marketplaceClient::loadProducts)
            .get();

    ghostWork.executor()
            .submit("Persist marketplace products", () -> repository.saveAll(products))
            .get();
}
```

Waiting for each future keeps the business flow sequential and ensures that the
operation does not finish before its tasks. The dashboard will display one
operation with two independently timed task nodes.

## Diagnostics

A **stuck task** is currently running longer than the configured stuck
threshold.

A **ghost task** is still running after its parent operation has already
finished. The stuck threshold does not turn a task into a ghost task.

A **detached task** is explicitly allowed to outlive its operation and is not
reported as a ghost. A **cancellation-ignored task** received a request but
remained active beyond the configured grace period. The dashboard remains
read-only: cancellation actions are intentionally not exposed without a
separate authorization and write-API design.

## Configuration

```yaml
ghostwork:
  dashboard:
    enabled: true
    default-stuck-threshold-seconds: 60
    default-page-size: 25
    max-page-size: 100
    refresh-interval-millis: 2000
    slow-task-threshold-seconds: 10
    critical-task-threshold-seconds: 60
```

| Property | Default | Description |
| --- | ---: | --- |
| `enabled` | `false` | Enables dashboard auto-configuration |
| `default-stuck-threshold-seconds` | `60` | Running duration that marks a task as stuck |
| `default-page-size` | `25` | Operations returned per request |
| `max-page-size` | `100` | Maximum accepted page size |
| `refresh-interval-millis` | `2000` | Live refresh interval |
| `slow-task-threshold-seconds` | `10` | Amber duration threshold |
| `critical-task-threshold-seconds` | `60` | Red duration threshold |

The report API is available at `/ghostwork/api/report`. It accepts `page`,
`size`, `query`, `state`, `sort`, `direction`, and
`stuckThresholdSeconds`.

Schedule diagnostics use separate, paginated read-only endpoints:

```text
GET /ghostwork/api/schedules?page=0&size=25&state=ACTIVE
GET /ghostwork/api/schedules/{scheduleId}/executions?page=0&size=100
```

The Schedules view does not duplicate recurring work as one endless task. It
shows one definition and a recent execution history, with links to the
operation/root-task identifiers produced for each run.

## Security

The dashboard is disabled by default and does not secure `/ghostwork/**`
automatically.

Applications should protect this path with Spring Security or restrict it to an
internal network. Public production access is not recommended because task and
operation names may contain operational details.

## Storage

Pagination limits the HTTP response and browser DOM size. GhostWork stores
diagnostics in memory, so production applications should configure core
operation and schedule retention:

```java
@Bean
GhostWork ghostWork(ExecutorService executorService) {
    RetentionPolicy retention = new RetentionPolicy(
            10_000,
            Duration.ofHours(24),
            Duration.ofMinutes(5)
    );
    return GhostWork.create(executorService, retention);
}

@Bean
ScheduledFuture<?> ghostWorkCleanup(
        GhostWork ghostWork,
        ScheduledExecutorService scheduler
) {
    return ghostWork.startRetentionCleanup(scheduler);
}
```

Completed operations are removed by TTL and count. Operations that still own
active tasks are retained.

## Migration From 0.8

Existing report parameters and JSON fields remain available. Version 0.9 adds
schedule endpoints, a separate Schedules view, nested task rendering, and
task source diagnostics without removing existing operation report fields.

## License

Apache License, Version 2.0.

## Read-only bot report

With the dashboard enabled, set `ghostwork.dashboard.bot-token` from a secret
(e.g. `GHOSTWORK_DASHBOARD_BOTTOKEN`). Use a separate random token per service,
such as 32 random bytes encoded in hex. Omit the property to disable the route.

```http
GET /ghostwork/api/bot/report?page=0&size=25&stuckThresholdSeconds=60
Authorization: Bearer <token>
```

To use an existing service route, set `ghostwork.dashboard.bot-path` to an
exact path such as `/api/ghostwork/bot/report`. This replaces the default path.

Use HTTPS. The host app must route this exact path to the controller without
requiring an interactive login. Existing dashboard routes retain their own
access rules. Do not expose the entire dashboard to grant bot access.

Missing or invalid credentials return 401. On success, read `generatedAt`,
`page.totalPages` and `operations[].tasks[]`. Pages start at zero, newest
operations first. Deduplicate by service and ID across polls. Sort by
`durationMillis` in the bot. Task locations, when available, are under
`source.callSite` and `source.callTrace`. Names and code locations may contain
sensitive information. Review them before sharing access.
