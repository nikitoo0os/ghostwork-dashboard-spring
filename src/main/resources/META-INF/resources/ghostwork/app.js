const state = {
    report: null,
    scheduleReport: null,
    scheduleExecutions: null,
    metrics: null,
    alerts: [],
    selectedOperationId: null,
    selectedScheduleId: null,
    activeView: "operations",
    schedulePage: 0,
    scheduleState: "",
    query: "",
    operationState: "",
    operationKind: "ALL",
    sort: "startedAt",
    direction: "desc",
    page: 0,
    size: 25,
    live: true,
    timer: null,
    eventSource: null,
    eventRefreshTimer: null,
    request: null,
    tooltipTaskId: null
};

const elements = {
    thresholdInput: document.querySelector("#thresholdInput"),
    filterInput: document.querySelector("#filterInput"),
    stateFilter: document.querySelector("#stateFilter"),
    kindFilter: document.querySelector("#kindFilter"),
    sortSelect: document.querySelector("#sortSelect"),
    directionSelect: document.querySelector("#directionSelect"),
    pageSizeSelect: document.querySelector("#pageSizeSelect"),
    liveToggle: document.querySelector("#liveToggle"),
    refreshButton: document.querySelector("#refreshButton"),
    previousPage: document.querySelector("#previousPage"),
    nextPage: document.querySelector("#nextPage"),
    pageLabel: document.querySelector("#pageLabel"),
    operationsTotal: document.querySelector("#operationsTotal"),
    operationsRunning: document.querySelector("#operationsRunning"),
    tasksTotal: document.querySelector("#tasksTotal"),
    tasksRunning: document.querySelector("#tasksRunning"),
    stuckTotal: document.querySelector("#stuckTotal"),
    stuckCaption: document.querySelector("#stuckCaption"),
    ghostTotal: document.querySelector("#ghostTotal"),
    lastUpdated: document.querySelector("#lastUpdated"),
    resultCount: document.querySelector("#resultCount"),
    errorBox: document.querySelector("#errorBox"),
    operationList: document.querySelector("#operationList"),
    executionTree: document.querySelector("#executionTree"),
    treeTitle: document.querySelector("#treeTitle"),
    selectedState: document.querySelector("#selectedState"),
    tooltip: document.querySelector("#taskTooltip"),
    tooltipTitle: document.querySelector("#tooltipTitle"),
    tooltipState: document.querySelector("#tooltipState"),
    tooltipDuration: document.querySelector("#tooltipDuration"),
    tooltipQueue: document.querySelector("#tooltipQueue"),
    tooltipStarted: document.querySelector("#tooltipStarted"),
    tooltipFinished: document.querySelector("#tooltipFinished"),
    tooltipParent: document.querySelector("#tooltipParent"),
    tooltipCallSite: document.querySelector("#tooltipCallSite"),
    tooltipExecutor: document.querySelector("#tooltipExecutor"),
    tooltipThread: document.querySelector("#tooltipThread"),
    tooltipCallTrace: document.querySelector("#tooltipCallTrace"),
    tooltipCancellation: document.querySelector("#tooltipCancellation"),
    tooltipId: document.querySelector("#tooltipId"),
    tooltipDiagnostic: document.querySelector("#tooltipDiagnostic")
};

Object.assign(elements, {
    operationsTab: document.querySelector("#operationsTab"),
    schedulesTab: document.querySelector("#schedulesTab"),
    observabilityTab: document.querySelector("#observabilityTab"),
    operationMetrics: document.querySelector("#operationMetrics"),
    operationControls: document.querySelector("#operationControls"),
    operationStatus: document.querySelector("#operationStatus"),
    operationWorkspace: document.querySelector("#operationWorkspace"),
    scheduleView: document.querySelector("#scheduleView"),
    scheduleStateFilter: document.querySelector("#scheduleStateFilter"),
    scheduleList: document.querySelector("#scheduleList"),
    previousSchedulePage: document.querySelector("#previousSchedulePage"),
    nextSchedulePage: document.querySelector("#nextSchedulePage"),
    schedulePageLabel: document.querySelector("#schedulePageLabel"),
    scheduleTitle: document.querySelector("#scheduleTitle"),
    scheduleState: document.querySelector("#scheduleState"),
    scheduleSummary: document.querySelector("#scheduleSummary"),
    executionList: document.querySelector("#executionList"),
    observabilityView: document.querySelector("#observabilityView"),
    runtimeMetrics: document.querySelector("#runtimeMetrics"),
    alertList: document.querySelector("#alertList")
});

