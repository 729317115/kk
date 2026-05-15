package com.travel.agent;

import java.util.Optional;

final class AgentRunContext {

    private static final ThreadLocal<String> STATUS = new ThreadLocal<>();
    private static final ThreadLocal<String> REASON = new ThreadLocal<>();

    private AgentRunContext() {
    }

    static void clear() {
        STATUS.remove();
        REASON.remove();
    }

    static void markDegraded(String reason) {
        STATUS.set("DEGRADED");
        REASON.set(reason);
    }

    static Optional<String> statusOverride() {
        return Optional.ofNullable(STATUS.get());
    }

    static Optional<String> reason() {
        return Optional.ofNullable(REASON.get());
    }
}
