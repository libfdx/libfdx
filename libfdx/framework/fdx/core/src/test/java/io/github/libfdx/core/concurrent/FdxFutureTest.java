package io.github.libfdx.core.concurrent;

import io.github.libfdx.core.FdxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies portable future completion and callback behavior.
 *
 * @author xpenatan
 */
final class FdxFutureTest {
    @Test
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void pendingReadsFailWithoutCompletingTheFuture() {
        FdxFuture<String> future = FdxFuture.pending();
        assertThrows(FdxException.class, future::get);
        assertThrows(FdxException.class, future::join);
        assertFalse(future.isDone());
        assertFalse(future.isFailed());

        future.complete(null);
        assertTrue(future.isDone());
        assertNull(future.get());
        assertNull(future.join());
    }

    @Test
    void getAndJoinPreserveRuntimeFailuresAndWrapCheckedFailures() {
        IllegalArgumentException runtime = new IllegalArgumentException("runtime");
        FdxFuture<String> direct = FdxFuture.failed(runtime);
        assertSame(runtime, assertThrows(IllegalArgumentException.class, direct::get));
        assertSame(runtime, assertThrows(IllegalArgumentException.class, direct::join));

        Exception checked = new Exception("checked");
        FdxFuture<String> wrapped = FdxFuture.failed(checked);
        assertSame(checked, assertThrows(FdxException.class, wrapped::get).getCause());
        assertSame(checked, assertThrows(FdxException.class, wrapped::join).getCause());
    }

    @Test
    void dispatchedSuccessDefersEarlyLateAndNestedListenersWithoutDelayingResult() {
        var queue = new ArrayDeque<Runnable>();
        FdxFuture<String> future = FdxFuture.pending(queue::addLast);
        List<String> events = new ArrayList<>();
        future.onSuccess(value -> {
            events.add("early:" + value);
            future.onSuccess(nested -> events.add("nested:" + nested));
        });
        future.onFailure(error -> events.add("wrong"));
        future.complete("ready");
        future.onSuccess(value -> events.add("late:" + value));
        future.complete("ignored");
        assertTrue(events.isEmpty());
        assertEquals("ready", future.get());
        assertEquals(2, queue.size());
        while (!queue.isEmpty()) queue.removeFirst().run();
        assertEquals(List.of("early:ready", "late:ready", "nested:ready"), events);
    }

    @Test
    void dispatchedFailureKeepsResultAndLeavesListenerErrorsToTheDispatcher() {
        var queue = new ArrayDeque<Runnable>();
        FdxFuture<String> future = FdxFuture.pending(queue::addLast);
        var resultError = new IllegalArgumentException("shader failed");
        var listenerError = new IllegalStateException("listener failed");
        List<Throwable> errors = new ArrayList<>();
        future.onFailure(error -> { throw listenerError; });
        future.onFailure(errors::add);
        future.onSuccess(value -> { throw new AssertionError("wrong path"); });
        future.completeExceptionally(resultError);
        future.onFailure(errors::add);
        assertTrue(errors.isEmpty());
        assertSame(resultError, assertThrows(IllegalArgumentException.class, future::get));
        assertSame(listenerError, assertThrows(IllegalStateException.class, queue.removeFirst()::run));
        while (!queue.isEmpty()) queue.removeFirst().run();
        assertEquals(List.of(resultError, resultError), errors);
    }

    @Test
    void successDispatchPreservesOrderAndContinuesAfterCallbackFailures() {
        FdxFuture<String> future = FdxFuture.pending();
        List<String> order = new ArrayList<String>();
        RuntimeException firstFailure = new IllegalStateException("first callback");
        RuntimeException secondFailure = new IllegalArgumentException("second callback");

        future.onSuccess(value -> {
            order.add("first:" + value);
            throw firstFailure;
        });
        future.onSuccess(value -> {
            order.add("second:" + value);
            future.onSuccess(lateValue -> order.add("late:" + lateValue));
            throw secondFailure;
        });
        future.onSuccess(value -> order.add("third:" + value));

        RuntimeException reported = assertThrows(RuntimeException.class, () -> future.complete("ready"));

        assertSame(firstFailure, reported);
        assertEquals(1, reported.getSuppressed().length);
        assertSame(secondFailure, reported.getSuppressed()[0]);
        assertEquals(List.of("first:ready", "second:ready", "third:ready", "late:ready"), order);
        assertTrue(future.isDone());
        assertFalse(future.isFailed());
        assertEquals("ready", future.get());

        future.complete("ignored");
        assertEquals("ready", future.join());
        assertEquals(4, order.size());
    }