elements.refreshButton.addEventListener("click", refresh);
elements.thresholdInput.addEventListener("change", resetAndRefresh);
elements.stateFilter.addEventListener("change", (event) => {
    state.operationState = event.target.value;
    resetAndRefresh();
});
elements.kindFilter.addEventListener("change", (event) => {
    state.operationKind = event.target.value;
    resetAndRefresh();
});
elements.sortSelect.addEventListener("change", (event) => {
    state.sort = event.target.value;
    resetAndRefresh();
});
elements.directionSelect.addEventListener("change", (event) => {
    state.direction = event.target.value;
    resetAndRefresh();
});
elements.pageSizeSelect.addEventListener("change", (event) => {
    state.size = Number(event.target.value);
    resetAndRefresh();
});
elements.liveToggle.addEventListener("change", (event) => {
    state.live = event.target.checked;
    scheduleRefresh();
});
elements.previousPage.addEventListener("click", () => {
    if (state.page > 0) {
        state.page -= 1;
        refresh();
    }
});
elements.nextPage.addEventListener("click", () => {
    if (state.report && state.page + 1 < state.report.page.totalPages) {
        state.page += 1;
        refresh();
    }
});
elements.operationsTab.addEventListener("click", () => switchView("operations"));
elements.schedulesTab.addEventListener("click", () => switchView("schedules"));
elements.observabilityTab.addEventListener("click", () => switchView("observability"));
elements.scheduleStateFilter.addEventListener("change", (event) => {
    state.scheduleState = event.target.value;
    state.schedulePage = 0;
    state.selectedScheduleId = null;
    refresh();
});
elements.previousSchedulePage.addEventListener("click", () => {
    if (state.schedulePage > 0) {
        state.schedulePage -= 1;
        refresh();
    }
});
elements.nextSchedulePage.addEventListener("click", () => {
    if (state.scheduleReport
            && state.schedulePage + 1 < state.scheduleReport.page.totalPages) {
        state.schedulePage += 1;
        refresh();
    }
});

let searchTimer;
elements.filterInput.addEventListener("input", (event) => {
    window.clearTimeout(searchTimer);
    searchTimer = window.setTimeout(() => {
        state.query = event.target.value.trim();
        resetAndRefresh();
    }, 250);
});

function resetAndRefresh() {
    state.page = 0;
    state.selectedOperationId = null;
    refresh();
}

async function refresh() {
    if (state.request) {
        state.request.abort();
    }
    state.request = new AbortController();

    const params = new URLSearchParams({
        stuckThresholdSeconds: String(Number(elements.thresholdInput.value || 60)),
        page: String(state.page),
        size: String(state.size),
        query: state.query,
        state: state.operationState,
        kind: state.operationKind,
        sort: state.sort,
        direction: state.direction
    });

    elements.refreshButton.classList.add("refreshing");
    try {
        const scheduleParams = new URLSearchParams({
            page: String(state.schedulePage),
            size: String(state.size),
            state: state.scheduleState
        });
        const requestOptions = {
            headers: { "Accept": "application/json" },
            cache: "no-store",
            signal: state.request.signal
        };
        const [response, scheduleResponse, metricsResponse, alertsResponse] = await Promise.all([
            fetch(`./api/report?${params}`, requestOptions),
            fetch(`./api/schedules?${scheduleParams}`, requestOptions),
            fetch("./api/metrics", requestOptions).catch(() => null),
            fetch("./api/alerts?limit=100", requestOptions).catch(() => null)
        ]);
        if (!response.ok || !scheduleResponse.ok) {
            throw new Error(
                `HTTP ${!response.ok ? response.status : scheduleResponse.status}`
            );
        }

        state.report = await response.json();
        state.scheduleReport = await scheduleResponse.json();
        state.metrics = metricsResponse?.ok ? await metricsResponse.json() : null;
        state.alerts = alertsResponse?.ok ? await alertsResponse.json() : [];
        state.page = state.report.page.number;
        state.schedulePage = state.scheduleReport.page.number;
        ensureSelection();
        ensureScheduleSelection();
        await loadScheduleExecutions(requestOptions);
        elements.errorBox.textContent = "";
        elements.lastUpdated.textContent =
            `Updated ${new Date(state.report.generatedAt).toLocaleTimeString()}`;
        render();
        scheduleRefresh();
    } catch (error) {
        if (error.name !== "AbortError") {
            elements.errorBox.textContent = `Unable to load report: ${error.message}`;
        }
    } finally {
        elements.refreshButton.classList.remove("refreshing");
    }
}

