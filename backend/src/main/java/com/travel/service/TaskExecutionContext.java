package com.travel.service;

import java.util.Optional;

public final class TaskExecutionContext {

    private static final ThreadLocal<String> TASK_ID = new ThreadLocal<>();

    private TaskExecutionContext() {
    }

    public static void setTaskId(String taskId) {
        TASK_ID.set(taskId);
    }

    public static Optional<String> currentTaskId() {
        return Optional.ofNullable(TASK_ID.get());
    }

    public static Runnable wrap(String taskId, Runnable runnable) {
        return () -> {
            String previous = TASK_ID.get();
            TASK_ID.set(taskId);
            try {
                runnable.run();
            } finally {
                if (previous == null) {
                    TASK_ID.remove();
                } else {
                    TASK_ID.set(previous);
                }
            }
        };
    }

    public static void clear() {
        TASK_ID.remove();
    }
}