    @Test
    void failureDispatchPreservesOriginalResultAndContinuesAfterCallbackFailure() {
        FdxFuture<String> future = FdxFuture.pending();
        List<String> order = new ArrayList<String>();
        RuntimeException resultFailure = new IllegalStateException("operation failed");
        RuntimeException callbackFailure = new IllegalArgumentException("failure callback");

        future.onFailure(error -> {
            assertSame(resultFailure, error);
            order.add("first");
            throw callbackFailure;
        });
        future.onFailure(error -> {
            assertSame(resultFailure, error);
            order.add("second");
        });
        future.onSuccess(value -> order.add("wrong path"));

        RuntimeException reported = assertThrows(RuntimeException.class,
                () -> future.completeExceptionally(resultFailure));

        assertSame(callbackFailure, reported);
        assertEquals(List.of("first", "second"), order);
        assertTrue(future.isDone());
        assertTrue(future.isFailed());
        assertSame(resultFailure, assertThrows(RuntimeException.class, future::get));

        future.complete("ignored");
        future.completeExceptionally(new IllegalStateException("ignored"));
        assertSame(resultFailure, assertThrows(RuntimeException.class, future::join));
    }

    @Test
    void callbacksRegisteredAfterCompletionRunOnceWithoutChangingTheResult() {
        FdxFuture<String> completed = FdxFuture.completed("ready");
        RuntimeException callbackFailure = new IllegalStateException("late callback");

        RuntimeException reported = assertThrows(RuntimeException.class,
                () -> completed.onSuccess(value -> {
                    throw callbackFailure;
                }));
        assertSame(callbackFailure, reported);
        assertEquals("ready", completed.get());

        int[] successCalls = { 0 };
        completed.onSuccess(value -> successCalls[0]++);
        completed.onFailure(error -> successCalls[0] += 100);
        assertEquals(1, successCalls[0]);

        RuntimeException resultFailure = new IllegalArgumentException("failed result");
        FdxFuture<String> failed = FdxFuture.failed(resultFailure);
        int[] failureCalls = { 0 };
        failed.onFailure(error -> {
            assertSame(resultFailure, error);
            failureCalls[0]++;
        });
        failed.onSuccess(value -> failureCalls[0] += 100);
        assertEquals(1, failureCalls[0]);
        assertSame(resultFailure, assertThrows(RuntimeException.class, failed::get));
    }

    @Test
    void successCallbackRegisteredFromAnotherThreadDuringDispatchRunsOnce() throws Exception {
        FdxFuture<String> future = FdxFuture.pending();
        CountDownLatch dispatchStarted = new CountDownLatch(1);
        CountDownLatch releaseDispatch = new CountDownLatch(1);
        AtomicInteger lateCalls = new AtomicInteger();
        AtomicReference<Throwable> completionFailure = new AtomicReference<Throwable>();

        future.onSuccess(value -> {
            dispatchStarted.countDown();
            await(releaseDispatch);
        });

        Thread completionThread = new Thread(() -> {
            try {
                future.complete("ready");
            } catch (Throwable error) {
                completionFailure.set(error);
            }
        }, "fdx-future-success-completion");
        completionThread.start();

        assertTrue(dispatchStarted.await(5L, TimeUnit.SECONDS));
        future.onSuccess(value -> lateCalls.incrementAndGet());
        releaseDispatch.countDown();
        completionThread.join(5_000L);

        assertFalse(completionThread.isAlive());
        assertNull(completionFailure.get());
        assertEquals(1, lateCalls.get());
    }

    @Test
    void failureCallbackRegisteredFromAnotherThreadDuringDispatchRunsOnce() throws Exception {
        FdxFuture<String> future = FdxFuture.pending();
        RuntimeException resultFailure = new IllegalStateException("operation failed");
        CountDownLatch dispatchStarted = new CountDownLatch(1);
        CountDownLatch releaseDispatch = new CountDownLatch(1);
        AtomicInteger lateCalls = new AtomicInteger();
        AtomicReference<Throwable> completionFailure = new AtomicReference<Throwable>();

        future.onFailure(error -> {
            dispatchStarted.countDown();
            await(releaseDispatch);
        });

        Thread completionThread = new Thread(() -> {
            try {
                future.completeExceptionally(resultFailure);
            } catch (Throwable error) {
                completionFailure.set(error);
            }
        }, "fdx-future-failure-completion");
        completionThread.start();

        assertTrue(dispatchStarted.await(5L, TimeUnit.SECONDS));
        future.onFailure(error -> {
            assertSame(resultFailure, error);
            lateCalls.incrementAndGet();
        });
        releaseDispatch.countDown();
        completionThread.join(5_000L);

        assertFalse(completionThread.isAlive());
        assertNull(completionFailure.get());
        assertEquals(1, lateCalls.get());
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5L, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting for callback dispatch");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for callback dispatch", error);
        }
    }
}
