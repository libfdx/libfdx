package io.github.libfdx.core.concurrent;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.core.FdxException;
import java.util.function.Consumer;

/**
 * A single result or failure. The first completion wins. Both {@link #get()} and
 * {@link #join()} throw immediately while the result is pending. To continue when
 * the result arrives, register {@link #onSuccess} and {@link #onFailure} callbacks.
 *
 * By default, the completing thread invokes matching callbacks in registration
 * order outside the future's lock. Registrations during delivery join the end of
 * the queue. After delivery, the registering thread invokes a matching callback
 * immediately. Use {@link #pending(Consumer)} to dispatch callbacks elsewhere.
 *
 * @param <T> the result type
 * @author xpenatan
 */
public final class FdxFuture<T> {
    private final Array<Consumer<T>> successCallbacks = new Array<Consumer<T>>();
    private final Array<Consumer<Throwable>> failureCallbacks = new Array<Consumer<Throwable>>();
    private boolean done;
    private boolean dispatchingCallbacks;
    private T value;
    private Throwable error;
    private final Consumer<Runnable> callbackDispatcher;

    private FdxFuture() {
        this(null);
    }

    private FdxFuture(Consumer<Runnable> callbackDispatcher) {
        this.callbackDispatcher = callbackDispatcher;
    }

    /**
     * Creates a pending future with inline callback delivery.
     *
     * @param <T> the result type
     * @return a new future that the producer must complete
     */
    public static <T> FdxFuture<T> pending() {
        return new FdxFuture<T>();
    }

    /**
     * Submits each matching callback to the dispatcher, including callbacks
     * registered after completion. The result is available before queued callbacks
     * run. The dispatcher controls execution order, thread and exception handling.
     *
     * @param <T> the result type
     * @param callbackDispatcher accepts each runnable exactly once without throwing or dropping work
     * @return a new pending future
     * @throws NullPointerException if the dispatcher is null
     */
    public static <T> FdxFuture<T> pending(Consumer<Runnable> callbackDispatcher) {
        if (callbackDispatcher == null) throw new NullPointerException("callbackDispatcher");
        return new FdxFuture<T>(callbackDispatcher);
    }

    /**
     * Creates a successful future whose value is immediately available.
     *
     * @param <T> the result type
     * @param value the result, which may be null
     * @return a completed future
     */
    public static <T> FdxFuture<T> completed(T value) {
        FdxFuture<T> future = new FdxFuture<T>();
        future.complete(value);
        return future;
    }

    /**
     * Creates a failed future. Failure listeners receive the original cause.
     *
     * @param <T> the result type
     * @param error the failure, or null to use a new {@link FdxException}
     * @return a completed, failed future
     */
    public static <T> FdxFuture<T> failed(Throwable error) {
        FdxFuture<T> future = new FdxFuture<T>();
        future.completeExceptionally(error != null ? error : new FdxException("Future failed"));
        return future;
    }

    /**
     * Runs the task synchronously on the calling thread. A thrown exception or
     * error becomes the failure of the returned future.
     *
     * @param <T> the result type
     * @param task the work to run
     * @return an already completed future
     * @throws FdxException if the task is null
     */
    public static <T> FdxFuture<T> supply(FdxTask<T> task) {
        if (task == null) {
            throw new FdxException("Future task cannot be null");
        }
        try {
            return completed(task.run());
        } catch (Throwable error) {
            return failed(error);
        }
    }

    /**
     * Registers a callback for successful completion. If success delivery has already
     * finished, the callback runs or is submitted before this method returns.
     *
     * @param callback receives the result, possibly null. A null callback is ignored.
     * @return this future
     */
    public FdxFuture<T> onSuccess(Consumer<T> callback) {
        if (callback == null) {
            return this;
        }
        Consumer<T> listener = callbackDispatcher == null ? callback
                : result -> callbackDispatcher.accept(() -> callback.accept(result));
        T callbackValue = null;
        boolean callNow = false;
        synchronized (this) {
            if (!done) {
                successCallbacks.add(listener);
                return this;
            }
            if (error == null) {
                if (dispatchingCallbacks) {
                    successCallbacks.add(listener);
                    return this;
                }
                callbackValue = value;
                callNow = true;
            }
        }
        if (callNow) {
            listener.accept(callbackValue);
        }
        return this;
    }

    /**
     * Registers a callback for exceptional completion. If failure delivery has already
     * finished, the callback runs or is submitted before this method returns.
     *
     * @param callback receives the failure cause. A null callback is ignored.
     * @return this future
     */
    public FdxFuture<T> onFailure(Consumer<Throwable> callback) {
        if (callback == null) {
            return this;
        }
        Consumer<Throwable> listener = callbackDispatcher == null ? callback
                : result -> callbackDispatcher.accept(() -> callback.accept(result));
        Throwable callbackError = null;
        boolean callNow = false;
        synchronized (this) {
            if (!done) {
                failureCallbacks.add(listener);
                return this;
            }
            if (error != null) {
                if (dispatchingCallbacks) {
                    failureCallbacks.add(listener);
                    return this;
                }
                callbackError = error;
                callNow = true;
            }
        }
        if (callNow) {
            listener.accept(callbackError);
        }
        return this;
    }