function scheduleRefresh() {
    window.clearTimeout(state.timer);
    if (!state.live) {
        disconnectLiveStream();
        return;
    }
    if ("EventSource" in window) {
        connectLiveStream();
        if (state.eventSource) {
            return;
        }
    }
    const interval = state.report?.refreshIntervalMillis || 2000;
    state.timer = window.setTimeout(refresh, interval);
}

function connectLiveStream() {
    if (state.eventSource) {
        return;
    }
    const source = new EventSource("./api/events");
    state.eventSource = source;
    source.addEventListener("lifecycle", () => {
        window.clearTimeout(state.eventRefreshTimer);
        state.eventRefreshTimer = window.setTimeout(refresh, 180);
    });
    source.onerror = () => {
        source.close();
        if (state.eventSource === source) {
            state.eventSource = null;
        }
        const interval = state.report?.refreshIntervalMillis || 2000;
        state.timer = window.setTimeout(refresh, interval);
    };
}

function disconnectLiveStream() {
    window.clearTimeout(state.eventRefreshTimer);
    if (state.eventSource) {
        state.eventSource.close();
        state.eventSource = null;
    }
}

function render() {
    renderMetrics();
    renderOperations();
    renderPagination();
    renderTree();
    renderSchedules();
    renderScheduleDetails();
    renderObservability();
}

function switchView(view) {
    state.activeView = view;
    const schedules = view === "schedules";
    const observability = view === "observability";
    const operations = !schedules && !observability;
    elements.operationsTab.classList.toggle("active", operations);
    elements.schedulesTab.classList.toggle("active", schedules);
    elements.observabilityTab.classList.toggle("active", observability);
    elements.operationMetrics.hidden = !operations;
    elements.operationControls.hidden = !operations;
    elements.operationStatus.hidden = !operations;
    elements.operationWorkspace.hidden = !operations;
    elements.scheduleView.hidden = !schedules;
    elements.observabilityView.hidden = !observability;
}

function renderObservability() {
    const metrics = state.metrics;
    if (!metrics?.available) {
        elements.runtimeMetrics.innerHTML =
            `<div class="empty-state">Micrometer is not available. Live clients: ${
                formatCount(metrics?.liveClients || 0)
            }.</div>`;
    } else {
        elements.runtimeMetrics.innerHTML = metrics.meters.map((meter) => `
            <div class="diagnostic-row">
                <strong>${escapeHtml(meter.name)}</strong>
                <span>${formatCount(meter.value)}</span>
            </div>
        `).join("") || `<div class="empty-state">No GhostWork meters yet.</div>`;
    }
    elements.alertList.innerHTML = state.alerts.map((alert) => `
        <div class="alert-row severity-${escapeHtml(alert.severity)}">
            <div>
                <strong>${escapeHtml(alert.summary)}</strong>
                <span>${escapeHtml(alert.type)} · ${escapeHtml(alert.state)}</span>
            </div>
            <span>${formatCount(alert.occurrences)}×</span>
        </div>
    `).join("") || `<div class="empty-state">No active diagnostics.</div>`;
}

function ensureScheduleSelection() {
    const schedules = state.scheduleReport?.schedules || [];
    if (!schedules.some(item => item.id.value === state.selectedScheduleId)) {
        state.selectedScheduleId = schedules[0]?.id.value || null;
    }
}

async function loadScheduleExecutions(requestOptions) {
    if (!state.selectedScheduleId) {
        state.scheduleExecutions = null;
        return;
    }
    const response = await fetch(
        `./api/schedules/${state.selectedScheduleId}/executions?size=100`,
        requestOptions
    );
    if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
    }
    state.scheduleExecutions = await response.json();
}

function renderSchedules() {
    elements.scheduleList.replaceChildren();
    const schedules = state.scheduleReport?.schedules || [];
    if (schedules.length === 0) {
        elements.scheduleList.innerHTML =
            `<div class="empty-state">No schedules match the current filter.</div>`;
    }
    for (const schedule of schedules) {
        const id = schedule.id.value;
        const button = document.createElement("button");
        button.type = "button";
        button.className =
            `operation-row ${id === state.selectedScheduleId ? "selected" : ""}`;
        button.innerHTML = `
            <span class="operation-main">
                <span class="operation-title">
                    <span class="state-dot state-${schedule.state}"></span>
                    <strong>${escapeHtml(schedule.name)}</strong>
                </span>
                <span class="operation-meta">
                    ${escapeHtml(schedule.type)} ·
                    ${formatCount(schedule.statistics.startedExecutions)} executions
                </span>
            </span>
            <span class="operation-summary">
                <strong>${formatDuration(durationMillis(schedule.statistics.maxDuration))}</strong>
                <span>max duration</span>
            </span>`;
        button.addEventListener("click", async () => {
            state.selectedScheduleId = id;
            await loadScheduleExecutions({
                headers: { "Accept": "application/json" },
                cache: "no-store"
            });
            renderSchedules();
            renderScheduleDetails();
        });
        elements.scheduleList.appendChild(button);
    }
    const page = state.scheduleReport?.page;
    elements.schedulePageLabel.textContent = !page || page.totalPages === 0
        ? "Page 0 of 0"
        : `Page ${page.number + 1} of ${page.totalPages}`;
    elements.previousSchedulePage.disabled = !page || page.number === 0;
    elements.nextSchedulePage.disabled =
        !page || page.totalPages === 0 || page.number + 1 >= page.totalPages;
}

