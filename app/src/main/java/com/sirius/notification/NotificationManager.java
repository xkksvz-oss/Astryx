package com.sirius.notification;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

public final class NotificationManager {
    public enum Level { INFO, SUCCESS, WARNING, ERROR }

    public static final class Notification {
        private final long id;
        private final String title;
        private final String message;
        private final Level level;
        private final long createdAtMillis;

        private Notification(long id, String title, String message, Level level) {
            this.id = id;
            this.title = title;
            this.message = message;
            this.level = level;
            this.createdAtMillis = System.currentTimeMillis();
        }

        public long getId() { return id; }
        public String getTitle() { return title; }
        public String getMessage() { return message; }
        public Level getLevel() { return level; }
        public long getCreatedAtMillis() { return createdAtMillis; }
    }

    public interface Listener {
        void onNotificationsChanged(List<Notification> active);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicLong ids = new AtomicLong(1L);
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final List<Notification> active = new ArrayList<>();
    private volatile boolean closed;

    public long show(String title, String message, Level level, long durationMillis) {
        if (closed) return -1L;
        final long id = ids.getAndIncrement();
        final Notification item = new Notification(
                id,
                title == null ? "SIRIUS" : title,
                message == null ? "" : message,
                level == null ? Level.INFO : level
        );

        mainHandler.post(() -> {
            if (closed) return;
            synchronized (active) { active.add(item); }
            publish();
            if (durationMillis > 0L) mainHandler.postDelayed(() -> dismiss(id), durationMillis);
        });
        return id;
    }

    public void dismiss(long id) {
        mainHandler.post(() -> {
            boolean removed;
            synchronized (active) {
                removed = active.removeIf(item -> item.getId() == id);
            }
            if (removed) publish();
        });
    }

    public List<Notification> getActive() {
        synchronized (active) {
            return Collections.unmodifiableList(new ArrayList<>(active));
        }
    }

    public void addListener(Listener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
            mainHandler.post(this::publish);
        }
    }

    public void removeListener(Listener listener) { listeners.remove(listener); }

    public void shutdown() {
        closed = true;
        mainHandler.removeCallbacksAndMessages(null);
        synchronized (active) { active.clear(); }
        listeners.clear();
    }

    private void publish() {
        List<Notification> snapshot = getActive();
        for (Listener listener : listeners) listener.onNotificationsChanged(snapshot);
    }
}
