# Changelog

## 0.9.2-SNAPSHOT

- Added an opt-in, bearer-authenticated bot report with a configurable path,
  pagination, operation timings, task status and call sites.

## 0.9.1

- Exposed task call-site, application trace, executor, and worker-thread
  metadata in the report API and task details tooltip.

## 0.9.0

- Excluded dashboard self-observation traffic from operations, totals, and
  retention pressure.
- Rendered `parentTaskId` relationships as a stable nested execution tree
  without replacing task DOM nodes during live refreshes.
- Added server-side operation kind filtering and dashboard-traffic exclusion.
- Added bounded SSE lifecycle updates with heartbeat, client limits, dropped
  event accounting, disconnect cleanup, and polling fallback.
- Added deduplicated bounded alerts and an optional Micrometer summary.
- Added the Observability dashboard view while preserving keyed execution-tree
  reconciliation and server-side pagination.

## 0.8.0

- Added a dedicated Schedules dashboard view.
- Added server-side paginated schedule and execution endpoints.
- Added per-schedule aggregates and late, overlap, long-running, operation, and
  root-task execution details.
- Preserved the existing operation report and live execution tree contracts.

## 0.7.0

- Added operation and task cancellation lifecycle diagnostics.
- Added parent task, detached task, and cancellation-resistant classification.
- Kept the dashboard read-only and preserved pagination and live tree updates.

## 0.6.0

- Added the live execution tree, HTTP metadata, timelines, and server-side
  pagination.