function renderScheduleDetails() {
    const report = state.scheduleExecutions;
    if (!report) {
        elements.scheduleTitle.textContent = "Execution history";
        elements.scheduleState.textContent = "No selection";
        elements.scheduleState.className = "state-chip state-muted";
        elements.scheduleSummary.replaceChildren();
        elements.executionList.textContent =
            "Select a schedule to inspect its executions.";
        return;
    }
    const schedule = report.schedule;
    const statistics = schedule.statistics;
    elements.scheduleTitle.textContent = schedule.name;
    elements.scheduleState.textContent = schedule.state;
    elements.scheduleState.className = `state-chip state-${schedule.state}`;
    elements.scheduleSummary.innerHTML = `
        <div><span>Started</span><strong>${formatCount(statistics.startedExecutions)}</strong></div>
        <div><span>Failed</span><strong>${formatCount(statistics.failedExecutions)}</strong></div>
        <div><span>Late</span><strong>${formatCount(statistics.lateExecutions)}</strong></div>
        <div><span>Overlaps</span><strong>${formatCount(statistics.overlappingExecutions)}</strong></div>
        <div><span>Possibly missed</span><strong>${formatCount(statistics.possiblyMissedExecutions)}</strong></div>`;
    elements.executionList.replaceChildren();
    if (report.executions.length === 0) {
        elements.executionList.innerHTML =
            `<div class="empty-state">No retained executions.</div>`;
        return;
    }
    for (const execution of report.executions) {
        const row = document.createElement("div");
        row.className = "execution-row";
        row.innerHTML = `
            <span class="state-dot state-${execution.state}"></span>
            <div>
                <strong>Execution #${execution.executionNumber}</strong>
                <span>${formatInstant(execution.actualStartAt || execution.expectedStartAt)}</span>
            </div>
            <div class="execution-flags">
                ${execution.timing === "LATE" ? "<span>Late</span>" : ""}
                ${execution.overlapping ? "<span>Overlap</span>" : ""}
                ${execution.longRunning ? "<span>Long running</span>" : ""}
                ${execution.possiblyMissed
                    ? `<span>Missed ~${execution.missedExecutionsEstimate}</span>`
                    : ""}
            </div>
            <strong>${formatDuration(durationMillis(execution.duration))}</strong>`;
        elements.executionList.appendChild(row);
    }
}

function durationMillis(duration) {
    if (!duration) {
        return 0;
    }
    if (typeof duration === "number") {
        return duration;
    }
    if (typeof duration === "string" && duration.startsWith("PT")) {
        const match = duration.match(/PT(?:(\d+)H)?(?:(\d+)M)?([\d.]+)?S?/);
        if (match) {
            return ((Number(match[1] || 0) * 3600)
                + (Number(match[2] || 0) * 60)
                + Number(match[3] || 0)) * 1000;
        }
    }
    return 0;
}

function renderMetrics() {
    const totals = state.report.totals;
    elements.operationsTotal.textContent = formatCount(totals.operations);
    elements.operationsRunning.textContent = `${formatCount(totals.runningOperations)} running`;
    elements.tasksTotal.textContent = formatCount(totals.tasks);
    elements.tasksRunning.textContent = `${formatCount(totals.runningTasks)} running`;
    elements.stuckTotal.textContent = formatCount(totals.stuckTasks);
    elements.stuckCaption.textContent =
        `running above ${state.report.stuckThresholdSeconds}s`;
    elements.ghostTotal.textContent = formatCount(totals.ghostTasks);
    elements.resultCount.textContent =
        `${formatCount(state.report.page.totalElements)} matching operations`;
}