    /**
     * Checks whether a result or failure is available. Callback delivery may still be in progress.
     *
     * @return true after either kind of completion
     */
    public synchronized boolean isDone() {
        return done;
    }

    /**
     * Checks whether the future completed exceptionally.
     *
     * @return false while pending or after successful completion
     */
    public synchronized boolean isFailed() {
        return done && error != null;
    }

    /**
     * Reads the result using {@link #get()}. A pending future throws immediately.
     *
     * @return the successful result, possibly null
     * @throws FdxException if pending or if the failure is not a runtime exception
     * @throws RuntimeException if the future failed with that runtime exception
     */
    public T join() {
        return get();
    }

    /**
     * Reads the result without waiting for completion or callback delivery.
     * A pending future throws immediately and remains pending.
     *
     * @return the successful result, possibly null
     * @throws FdxException if pending, or wrapping a failure other than a runtime exception
     * @throws RuntimeException if the future failed with that runtime exception
     */
    public synchronized T get() {
        if (!done) {
            throw new FdxException("Future is not complete");
        }
        if (error != null) {
            if (error instanceof RuntimeException) {
                throw (RuntimeException) error;
            }
            throw new FdxException("Future failed", error);
        }
        return value;
    }

    /**
     * Publishes a successful result unless this future has already completed.
     * If inline callbacks throw, delivery continues and the first failure is rethrown
     * with later failures suppressed. The result remains successful.
     *
     * @param value the result, which may be null
     */
    public void complete(T value) {
        Array<Consumer<T>> callbacks;
        synchronized (this) {
            if (done) {
                return;
            }
            this.value = value;
            done = true;
            dispatchingCallbacks = true;
            callbacks = takeSuccessCallbacks();
            if (callbacks == null) {
                dispatchingCallbacks = false;
            }
            failureCallbacks.clear();
        }
        Throwable callbackFailure = null;
        try {
            while (callbacks != null) {
                callbackFailure = invokeCallbacks(callbacks, value, callbackFailure);
                synchronized (this) {
                    callbacks = takeSuccessCallbacks();
                    if (callbacks == null) {
                        dispatchingCallbacks = false;
                    }
                }
            }
        } finally {
            synchronized (this) {
                dispatchingCallbacks = false;
            }
        }
        rethrowCallbackFailure(callbackFailure);
    }

    /**
     * Publishes a failure unless this future has already completed. Inline callback
     * failures follow the same rules as {@link #complete} and leave the original cause intact.
     *
     * @param error the failure, or null to use a new {@link FdxException}
     */
    public void completeExceptionally(Throwable error) {
        Throwable actualError = error != null ? error : new FdxException("Future failed");
        Array<Consumer<Throwable>> callbacks;
        synchronized (this) {
            if (done) {
                return;
            }
            this.error = actualError;
            done = true;
            dispatchingCallbacks = true;
            callbacks = takeFailureCallbacks();
            if (callbacks == null) {
                dispatchingCallbacks = false;
            }
            successCallbacks.clear();
        }
        Throwable callbackFailure = null;
        try {
            while (callbacks != null) {
                callbackFailure = invokeCallbacks(callbacks, actualError, callbackFailure);
                synchronized (this) {
                    callbacks = takeFailureCallbacks();
                    if (callbacks == null) {
                        dispatchingCallbacks = false;
                    }
                }
            }
        } finally {
            synchronized (this) {
                dispatchingCallbacks = false;
            }
        }
        rethrowCallbackFailure(callbackFailure);
    }

    private Array<Consumer<T>> takeSuccessCallbacks() {
        if (successCallbacks.isEmpty()) {
            return null;
        }
        Array<Consumer<T>> callbacks = new Array<Consumer<T>>(successCallbacks);
        successCallbacks.clear();
        return callbacks;
    }

    private Array<Consumer<Throwable>> takeFailureCallbacks() {
        if (failureCallbacks.isEmpty()) {
            return null;
        }
        Array<Consumer<Throwable>> callbacks = new Array<Consumer<Throwable>>(failureCallbacks);
        failureCallbacks.clear();
        return callbacks;
    }

    private static <V> Throwable invokeCallbacks(Array<Consumer<V>> callbacks, V callbackValue,
            Throwable firstFailure) {
        Throwable failure = firstFailure;
        for (int i = 0; i < callbacks.size(); i++) {
            try {
                callbacks.get(i).accept(callbackValue);
            } catch (Throwable callbackFailure) {
                if (failure == null) {
                    failure = callbackFailure;
                } else if (failure != callbackFailure) {
                    failure.addSuppressed(callbackFailure);
                }
            }
        }
        return failure;
    }

    private static void rethrowCallbackFailure(Throwable failure) {
        if (failure == null) {
            return;
        }
        if (failure instanceof RuntimeException) {
            throw (RuntimeException) failure;
        }
        if (failure instanceof Error) {
            throw (Error) failure;
        }
        throw new FdxException("Future callback failed", failure);
    }
}
