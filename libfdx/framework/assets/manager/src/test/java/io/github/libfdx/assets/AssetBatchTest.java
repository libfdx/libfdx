package io.github.libfdx.assets;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.files.FileSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

final class AssetBatchTest {
    private final DefaultAssetManager manager = new DefaultAssetManager((FileSystem) Proxy.newProxyInstance(
            FileSystem.class.getClassLoader(), new Class<?>[] { FileSystem.class },
            (proxy, method, args) -> { throw new AssertionError(method); }));
    private final AssetScope scene = manager.createScope();
    private final Map<String, FdxFuture<String>> delayed = new HashMap<>();
    private final List<String> events = new ArrayList<>();
    private final List<Throwable> failures = new ArrayList<>();

    AssetBatchTest() {
        manager.registerLoader(String.class, new AssetLoader<String>() {
            @Override
            public Class<String> type() {
                return String.class;
            }

            @Override
            public FdxFuture<String> load(AssetLoadContext context, AssetDescriptor<String> descriptor) {
                String path = descriptor.path();
                if (path.equals("world")) {
                    FdxFuture<String> result = FdxFuture.pending();
                    context.async(() -> "tiles").onSuccess(child -> {
                        var tiles = context.dependency(child, String.class);
                        context.completeOnUpdate(() -> "world " + tiles.get())
                                .onSuccess(result::complete).onFailure(result::completeExceptionally);
                    });
                    return result;
                }
                return delayed.containsKey(path) ? delayed.get(path) : FdxFuture.completed(path);
            }

        });
    }

    @AfterEach
    void close() {
        manager.dispose();
    }

    private FdxFuture<String> delay(String name) {
        FdxFuture<String> input = FdxFuture.pending();
        delayed.put(name, input);
        return input;
    }

    @Test
    void twoGroupsFinishIndependentlyIncludingLateDependenciesAndAssignments() {
        var tiles = delay("tiles");
        var music = delay("song");
        AssetBatch world = scene.createBatch();
        AssetBatch sound = scene.createBatch();
        world.load("world", String.class, events::add);
        world.load(AssetDescriptor.of("sky", String.class));
        world.whenReady(() -> events.add("play"));
        sound.load("song", String.class);
        sound.whenReady(() -> events.add(scene.get("song", String.class)));

        assertFalse(manager.update());
        assertEquals(0.5f, world.progress());
        assertEquals(0f, sound.progress());
        music.complete("track");
        assertFalse(manager.update());
        assertEquals(List.of("track"), events);
        assertTrue(sound.isReady());
        assertTrue(world.isLoading());

        tiles.complete("map");
        for (int step = 0; world.progress() < 1f && step < 50; step++) {
            assertFalse(manager.update(1, Long.MAX_VALUE));
            assertEquals(1, manager.lastUpdateTaskCount());
        }
        assertEquals(1f, world.progress());
        assertTrue(world.isLoading());
        assertFalse(world.isReady());
        assertEquals(List.of("track", "world map"), events);
        assertTrue(manager.update(1, Long.MAX_VALUE));
        assertTrue(world.isReady());
        assertEquals(List.of("track", "world map", "play"), events);
        assertThrows(FdxException.class, () -> scene.get("tiles", String.class));
        scene.dispose();
        assertNull(manager.find("tiles", String.class));
        assertTrue(sound.isReady());
    }

    @Test
    void cachedLeasesAreCountedIndividuallyAndOnlyAccessibleToTheirOwners() {
        var other = manager.createScope();
        var borrowed = manager.load("a/b", String.class);
        var group = scene.createBatch();
        var first = group.load("a\\b", String.class, events::add);
        var second = group.load("a/b", String.class);
        assertThrows(FdxException.class, () -> scene.get("a/b", String.class));
        assertFalse(manager.update(0, Long.MAX_VALUE));
        assertFalse(manager.update(1, 0));
        assertTrue(events.isEmpty());
        assertFalse(manager.update(1, Long.MAX_VALUE));
        assertEquals(0.5f, group.progress());
        assertSame(borrowed.asset(), scene.get("a/b", String.class));
        assertThrows(FdxException.class, () -> other.get("a/b", String.class));
        assertTrue(manager.update());
        group.whenReady(() -> events.add("ready"));
        assertThrows(FdxException.class, () -> group.whenReady(() -> fail()));
        assertThrows(FdxException.class, () -> group.load("new", String.class));
        assertEquals(List.of("a/b"), events);
        assertTrue(manager.update());
        assertEquals(List.of("a/b", "ready"), events);
        first.dispose();
        assertSame(second.asset(), scene.get("a/b", String.class));
        second.dispose();
        assertThrows(FdxException.class, () -> scene.get("a/b", String.class));
        assertTrue(borrowed.isLoaded());
    }