function renderOperations() {
    elements.operationList.replaceChildren();

    if (state.report.operations.length === 0) {
        elements.operationList.innerHTML =
            `<div class="empty-state">No operations match the current filters.</div>`;
        return;
    }

    const fragment = document.createDocumentFragment();
    for (const operation of state.report.operations) {
        const button = document.createElement("button");
        button.type = "button";
        button.className =
            `operation-row ${operation.id === state.selectedOperationId ? "selected" : ""}`;
        button.addEventListener("click", () => {
            state.selectedOperationId = operation.id;
            renderOperations();
            renderTree();
        });

        const title = document.createElement("span");
        title.className = "operation-main";
        title.innerHTML = `
            <span class="operation-title">
                <span class="state-dot state-${operation.state}" aria-hidden="true"></span>
                <strong>${escapeHtml(operation.name)}</strong>
            </span>
            <span class="operation-meta">
                ${formatInstant(operation.startedAt)} · ${operation.taskCount} tasks
            </span>
        `;

        const summary = document.createElement("span");
        summary.className = "operation-summary";
        summary.innerHTML = `
            <strong>${formatDuration(operation.durationMillis)}</strong>
            <span>${operation.runningTaskCount > 0
                ? `${operation.runningTaskCount} active`
                : operation.failedTaskCount > 0
                    ? `${operation.failedTaskCount} failed`
                    : operation.state.toLowerCase()}</span>
        `;

        button.append(title, summary);
        fragment.appendChild(button);
    }
    elements.operationList.appendChild(fragment);
}

function renderPagination() {
    const page = state.report.page;
    elements.pageLabel.textContent = page.totalPages === 0
        ? "Page 0 of 0"
        : `Page ${page.number + 1} of ${page.totalPages}`;
    elements.previousPage.disabled = page.number === 0;
    elements.nextPage.disabled =
        page.totalPages === 0 || page.number + 1 >= page.totalPages;
}

function renderTree() {
    const operation = selectedOperation();

    if (!operation) {
        hideTooltip();
        elements.treeTitle.textContent = "Execution tree";
        elements.selectedState.textContent = "No selection";
        elements.selectedState.className = "state-chip state-muted";
        elements.executionTree.className = "tree-empty";
        delete elements.executionTree.dataset.operationId;
        elements.executionTree.textContent =
            "Select an operation to inspect its tasks.";
        return;
    }

    elements.treeTitle.textContent = operation.name;
    elements.selectedState.textContent = operation.state;
    elements.selectedState.className = `state-chip state-${operation.state}`;

    const operationChanged =
        elements.executionTree.dataset.operationId !== operation.id;

    if (operationChanged) {
        hideTooltip();
        elements.executionTree.className = "execution-tree";
        elements.executionTree.dataset.operationId = operation.id;
        elements.executionTree.replaceChildren(createOperationNode());
    }

    updateOperationNode(operation);
    reconcileTaskBranches(operation);
}

function createOperationNode() {
    const root = document.createElement("article");
    root.className = "operation-node";
    root.innerHTML = `
        <div class="node-head">
            <span class="node-kicker">Operation</span>
            <span class="state-chip operation-node-state"></span>
        </div>
        <strong class="operation-node-name"></strong>
        <div class="node-stats">
            <span class="operation-node-duration"></span>
            <span class="operation-node-task-count"></span>
            <span class="operation-node-started"></span>
        </div>
    `;
    return root;
}

function updateOperationNode(operation) {
    const root = elements.executionTree.querySelector(".operation-node");
    const stateChip = root.querySelector(".operation-node-state");

    stateChip.textContent = operation.state;
    stateChip.className =
        `state-chip operation-node-state state-${operation.state}`;
    root.querySelector(".operation-node-name").textContent = operation.name;
    root.querySelector(".operation-node-duration").textContent =
        formatDuration(operation.durationMillis);
    root.querySelector(".operation-node-task-count").textContent =
        `${operation.taskCount} tasks`;
    root.querySelector(".operation-node-started").textContent =
        formatInstant(operation.startedAt);
    updateRequestDetails(root, operation);
    updateTimeline(root, operation);
}

