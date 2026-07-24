# GhostWork Dashboard Spring

GhostWork Dashboard Spring adds live operation and task diagnostics to Spring
Boot applications using [GhostWork](https://github.com/nikitoo0os/ghostwork).

![GhostWork live execution tree](docs/images/execution-tree.png)

The dashboard provides:

- a live operation-to-task execution tree;
- per-task duration, queue time, state, and diagnostic details;
- duration colors for normal, slow, and critical tasks;
- separate stuck-task and ghost-task diagnostics;
- server-side search, sorting, filtering, and pagination;
- automatic refresh without loading every stored operation into the page.

## Requirements

- Java 21 or newer
- Spring Boot 3.4.x
- GhostWork 0.2.0

## Installation

```xml
<dependency>
    <groupId>io.github.nikitoo0os</groupId>
    <artifactId>ghostwork-dashboard-spring</artifactId>
    <version>0.3.0</version>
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
```

Then open `http://localhost:8080/ghostwork/`.

## Tracking Tasks

`@TrackedOperation` creates the operation boundary. Individual business steps
become visible task nodes when they are submitted through
`GhostWork.executor()` while that operation is active.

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

## Security

The dashboard is disabled by default and does not secure `/ghostwork/**`
automatically.

Applications should protect this path with Spring Security or restrict it to an
internal network. Public production access is not recommended because task and
operation names may contain operational details.

## Storage

Pagination limits the HTTP response and browser DOM size. GhostWork 0.2.0 still
keeps diagnostics in its in-memory registry for the lifetime of the
application, so long-running production services should account for registry
growth until retention policies are available in core.

## License

Apache License, Version 2.0.
