package io.github.libfdx.samples.cedarinlet.web;

import io.github.libfdx.samples.cedarinlet.world.OpeningBudget;
import org.teavm.interop.Async;
import org.teavm.interop.AsyncCallback;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.platform.Platform;

/** Suspend only the builder. Animation frames and asset callbacks keep their application thread. */
final class WebOpeningScheduler implements OpeningBudget.Scheduler {
    @Override
    public void start(Runnable task) {
        Platform.startThread(task::run);
    }

    @Override
    public void yieldControl() {
        nextTask();
    }

    @Async
    private static native void nextTask();

    private static void nextTask(AsyncCallback<Void> callback) {
        schedule(() -> callback.complete(null));
    }

    @JSFunctor
    private interface Resume extends JSObject {
        void run();

    }

    // Normal tasks let paint and image transfers run between slices. Boosted scheduler.yield
    // continuations can starve those callbacks, while chained timers incur a delay per slice.
    @JSBody(params = "resume", script = """
            var channel = new MessageChannel();
            channel.port1.onmessage = function() {
                channel.port1.close();
                channel.port2.close();
                resume();
            };
            channel.port2.postMessage(0);
            """)
    private static native void schedule(Resume resume);

}