    @Test
    void emptyGroupsAndReentrantGroupsAlwaysYieldToTheQueue() {
        AssetBatch empty = scene.createBatch();
        assertEquals(1f, empty.progress());
        empty.whenReady(() -> {
            events.add("first");
            scene.createBatch().whenReady(() -> events.add("next"));
        });
        assertTrue(events.isEmpty());
        assertFalse(manager.update(1, Long.MAX_VALUE));
        assertEquals(List.of("first"), events);
        assertTrue(manager.update());
        assertEquals(List.of("first", "next"), events);
    }

    @Test
    void failedDependencyStopsOnlyItsBatchAndReportsParentOnce() {
        var tiles = delay("tiles");
        var later = delay("late");
        AssetBatch group = scene.createBatch();
        group.load("world", String.class);
        group.load("late", String.class, events::add);
        group.whenReady(() -> fail(), failures::add);
        manager.onError(error -> fail(error));
        scene.onError(error -> fail(error));
        manager.update();
        var cause = new IllegalArgumentException("missing tile");
        tiles.completeExceptionally(cause);
        assertFalse(manager.update());
        assertFalse(group.isLoading());
        assertFalse(group.isReady());
        assertEquals(0.5f, group.progress());
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).getMessage().contains("world"));
        assertTrue(failures.get(0).getMessage().contains(String.class.getName()));
        assertSame(cause, failures.get(0).getCause().getCause());

        AssetBatch sibling = scene.createBatch();
        sibling.load("late", String.class, events::add);
        sibling.whenReady(() -> events.add("ok"));
        later.complete("shared");
        assertTrue(manager.update());
        assertEquals(List.of("shared", "ok"), events);
        assertEquals(0.5f, group.progress());
        assertEquals(1, failures.size());
    }

    @Test
    void assignmentFailureIsLocalAndUsesTheNearestHandler() {
        manager.onError(failures::add);
        scene.onError(error -> events.add(error.getCause().getMessage()));
        var bad = scene.createBatch();
        bad.load("x", String.class, ignored -> { throw new IllegalArgumentException("bad UI"); });
        bad.whenReady(() -> fail());
        var good = scene.createBatch();
        good.load("x", String.class);
        good.whenReady(() -> events.add(scene.get("x", String.class)));
        manager.update();
        assertEquals(List.of("bad UI", "x"), events);
        assertTrue(failures.isEmpty());
        assertFalse(bad.isReady());
        assertTrue(good.isReady());
        scene.onError(null);
        scene.load("missing", Integer.class, x -> fail());
        assertTrue(manager.update());
        assertEquals(1, failures.size());
    }

    @Test
    void earlyReleaseCancelsEvenQueuedSuccessAndLeavesSiblingAlive() {
        var first = scene.createBatch();
        var shared = first.load("cached", String.class);
        first.whenReady(() -> fail(), failures::add);
        assertFalse(manager.update(1, Long.MAX_VALUE));
        shared.dispose();
        var other = scene.createBatch();
        other.load("cached", String.class);
        other.whenReady(() -> events.add("ready"));
        assertTrue(failures.isEmpty());
        manager.update();
        assertEquals(1, failures.size());
        assertFalse(first.isReady());
        assertTrue(other.isReady());
        assertEquals(List.of("ready"), events);
    }

    @Test
    void closingScopeSuppressesPendingAndQueuedCallbacksButCancelsLegacyFuturesInline() {
        var gate = delay("slow");
        var first = scene.createBatch();
        first.load("now", String.class);
        first.whenReady(() -> fail(), error -> fail());
        var second = scene.createBatch();
        var slow = second.load("slow", String.class, ignored -> fail());
        slow.future().onFailure(error -> events.add("cancelled"));
        second.whenReady(() -> fail(), error -> fail());
        assertFalse(manager.update(1, Long.MAX_VALUE));
        scene.dispose();
        assertEquals(List.of("cancelled"), events);
        gate.complete("obsolete");
        assertTrue(manager.update());
        assertFalse(first.isLoading());
        assertFalse(second.isLoading());
        assertFalse(first.isReady());
        assertThrows(FdxException.class, scene::createBatch);
    }

    @Test
    void scopeMayCloseInsideAnAssignmentAndManagerMayCloseBeforeNotification() {
        var batch = scene.createBatch();
        batch.load("x", String.class, value -> scene.dispose());
        batch.whenReady(() -> fail(), error -> fail());
        assertTrue(manager.update());
        assertFalse(batch.isLoading());
        var empty = manager.createScope().createBatch();
        empty.whenReady(() -> fail());
        manager.whenReady(() -> fail());
        manager.dispose();
        assertFalse(empty.isLoading());
    }

    @Test
    void terminalExceptionsPropagateAfterTheOutcomeIsFixed() {
        var batch = scene.createBatch();
        var expected = new IllegalStateException("stop");
        batch.whenReady(() -> { throw expected; }, failures::add);
        assertSame(expected, assertThrows(IllegalStateException.class, manager::update));
        assertTrue(batch.isReady());
        assertTrue(manager.update());
        assertTrue(failures.isEmpty());
    }

    @Test
    void snapshotsIncludeEarlierAssignmentsAndExcludeLaterAndIndirectRequests() {
        delay("standalone");
        delay("scoped");
        var late = delay("optional");
        manager.acquire(AssetDescriptor.of("standalone", String.class));
        scene.load("scoped", String.class);
        manager.load("sky", String.class, events::add);
        manager.whenReady(() -> events.add("start"));
        manager.load("optional", String.class, events::add);
        assertTrue(events.isEmpty());
        assertFalse(manager.update());
        assertEquals(List.of("sky", "start"), events);
        late.complete("banner");
        assertFalse(manager.update());
        assertEquals(List.of("sky", "start", "banner"), events);
    }

    @Test
    void directUnloadSuppressesStaleAssignmentsAndWaitsAcrossReacquisition() {
        var input = delay("keep");
        scene.load("keep", String.class, events::add);
        manager.load("keep", String.class, value -> fail());
        manager.whenReady(() -> fail(), error -> fail());
        manager.unload("keep");
        manager.load("keep", String.class, value -> events.add("new"));
        manager.whenReady(() -> events.add("ready"));
        input.complete("held");
        assertTrue(manager.update());
        assertEquals(List.of("new", "held", "ready"), events);
        manager.whenReady(() -> fail());
        manager.unload("keep");
        assertTrue(manager.update());
    }

    @Test
    void directErrorsUseOneRouteAndAFreshRequestCanRetry() {
        var input = delay("required");
        manager.onError(error -> events.add("manager"));
        manager.load("required", String.class, ignored -> fail());
        manager.whenReady(() -> fail(), failures::add);
        input.completeExceptionally(new IllegalStateException("broken"));
        assertTrue(manager.update());
        assertEquals(1, failures.size());
        assertTrue(events.isEmpty());
        manager.unload("required");
        delayed.clear();
        manager.load("required", String.class, events::add);
        manager.whenReady(() -> events.add("ready"));
        manager.load("optional", Integer.class, ignored -> fail());
        assertTrue(manager.update());
        assertEquals(List.of("required", "manager", "ready"), events);
    }

    @Test
    void assignmentErrorsBelongOnlyToSnapshotsThatObservedThatRequest() {
        var badUi = new IllegalArgumentException("bad UI");
        manager.load("sky", String.class, ignored -> { throw badUi; });
        manager.whenReady(() -> fail(), failures::add);
        manager.whenReady(() -> fail(), failures::add);
        assertTrue(manager.update());
        assertEquals(2, failures.size());
        assertSame(badUi, failures.get(0).getCause());
        assertSame(badUi, failures.get(1).getCause());
        manager.load("sky", String.class, events::add);
        manager.whenReady(() -> events.add("recovered"));
        assertTrue(manager.update());
        assertEquals(List.of("sky", "recovered"), events);
    }

    @Test
    void cancellingAWaitRestoresErrorReportingForOtherLiveOwners() {
        manager.onError(failures::add);
        var failure = new IllegalArgumentException("still visible");
        manager.load("sky", String.class, ignored -> { throw failure; });
        manager.load("extra", String.class);
        manager.whenReady(() -> fail(), ignored -> fail());
        manager.unload("extra");
        assertTrue(manager.update());
        assertEquals(1, failures.size());
        assertSame(failure, failures.get(0).getCause());
    }

    @Test
    void closingAScopeCancelsCollectingBatchesEvenAfterTheirLastLeaseWasReleased() {
        var empty = scene.createBatch();
        var batch = scene.createBatch();
        var lease = batch.load("sky", String.class);
        assertTrue(manager.update());
        lease.dispose();
        scene.dispose();
        assertFalse(batch.isLoading());
        assertFalse(empty.isLoading());
        assertEquals(1f, batch.progress());
        assertFalse(batch.isReady());
        assertThrows(FdxException.class, () -> batch.whenReady(() -> fail()));
        assertThrows(FdxException.class, () -> empty.load("moon", String.class));
    }

    @Test
    void cancellingWaitsAfterAnAssignmentErrorReportsItOnceForTheSurvivingOwner() {
        manager.onError(failures::add);
        var failure = new IllegalArgumentException("still visible");
        manager.load("sky", String.class, ignored -> { throw failure; });
        manager.load("extra", String.class);
        manager.whenReady(() -> fail(), ignored -> fail());
        manager.whenReady(() -> fail(), ignored -> fail());
        assertFalse(manager.update(1, Long.MAX_VALUE));
        manager.unload("extra");
        assertTrue(failures.isEmpty());
        assertTrue(manager.update());
        assertEquals(1, failures.size());
        assertSame(failure, failures.getFirst().getCause());
    }

    @Test
    void cancellingAnotherWaitCannotReportAnAlreadyDeliveredFailureTwice() {
        manager.onError(failures::add);
        manager.load("sky", String.class, ignored -> { throw new IllegalStateException("sky"); });
        manager.whenReady(() -> fail(), error -> {
            failures.add(error);
            manager.unload("extra");
        });
        manager.load("extra", String.class);
        manager.whenReady(() -> fail(), ignored -> fail());
        assertTrue(manager.update());
        assertEquals(1, failures.size());
    }

    @Test
    void aReplacementDirectLoadCannotReceiveAnOldAssignmentFailure() {
        manager.onError(failures::add);
        manager.load("sky", String.class, ignored -> { throw new IllegalStateException("sky"); });
        manager.whenReady(() -> fail(), ignored -> fail());
        assertFalse(manager.update(1, Long.MAX_VALUE));
        manager.unload("sky");
        manager.load("sky", String.class, events::add);
        assertTrue(manager.update());
        assertEquals(List.of("sky"), events);
        assertTrue(failures.isEmpty());
    }

    @Test
    void closingAnOwnerDuringAnAssignmentCannotHideACleanupFailure() {
        var error = new IllegalStateException("cleanup");
        manager.load("sky", String.class, ignored -> {
            manager.unload("sky");
            throw error;
        });
        assertSame(error, assertThrows(IllegalStateException.class, manager::update));
        var batch = scene.createBatch();
        batch.load("thing", String.class, ignored -> {
            scene.dispose();
            throw error;
        });
        batch.whenReady(() -> fail(), ignored -> fail());
        assertSame(error, assertThrows(IllegalStateException.class, manager::update));
        assertTrue(manager.update());
        assertFalse(batch.isLoading());
    }

    @Test
    void callsFromWrongThreadAreRejected() throws InterruptedException {
        var batch = scene.createBatch();
        var error = new AtomicReference<Throwable>();
        Thread worker = new Thread(() -> {
            try {
                assertThrows(FdxException.class, () -> batch.load("x", String.class));
                assertThrows(FdxException.class, () -> batch.whenReady(() -> fail()));
                assertThrows(FdxException.class, () -> manager.whenReady(() -> fail()));
                assertThrows(FdxException.class, () -> scene.get("x", String.class));
            } catch (Throwable problem) {
                error.set(problem);
            }
        });
        worker.start();
        worker.join();
        assertNull(error.get());
    }

}
