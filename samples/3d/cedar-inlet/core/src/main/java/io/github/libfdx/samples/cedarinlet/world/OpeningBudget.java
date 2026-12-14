package io.github.libfdx.samples.cedarinlet.world;

/** Cancellation and cooperative time slices for the CPU-only scene builder. */
public final class OpeningBudget {
    /** Starts an independent continuation and yields that continuation to the platform event loop. */
    public interface Scheduler {
        void start(Runnable task);

        void yieldControl();

    }

    static final OpeningBudget UNLIMITED = new OpeningBudget(null);

    private final Scheduler scheduler;
    private volatile boolean cancelled;
    private long deadline;

    OpeningBudget(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    void cancel() {
        cancelled = true;
    }

    void checkpoint() {
        if (cancelled) throw new IllegalStateException("Scene preparation cancelled");
        if (scheduler == null || System.nanoTime() < deadline) return;
        scheduler.yieldControl();
        if (cancelled) throw new IllegalStateException("Scene preparation cancelled");
        deadline = System.nanoTime() + 6_000_000L;
    }

}
