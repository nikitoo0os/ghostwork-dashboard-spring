package io.nikitoo0os.dashboard;

import io.nikitoo0os.GhostWork;
import io.nikitoo0os.event.GhostWorkLifecycleEvent;
import io.nikitoo0os.event.GhostWorkLifecycleEventListener;
import io.nikitoo0os.event.OperationLifecycleEvent;
import io.nikitoo0os.event.ScheduleLifecycleEvent;
import io.nikitoo0os.event.TaskLifecycleEvent;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class GhostWorkLiveEventStream
        implements GhostWorkLifecycleEventListener, AutoCloseable {
    private final GhostWork ghostWork;
    private final int maxClients;
    private final int clientBufferSize;
    private final ConcurrentMap<UUID, Client> clients = new ConcurrentHashMap<>();
    private final ExecutorService senders = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService heartbeat;
    private final AtomicLong droppedEvents = new AtomicLong();
    private final AtomicBoolean closed = new AtomicBoolean();

    public GhostWorkLiveEventStream(
            GhostWork ghostWork,
            int maxClients,
            int clientBufferSize,
            long heartbeatMillis
    ) {
        this.ghostWork = Objects.requireNonNull(ghostWork);
        this.maxClients = maxClients;
        this.clientBufferSize = clientBufferSize;
        this.heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ghostwork-dashboard-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        ghostWork.addLifecycleEventListener(this);
        heartbeat.scheduleAtFixedRate(
                this::heartbeat,
                heartbeatMillis,
                heartbeatMillis,
                TimeUnit.MILLISECONDS
        );
    }

    public SseEmitter connect() {
        if (closed.get() || clients.size() >= maxClients) {
            throw new IllegalStateException("GhostWork live client limit reached");
        }
        SseEmitter emitter = new SseEmitter(0L);
        Client client = new Client(emitter, clientBufferSize);
        clients.put(client.id, client);
        emitter.onCompletion(() -> remove(client));
        emitter.onTimeout(() -> remove(client));
        emitter.onError(error -> remove(client));
        senders.submit(() -> send(client));
        client.offer(new Message(0, "connected", new LiveEvent(
                0, Instant.now(), "SYSTEM", "CONNECTED", null
        )));
        return emitter;
    }

    @Override
    public void onEvent(GhostWorkLifecycleEvent event) {
        LiveEvent payload = payload(event);
        Message message = new Message(event.sequence(), "lifecycle", payload);
        clients.values().forEach(client -> {
            if (!client.offer(message)) {
                droppedEvents.incrementAndGet();
            }
        });
    }

    public int clientCount() {
        return clients.size();
    }

    public long droppedEventCount() {
        return droppedEvents.get();
    }

    private void heartbeat() {
        Message message = new Message(0, "heartbeat", new LiveEvent(
                0, Instant.now(), "SYSTEM", "HEARTBEAT", null
        ));
        clients.values().forEach(client -> {
            if (!client.offer(message)) {
                droppedEvents.incrementAndGet();
            }
        });
    }

    private void send(Client client) {
        try {
            while (!client.closed.get()) {
                Message message = client.queue.take();
                client.emitter.send(SseEmitter.event()
                        .id(Long.toString(message.sequence))
                        .name(message.name)
                        .data(message.data));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalStateException disconnected) {
            client.emitter.completeWithError(disconnected);
        } finally {
            remove(client);
        }
    }

    private void remove(Client client) {
        if (clients.remove(client.id, client)) {
            client.closed.set(true);
        }
    }

    private static LiveEvent payload(GhostWorkLifecycleEvent event) {
        if (event instanceof OperationLifecycleEvent operation) {
            return new LiveEvent(
                    event.sequence(), event.occurredAt(), "OPERATION",
                    operation.type().name(), operation.operation().id().toString()
            );
        }
        if (event instanceof TaskLifecycleEvent task) {
            return new LiveEvent(
                    event.sequence(), event.occurredAt(), "TASK",
                    task.type().name(), task.task().id().toString()
            );
        }
        ScheduleLifecycleEvent schedule = (ScheduleLifecycleEvent) event;
        return new LiveEvent(
                event.sequence(), event.occurredAt(), "SCHEDULE",
                schedule.type().name(), schedule.schedule().id().toString()
        );
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        ghostWork.removeLifecycleEventListener(this);
        clients.values().forEach(client -> client.emitter.complete());
        clients.clear();
        heartbeat.shutdownNow();
        senders.shutdownNow();
    }

    public record LiveEvent(
            long sequence,
            Instant occurredAt,
            String category,
            String type,
            String entityId
    ) {
    }

    private record Message(long sequence, String name, LiveEvent data) {
    }

    private static final class Client {
        private final UUID id = UUID.randomUUID();
        private final SseEmitter emitter;
        private final ArrayBlockingQueue<Message> queue;
        private final AtomicBoolean closed = new AtomicBoolean();

        private Client(SseEmitter emitter, int capacity) {
            this.emitter = emitter;
            queue = new ArrayBlockingQueue<>(capacity);
        }

        private boolean offer(Message message) {
            return !closed.get() && queue.offer(message);
        }
    }
}
