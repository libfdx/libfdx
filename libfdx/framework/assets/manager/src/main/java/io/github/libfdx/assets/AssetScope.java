package io.github.libfdx.assets;

import io.github.libfdx.core.Disposable;

import java.util.function.Consumer;

/**
 * Application-owned group of asset leases, bound to one manager and its resource
 * domain. Create/use/dispose on that manager's application thread. Closing the
 * scope releases its remaining leases, including pending ones; other scopes,
 * standalone leases, direct loads, and dependency owners remain valid.
 *
 * <p>Closing is idempotent and rejects further loads. All leases become invalid
 * as closing begins. Queued assignments and batch callbacks are suppressed.
 * Legacy future cancellation callbacks run during disposal, after
 * their lease has released ownership. Cleanup continues if a resource disposer
 * or callback throws, then propagates the first error with later errors suppressed.
 * The manager also closes all its scopes when disposed.</p>
 */
public interface AssetScope extends Disposable {
    /**
     * Acquires a new lease belonging to this scope. Compatible requests share
     * the cached entry but each call creates an independent lease. Releasing
     * the returned lease early removes it from this scope.
     *
     * @param descriptor non-null descriptor in this manager's resource domain
     * @param <T> the asset type
     * @return a non-null owned lease; its result is delivered through update
     */
    <T> AssetLease<T> load(AssetDescriptor<T> descriptor);

    /** Requests a new lease in this scope using default options. */
    default <T> AssetLease<T> load(String path, Class<T> type) {
        return load(AssetDescriptor.of(path, type));
    }

    /**
     * Assigns a borrowed result once during a manager update, including cache hits.
     * Releasing the lease or disposing the scope suppresses pending assignments.
     * Failures go to the scope's handler or the manager.
     */
    default <T> AssetLease<T> load(String path, Class<T> type, Consumer<? super T> assignment) {
        throw new UnsupportedOperationException("This scope does not support queued assignments");
    }

    /** Returns a borrowed result of a successful live lease in this scope, or throws. */
    default <T> T get(String path, Class<T> type) {
        throw new UnsupportedOperationException("This scope does not support scoped lookup");
    }

    /** Creates an independent group of requests whose leases belong to this scope. */
    default AssetBatch createBatch() {
        throw new UnsupportedOperationException("This scope does not support batches");
    }

    /** Sets the fallback for batch and assignment errors. Null restores the manager fallback. */
    default void onError(Consumer<? super Throwable> handler) {
        throw new UnsupportedOperationException("This scope does not support error callbacks");
    }

}
