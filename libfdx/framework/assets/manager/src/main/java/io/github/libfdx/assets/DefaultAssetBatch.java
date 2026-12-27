package io.github.libfdx.assets;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.core.FdxException;

import java.util.Objects;
import java.util.function.Consumer;

/** Tracks completion separately from the leases. Retained terminal batches keep only counters and flags. */
final class DefaultAssetBatch implements AssetBatch {
    interface Member {
        void detach();

    }

    interface Owner extends AssetScope {
        void checkOpen();

        <T> AssetLease<T> add(AssetDescriptor<T> descriptor, Consumer<? super T> assignment, DefaultAssetBatch batch);

        void schedule(DefaultAssetBatch notification);

        void report(Throwable error);

    }

    private Owner owner;
    private Array<Member> members = new Array<>(0);
    private int total;
    private int settled;
    private boolean queued;
    private boolean ready;
    private Throwable error;
    private Runnable success;
    private Consumer<? super Throwable> failure;

    DefaultAssetBatch(Owner owner) {
        this.owner = owner;
    }

    @Override
    public <T> AssetLease<T> load(String path, Class<T> type, Consumer<? super T> assignment) {
        return add(AssetDescriptor.of(path, type), Objects.requireNonNull(assignment, "assignment"));
    }

    @Override
    public <T> AssetLease<T> load(AssetDescriptor<T> descriptor) {
        return add(descriptor, null);
    }

    private <T> AssetLease<T> add(AssetDescriptor<T> descriptor, Consumer<? super T> assignment) {
        checkCollecting();
        return owner.add(descriptor, assignment, this);
    }

    private void checkCollecting() {
        if (owner == null || success != null) {
            throw new FdxException("Asset batch is closed. Create another batch for new requests.");
        }
        owner.checkOpen();
    }

    /** Called after descriptor validation and before a loader can reenter the manager. */
    void added(Member member) {
        members.add(member);
        total++;
    }

    @Override
    public void whenReady(Runnable success, Consumer<? super Throwable> failure) {
        checkCollecting();
        this.success = Objects.requireNonNull(success, "success");
        this.failure = failure;
        scheduleIfSettled();
    }

    @Override
    public float progress() {
        return total == 0 ? 1f : (float) settled / total;
    }

    @Override
    public boolean isLoading() {
        return owner != null;
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    boolean acceptsResults() {
        return isLoading() && error == null;
    }

    void settled(Throwable cause) {
        if (acceptsResults()) {
            settled++;
            error = cause;
            scheduleIfSettled();
        }
    }

    void released(String key) {
        if (owner != null && error == null) {
            error = new FdxException("Asset batch member released before delivery: " + key);
            scheduleIfSettled();
        }
    }

    private void scheduleIfSettled() {
        if (!queued && success != null && (error != null || settled == total)) {
            queued = true;
            owner.schedule(this);
        }
    }

    void deliver() {
        if (!isLoading()) {
            clear();
            return;
        }
        Owner scope = owner;
        Runnable onReady = success;
        Consumer<? super Throwable> onError = failure;
        Throwable cause = error;
        ready = cause == null;
        clear();
        if (ready) {
            onReady.run();
        } else if (onError != null) {
            onError.accept(cause);
        } else {
            scope.report(cause);
        }
    }

    void clear() {
        if (members != null) {
            for (int i = 0; i < members.size(); i++) {
                members.get(i).detach();
            }
            members = null;
        }
        owner = null;
        success = null;
        failure = null;
        error = null;
    }

}