function updateRequestDetails(root, operation) {
    let details = elements.executionTree.querySelector(".request-details");
    const metadata = operation.requestMetadata;
    const cancellation = operation.cancellation;
    if (!metadata && !cancellation?.requested) {
        details?.remove();
        return;
    }
    if (!details) {
        details = document.createElement("section");
        details.className = "request-details";
        root.insertAdjacentElement("afterend", details);
    }
    const values = [];
    if (metadata) {
        values.push(
            ["Request ID", metadata.requestId],
            ["Route", `${metadata.httpMethod} ${metadata.uriTemplate}`],
            ["Status", metadata.responseStatus ?? "running"],
            ["Remote", metadata.remoteAddress || "unknown"],
            ["Principal", metadata.principalName || "anonymous"],
            ["Async", metadata.async ? "yes" : "no"],
            ["Ghost tasks", operation.ghostTaskCount || 0],
            ["Completed", metadata.completedAt
                ? formatInstant(metadata.completedAt)
                : "running"]
        );
    }
    if (cancellation?.requested) {
        values.push(
            ["Cancellation", `${cancellation.cause} · ${cancellation.stillActiveTasks} active`],
            ["Targeted", cancellation.targetedTasks],
            ["Cancelled", cancellation.cancelledTasks],
            ["Requested", formatInstant(cancellation.requestedAt)]
        );
    }
    details.innerHTML = values.map(([label, value]) =>
        `<span>${escapeHtml(label)}<br><strong>${escapeHtml(value)}</strong></span>`
    ).join("");
}

function updateTimeline(root, operation) {
    let timeline = elements.executionTree.querySelector(".timeline");
    if (!operation.timeline?.length) {
        timeline?.remove();
        return;
    }
    if (!timeline) {
        timeline = document.createElement("section");
        timeline.className = "timeline";
        const details = elements.executionTree.querySelector(".request-details");
        (details || root).insertAdjacentElement("afterend", timeline);
    }
    timeline.innerHTML = `
        <strong>Timeline</strong>
        ${operation.timeline.map((entry) => `
            <div class="timeline-entry">
                <time>${escapeHtml(new Date(entry.timestamp).toLocaleTimeString())}</time>
                <span>${escapeHtml(entry.description)}</span>
            </div>
        `).join("")}
    `;
}

function reconcileTaskBranches(operation) {
    let branches = elements.executionTree.querySelector(".tree-branches");
    const empty = elements.executionTree.querySelector(".tree-no-tasks");

    if (operation.tasks.length === 0) {
        branches?.remove();
        if (!empty) {
            elements.executionTree.appendChild(createEmptyTaskState());
        }
        return;
    }

    empty?.remove();
    if (!branches) {
        branches = document.createElement("div");
        branches.className = "tree-branches";
        elements.executionTree.appendChild(branches);
    }

    const maxDuration = Math.max(
        1,
        ...operation.tasks.map((task) => task.durationMillis || 0)
    );
    const expectedTaskIds = new Set(operation.tasks.map((task) => task.id));
    const existingBranches = new Map();

    for (const branch of branches.querySelectorAll(".tree-branch")) {
        const taskId = branch.querySelector(":scope > .task-leaf")?.dataset.taskId;
        if (!expectedTaskIds.has(taskId)) {
            if (state.tooltipTaskId === taskId) {
                hideTooltip();
            }
            branch.remove();
        } else {
            existingBranches.set(taskId, branch);
        }
    }

    reconcileTaskLevel(
            branches,
            buildTaskForest(operation.tasks),
            existingBranches,
            maxDuration
    );
}

function buildTaskForest(tasks) {
    const nodes = new Map(
            tasks.map((task) => [task.id, {task, children: []}])
    );
    const roots = [];

    for (const node of nodes.values()) {
        const parentId = node.task.parentTaskId;
        const parent = parentId ? nodes.get(parentId) : null;
        if (!parent || createsTaskCycle(node.task.id, parentId, nodes)) {
            roots.push(node);
        } else {
            parent.children.push(node);
        }
    }

    return roots;
}

function createsTaskCycle(taskId, parentId, nodes) {
    const visited = new Set([taskId]);
    let currentId = parentId;

    while (currentId) {
        if (visited.has(currentId)) {
            return true;
        }
        visited.add(currentId);
        currentId = nodes.get(currentId)?.task.parentTaskId;
    }

    return false;
}

function reconcileTaskLevel(container, nodes, existingBranches, maxDuration) {
    const directTaskIds = new Set(nodes.map((node) => node.task.id));

    nodes.forEach((node, index) => {
        const task = node.task;
        let branch = existingBranches.get(task.id);
        if (!branch) {
            branch = createTaskBranch();
            existingBranches.set(task.id, branch);
        }

        const currentBranchAtIndex = container.children[index];
        if (currentBranchAtIndex !== branch) {
            container.insertBefore(branch, currentBranchAtIndex || null);
        }

        updateTaskLeaf(
                branch.querySelector(":scope > .task-leaf"),
                task,
                maxDuration
        );

        const children = branch.querySelector(":scope > .task-children");
        reconcileTaskLevel(
                children,
                node.children,
                existingBranches,
                maxDuration
        );
        children.hidden = node.children.length === 0;
    });

    for (const branch of Array.from(container.children)) {
        const taskId = branch.querySelector(":scope > .task-leaf")?.dataset.taskId;
        if (!directTaskIds.has(taskId)) {
            branch.remove();
        }
    }
}

