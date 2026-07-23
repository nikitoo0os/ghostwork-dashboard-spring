const state = {
    report: null,
    selectedOperationId: null,
    filter: "",
    stateFilter: "",
    sort: "startedAt"
};

const elements = {
    thresholdInput: document.querySelector("#thresholdInput"),
    filterInput: document.querySelector("#filterInput"),
    stateFilter: document.querySelector("#stateFilter"),
    sortSelect: document.querySelector("#sortSelect"),
    refreshButton: document.querySelector("#refreshButton"),
    operationsTotal: document.querySelector("#operationsTotal"),
    operationsRunning: document.querySelector("#operationsRunning"),
    tasksTotal: document.querySelector("#tasksTotal"),
    tasksRunning: document.querySelector("#tasksRunning"),
    stuckTotal: document.querySelector("#stuckTotal"),
    ghostTotal: document.querySelector("#ghostTotal"),
    lastUpdated: document.querySelector("#lastUpdated"),
    errorBox: document.querySelector("#errorBox"),
    operationList: document.querySelector("#operationList"),
    details: document.querySelector("#details"),
    selectedState: document.querySelector("#selectedState")
};

elements.refreshButton.addEventListener("click", () => refresh());
elements.thresholdInput.addEventListener("change", () => refresh());
elements.filterInput.addEventListener("input", (event) => {
    state.filter = event.target.value.trim().toLowerCase();
    render();
});
elements.stateFilter.addEventListener("change", (event) => {
    state.stateFilter = event.target.value;
    render();
});
elements.sortSelect.addEventListener("change", (event) => {
    state.sort = event.target.value;
    render();
});

async function refresh() {
    const threshold = Number(elements.thresholdInput.value || 60);
    try {
        elements.errorBox.textContent = "";
        const response = await fetch(`./api/report?stuckThresholdSeconds=${threshold}`, {
            headers: { "Accept": "application/json" }
        });
        if (!response.ok) {
            throw new Error(`HTTP ${response.status}`);
        }
        state.report = await response.json();
        elements.lastUpdated.textContent = `Updated ${new Date(state.report.generatedAt).toLocaleTimeString()}`;
        render();
    } catch (error) {
        elements.errorBox.textContent = `Unable to load report: ${error.message}`;
    }
}

function render() {
    if (!state.report) {
        return;
    }

    renderMetrics();
    renderOperations();
    renderDetails();
}

function renderMetrics() {
    const totals = state.report.totals;
    elements.operationsTotal.textContent = totals.operations;
    elements.operationsRunning.textContent = `${totals.runningOperations} running`;
    elements.tasksTotal.textContent = totals.tasks;
    elements.tasksRunning.textContent = `${totals.runningTasks} running`;
    elements.stuckTotal.textContent = totals.stuckTasks;
    elements.ghostTotal.textContent = totals.ghostTasks;
}

function renderOperations() {
    const operations = filteredOperations();
    elements.operationList.innerHTML = "";

    if (operations.length === 0) {
        elements.operationList.innerHTML = `<div class="empty-state">No operations match the current filters.</div>`;
        return;
    }

    for (const operation of operations) {
        const card = document.createElement("article");
        card.className = `operation-card ${operation.id === state.selectedOperationId ? "selected" : ""}`;
        card.addEventListener("click", () => {
            state.selectedOperationId = operation.id;
            render();
        });

        card.innerHTML = `
            <div>
                <div class="operation-title">
                    <span class="state-chip state-${operation.state}">${operation.state}</span>
                    <span class="operation-name" title="${escapeHtml(operation.name)}">${escapeHtml(operation.name)}</span>
                </div>
                <div class="operation-meta">
                    <span>${operation.taskCount} tasks</span>
                    <span>${operation.runningTaskCount} running</span>
                    <span>${operation.failedTaskCount} failed</span>
                    <span>${formatInstant(operation.startedAt)}</span>
                </div>
            </div>
            <div class="duration">${formatDuration(operation.durationMillis)}</div>
        `;
        elements.operationList.appendChild(card);
    }
}

function renderDetails() {
    const operation = selectedOperation();
    if (!operation) {
        elements.selectedState.textContent = "No selection";
        elements.selectedState.className = "state-chip muted";
        elements.details.className = "details-empty";
        elements.details.textContent = "Select an operation to inspect its task timeline.";
        return;
    }

    elements.selectedState.textContent = operation.state;
    elements.selectedState.className = `state-chip state-${operation.state}`;
    elements.details.className = "details-body";

    const tasks = state.report.tasks
        .filter((task) => task.operationId === operation.id)
        .sort((left, right) => (right.durationMillis || 0) - (left.durationMillis || 0));
    const maxDuration = Math.max(1, ...tasks.map((task) => task.durationMillis || 0));

    elements.details.innerHTML = `
        <h2>${escapeHtml(operation.name)}</h2>
        <div class="operation-meta">
            <span>ID ${operation.id.slice(0, 8)}</span>
            <span>Started ${formatInstant(operation.startedAt)}</span>
            <span class="duration">${formatDuration(operation.durationMillis)}</span>
        </div>
        <div class="timeline">
            ${tasks.length === 0 ? `<div class="empty-state">No tasks registered for this operation.</div>` : ""}
            ${tasks.map((task) => renderTask(task, maxDuration)).join("")}
        </div>
    `;
}

function renderTask(task, maxDuration) {
    const width = Math.max(8, Math.round(((task.durationMillis || 0) / maxDuration) * 100));
    const running = task.state === "RUNNING" ? "running" : "";
    return `
        <article class="task-row">
            <div class="task-head">
                <strong>${escapeHtml(task.name)}</strong>
                <span class="state-chip state-${task.state}">${task.state}</span>
            </div>
            <div class="task-meta">
                <span>${formatInstant(task.startedAt || task.createdAt)}</span>
                <span>${formatDuration(task.durationMillis || 0)}</span>
            </div>
            <div class="bar">
                <div class="bar-fill ${running}" style="--width:${width}%"></div>
            </div>
        </article>
    `;
}

function filteredOperations() {
    const operationTaskText = new Map();
    for (const task of state.report.tasks) {
        const previous = operationTaskText.get(task.operationId) || "";
        operationTaskText.set(task.operationId, `${previous} ${task.name} ${task.state}`.toLowerCase());
    }

    return [...state.report.operations]
        .filter((operation) => {
            const text = `${operation.name} ${operation.state} ${operationTaskText.get(operation.id) || ""}`.toLowerCase();
            return !state.filter || text.includes(state.filter);
        })
        .filter((operation) => !state.stateFilter || operation.state === state.stateFilter)
        .sort(compareOperations);
}

function compareOperations(left, right) {
    if (state.sort === "duration") {
        return right.durationMillis - left.durationMillis;
    }
    if (state.sort === "name") {
        return left.name.localeCompare(right.name);
    }
    if (state.sort === "state") {
        return left.state.localeCompare(right.state);
    }
    if (state.sort === "tasks") {
        return right.taskCount - left.taskCount;
    }
    return new Date(right.startedAt || 0) - new Date(left.startedAt || 0);
}

function selectedOperation() {
    if (!state.selectedOperationId && state.report.operations.length > 0) {
        state.selectedOperationId = state.report.operations[0].id;
    }
    return state.report.operations.find((operation) => operation.id === state.selectedOperationId);
}

function formatDuration(value) {
    const millis = Number(value || 0);
    if (millis < 1000) {
        return `${millis} ms`;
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
setInterval(refresh, 2000);

