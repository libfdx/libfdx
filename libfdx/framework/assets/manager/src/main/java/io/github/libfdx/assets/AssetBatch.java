package io.github.libfdx.assets;

import java.util.function.Consumer;

/**
 * A one-shot group of loads within an {@link AssetScope}. Create, populate and observe it
 * on the application thread. Each request starts immediately and belongs to the scope.
 * The batch owns no resources and needs no update or disposal. Closing the scope cancels
 * outstanding notifications. Sibling batches may finish in any order.
 */
public interface AssetBatch {
    /** Starts one request with default options. The scope keeps the returned lease alive. */
    default <T> AssetLease<T> load(String path, Class<T> type) {
        return load(AssetDescriptor.of(path, type));
    }

    /** Adds a request with explicit options before the group is sealed. */
    <T> AssetLease<T> load(AssetDescriptor<T> descriptor);

    /**
     * Assigns a borrowed value as soon as this member succeeds, during a manager update.
     * Keep the callback short. A thrown exception fails only this batch.
     */
    <T> AssetLease<T> load(String path, Class<T> type, Consumer<? super T> assignment);

    /** Seals this batch. Failures go to the scope, then the manager, then propagate from update. */
    default void whenReady(Runnable success) {
        whenReady(success, null);
    }

    /**
     * Seals the group once. Rejects later requests and duplicate registrations. During an
     * update, calls success once after all members, dependencies and assignments succeed,
     * or reports the first failure once to failure (null uses the scope's error handler).
     * Cached and empty groups also wait for an update. Early release of a member before
     * delivery cancels the wait with an error. Closing the owner suppresses both callbacks.
     * Callback exceptions propagate from update after the outcome is fixed.
     */
    void whenReady(Runnable success, Consumer<? super Throwable> failure);

    /**
     * Fraction of top-level requests settled, or one for an empty group. The denominator
     * can grow until sealed. Failure freezes progress, which may reach one even on error.
     */
    float progress();

    /** True while collecting requests or waiting for an outcome, including queued delivery. */
    boolean isLoading();

    /** True after success is delivered. This history does not extend any resource lifetime. */
    boolean isReady();

}