function createEmptyTaskState() {
    const empty = document.createElement("div");
    empty.className = "tree-no-tasks";
    empty.innerHTML = `
        <span aria-hidden="true"></span>
        <p><strong>No tracked tasks</strong><br>
        The operation ran without calls through <code>GhostWork.executor()</code>.</p>
    `;
    return empty;
}

function createTaskBranch() {
    const branch = document.createElement("div");
    branch.className = "tree-branch";

    const leaf = document.createElement("article");
    leaf.tabIndex = 0;
    leaf.className = "task-leaf";
    leaf.innerHTML = `
        <div class="task-line">
            <span class="task-status" aria-hidden="true"></span>
            <strong class="task-name"></strong>
            <span class="task-duration"></span>
        </div>
        <div class="task-subline">
            <span class="task-state-label"></span>
            <span class="diagnostic-label" hidden></span>
            <span class="task-started"></span>
        </div>
        <div class="duration-track" aria-hidden="true">
            <span class="duration-fill"></span>
        </div>
    `;

    leaf.addEventListener(
            "mouseenter",
            (event) => showTooltip(leaf.currentTask, event)
    );
    leaf.addEventListener("mousemove", positionTooltip);
    leaf.addEventListener("mouseleave", hideTooltip);
    leaf.addEventListener(
            "focus",
            (event) => showTooltip(leaf.currentTask, event)
    );
    leaf.addEventListener("blur", hideTooltip);
    branch.appendChild(leaf);

    const children = document.createElement("div");
    children.className = "task-children";
    children.hidden = true;
    branch.appendChild(children);

    return branch;
}

function updateTaskLeaf(leaf, task, maxDuration) {
    const className = [
        "task-leaf",
        `timing-${task.timing}`,
        `task-state-${task.state}`,
        task.stuck ? "is-stuck" : "",
        task.ghost ? "is-ghost" : ""
    ].filter(Boolean).join(" ");

    if (leaf.className !== className) {
        leaf.className = className;
    }
    leaf.currentTask = task;
    leaf.dataset.taskId = task.id;

    const relativeWidth = Math.max(
        6,
        Math.round(((task.durationMillis || 0) / maxDuration) * 100)
    );
    const diagnostic = task.classification === "CANCELLATION_IGNORED"
        ? "Cancel ignored"
        : task.classification === "DETACHED"
            ? "Detached"
            : task.ghost
                ? "Ghost"
            : task.stuck
            ? "Stuck"
            : task.cancellation?.cancellationRequested
                ? task.cancellation.gracePeriodExceeded
                    ? "Cancel ignored"
                    : "Cancel requested"
            : task.timing === "CRITICAL"
                ? "Critical"
                : task.timing === "SLOW"
                    ? "Slow"
                    : "";

    leaf.querySelector(".task-name").textContent = task.name;
    leaf.querySelector(".task-duration").textContent =
        formatDuration(task.durationMillis || 0);
    leaf.querySelector(".task-state-label").textContent = task.state;
    leaf.querySelector(".task-started").textContent =
        formatInstant(task.startedAt || task.createdAt);

    const diagnosticLabel = leaf.querySelector(".diagnostic-label");
    diagnosticLabel.textContent = diagnostic;
    diagnosticLabel.hidden = !diagnostic;
    leaf.querySelector(".duration-fill").style.setProperty(
            "--task-width",
            `${relativeWidth}%`
    );

    if (state.tooltipTaskId === task.id && !elements.tooltip.hidden) {
        updateTooltipContent(task);
    }
}

function showTooltip(task, event) {
    if (!task) {
        return;
    }
    state.tooltipTaskId = task.id;
    updateTooltipContent(task);
    elements.tooltip.hidden = false;
    positionTooltip(event);
}

