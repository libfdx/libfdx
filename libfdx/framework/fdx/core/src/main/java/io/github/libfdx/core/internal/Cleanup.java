package io.github.libfdx.core.internal;

import io.github.libfdx.core.FdxException;

/** Collects failures during one shutdown so independent cleanup steps can still run. */
public final class Cleanup {
    private Throwable first;

    /** Keeps the original failure and attaches distinct later failures to it. */
    public void record(Throwable failure) {
        if (first == null) {
            first = failure;
        } else if (first != failure) {
            first.addSuppressed(failure);
        }
    }

    /** Attempts one cleanup action, recording its failure without interrupting the remaining actions. */
    public void run(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | Error failure) {
            record(failure);
        }
    }

    /** Rethrows the first failure once all cleanup actions have been attempted. */
    public void throwIfFailed() {
        if (first instanceof RuntimeException exception) {
            throw exception;
        }
        if (first instanceof Error error) {
            throw error;
        }
        if (first != null) {
            throw new FdxException("Cleanup failed", first);
        }
    }

}