function updateTooltipContent(task) {
    elements.tooltipTitle.textContent = task.name;
    elements.tooltipState.textContent = task.state;
    elements.tooltipDuration.textContent = task.durationMillis == null
        ? "Not started"
        : formatDuration(task.durationMillis);
    elements.tooltipQueue.textContent = formatDuration(task.queueMillis || 0);
    elements.tooltipStarted.textContent = formatInstant(task.startedAt);
    elements.tooltipFinished.textContent = task.finishedAt
        ? formatInstant(task.finishedAt)
        : "Still running";
    elements.tooltipParent.textContent = task.parentTaskId || "Root task";
    const metadata = task.executionMetadata;
    elements.tooltipCallSite.textContent = formatCodeLocation(
            metadata?.source?.callSite
    );
    elements.tooltipExecutor.textContent = formatExecutor(metadata?.executor);
    elements.tooltipThread.textContent = formatThread(metadata?.thread);
    renderCallTrace(metadata?.source?.callTrace || []);
    elements.tooltipCancellation.textContent =
        task.cancellation?.cancellationRequested
            ? `${task.cancellation.status} · ${task.cancellation.cancellationCause} · ${task.cancellation.policy}`
            : `Not requested · ${task.cancellation?.mode || "INHERIT"}`;
    elements.tooltipId.textContent = task.id;
    elements.tooltipDiagnostic.textContent =
        task.cancellation?.gracePeriodExceeded
            ? "Cancellation was requested, but the task stayed active beyond the configured grace period."
            : task.cancellation?.cancellationError
                ? `Cancellation callback failed: ${task.cancellation.cancellationError}`
                : task.classification === "DETACHED"
                    ? "Detached task: it may intentionally outlive its owner operation."
                    : task.ghost
        ? "Ghost task: the task is still running after its parent operation finished."
        : task.stuck
            ? `Stuck task: running longer than ${state.report.stuckThresholdSeconds} seconds.`
            : task.timing === "CRITICAL"
                ? "Completed or running beyond the configured critical duration."
                : task.timing === "SLOW"
                    ? "This task crossed the configured slow duration."
                    : "This task is within the expected duration.";
}

function renderCallTrace(trace) {
    elements.tooltipCallTrace.replaceChildren(
            ...trace.map((location) => {
                const item = document.createElement("li");
                item.textContent = formatCodeLocation(location);
                return item;
            })
    );
    elements.tooltipCallTrace.parentElement.hidden = trace.length === 0;
}

function formatCodeLocation(location) {
    if (!location) {
        return "Unavailable";
    }
    const simpleClassName = location.className
        ? location.className.split(".").at(-1)
        : "unknown";
    const source = location.fileName
        ? `${location.fileName}${location.lineNumber ? `:${location.lineNumber}` : ""}`
        : "source unavailable";
    return `${simpleClassName}.${location.methodName} · ${source}`;
}

function formatExecutor(executor) {
    if (!executor) {
        return "Unavailable";
    }
    const name = executor.beanName || executor.implementationClass;
    return `${name} · ${executor.submissionSource}`;
}

function formatThread(thread) {
    if (!thread) {
        return "Not started";
    }
    return `${thread.name} #${thread.id}${thread.virtual ? " · virtual" : ""}`;
}

function positionTooltip(event) {
    if (elements.tooltip.hidden) {
        return;
    }
    const margin = 14;
    const width = elements.tooltip.offsetWidth;
    const height = elements.tooltip.offsetHeight;
    const anchor = event.currentTarget?.getBoundingClientRect();
    const pointerX = Number.isFinite(event.clientX)
        ? event.clientX
        : anchor?.right || margin;
    const pointerY = Number.isFinite(event.clientY)
        ? event.clientY
        : anchor?.top || margin;
    const requestedX = pointerX + margin;
    const requestedY = pointerY + margin;
    elements.tooltip.style.left =
        `${Math.max(margin, Math.min(requestedX, window.innerWidth - width - margin))}px`;
    elements.tooltip.style.top =
        `${Math.max(margin, Math.min(requestedY, window.innerHeight - height - margin))}px`;
}

function hideTooltip() {
    elements.tooltip.hidden = true;
    state.tooltipTaskId = null;
}

function ensureSelection() {
    const selectedStillVisible = state.report.operations.some(
        (operation) => operation.id === state.selectedOperationId
    );
    if (!selectedStillVisible) {
        state.selectedOperationId = state.report.operations[0]?.id || null;
    }
}

function selectedOperation() {
    return state.report?.operations.find(
        (operation) => operation.id === state.selectedOperationId
    );
}

function formatCount(value) {
    return new Intl.NumberFormat().format(Number(value || 0));
}

function formatDuration(value) {
    const millis = Number(value || 0);
    if (millis < 1000) {
        return `${Math.round(millis)} ms`;
    }
    const seconds = millis / 1000;
    if (seconds < 60) {
        return `${seconds.toFixed(1)} s`;
    }
    const minutes = Math.floor(seconds / 60);
    const rest = Math.round(seconds % 60);
    return `${minutes}m ${rest}s`;
}

function formatInstant(value) {
    if (!value) {
        return "not started";
    }
    return new Date(value).toLocaleString();
}

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll("\"", "&quot;")
        .replaceAll("'", "&#039;");
}

refresh();
