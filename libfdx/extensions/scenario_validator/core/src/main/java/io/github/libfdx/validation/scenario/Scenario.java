package io.github.libfdx.validation.scenario;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.validation.scenario.action.ScenarioAction;
import io.github.libfdx.validation.scenario.assertion.ScenarioAssertion;
import io.github.libfdx.validation.scenario.capture.ScenarioCapture;
import io.github.libfdx.validation.scenario.capture.ScenarioCapturePolicy;
import io.github.libfdx.validation.scenario.wait.ScenarioWait;

/**
 * Represents a scenario.
 *
 * @author xpenatan
 */
public final class Scenario {
    private final String name;
    private final Array<Step> steps = new Array<Step>();
    private ScenarioSetup<?> setup;
    private ScenarioContent<Object> content;
    private boolean visualBaselineRequired;

    private Scenario(String name) {
        if (name == null || name.length() == 0) {
            throw new IllegalArgumentException("Scenario name cannot be empty.");
        }
        this.name = name;
    }

    /**
     * Creates a scenario.
     *
     * @param name the name
     * @return a new scenario
     */
    public static Scenario named(String name) {
        return new Scenario(name);
    }

    /**
     * Returns the name.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * Sets the up.
     *
     * @param <T> the value type
     * @param setup the setup
     * @return this scenario for chaining
     */
    public <T> Scenario setup(ScenarioSetup<T> setup) {
        this.setup = setup;
        return this;
    }

    /**
     * Sets the content and returns this scenario.
     *
     * @param <T> the value type
     * @param content the content
     * @return this scenario for chaining
     */
    @SuppressWarnings("unchecked")
    public <T> Scenario content(ScenarioContent<? super T> content) {
        this.content = (ScenarioContent<Object>) content;
        return this;
    }

    /**
     * Sets the action and returns this scenario.
     *
     * @param action the action
     * @return this scenario for chaining
     */
    public Scenario action(ScenarioAction action) {
        if (action == null) {
            throw new IllegalArgumentException("Scenario action cannot be null.");
        }
        steps.add(new ActionStep(action));
        return this;
    }

    /**
     * Sets the wait for and returns this scenario.
     *
     * @param wait the wait
     * @return this scenario for chaining
     */
    public Scenario waitFor(ScenarioWait wait) {
        if (wait == null) {
            throw new IllegalArgumentException("Scenario wait cannot be null.");
        }
        steps.add(new WaitStep(wait));
        return this;
    }

    /**
     * Sets the expect and returns this scenario.
     *
     * @param assertion the assertion
     * @return this scenario for chaining
     */
    public Scenario expect(ScenarioAssertion assertion) {
        if (assertion == null) {
            throw new IllegalArgumentException("Scenario assertion cannot be null.");
        }
        steps.add(new AssertionStep(assertion));
        return this;
    }

    /**
     * Sets the capture and returns this scenario.
     *
     * @param name the name
     * @return this scenario for chaining
     */
    public Scenario capture(String name) {
        steps.add(new CallbackStep("capture(" + name + ")", context -> context.requestCapture(name)));
        return this;
    }

    /**
     * Sets the custom and returns this scenario.
     *
     * @param name the name
     * @param callback the callback to invoke
     * @return this scenario for chaining
     */
    public Scenario custom(String name, ScenarioCallback callback) {
        if (callback == null) {
            throw new IllegalArgumentException("Scenario callback cannot be null.");
        }
        steps.add(new CallbackStep(name, callback));
        return this;
    }

    /**
     * Returns the visual baseline required.
     *
     * @return this scenario for chaining
     */
    public Scenario visualBaselineRequired() {
        this.visualBaselineRequired = true;
        return this;
    }

    /**
     * Returns the requires visual baseline.
     *
     * @return true if requires visual baseline succeeds or is active; false otherwise
     */
    public boolean requiresVisualBaseline() {
        return visualBaselineRequired;
    }

    /**
     * Returns the operation names.
     *
     * @return the operation names
     */
    public ArrayView<String> operationNames() {
        Array<String> names = new Array<String>(steps.size());
        for (int i = 0; i < steps.size(); i++) {
            names.add(steps.get(i).name());
        }
        return names.view();
    }

    ScenarioResult run(ScenarioHost host, ScenarioValidationConfig config) {
        ScenarioValidationConfig effectiveConfig = config != null ? config : ScenarioValidationConfig.defaults();
        ScenarioContext context = new ScenarioContext(host, this, effectiveConfig);
        Object setupInstance = null;
        try {
            if (setup != null) {
                setupInstance = setup.create();
            }
        } catch (RuntimeException ex) {
            return failed(host, context, "setup", -1, ex);
        }
        try {
            if (content != null) {
                content.build(setupInstance);
            }
        } catch (RuntimeException ex) {
            return failed(host, context, "content", -1, ex);
        }
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            try {
                step.run(context);
            } catch (RuntimeException ex) {
                return failed(host, context, step.name(), i, ex);
            }
        }
        if (effectiveConfig.capturePolicy() == ScenarioCapturePolicy.ALL) {
            try {
                host.requestAutomaticCapture(name, context);
            } catch (RuntimeException ex) {
                return failed(host, context, "capturePolicy(ALL)", steps.size(), ex, false);
            }
        }
        if (visualBaselineRequired && effectiveConfig.mode() != ScenarioValidationMode.BEHAVIOR) {
            ArrayView<ScenarioCapture> captures = host.captures();
            if (captures.isEmpty()) {
                return failed(host, context, "visualBaselineRequired", steps.size(),
                        new ScenarioFailure("Scenario requires a visual baseline but produced no capture."));
            }
            for (int i = 0; i < captures.size(); i++) {
                ScenarioCapture capture = captures.get(i);
                if (!Boolean.TRUE.equals(capture.baselineMatched())) {
                    return failed(host, context, "visualBaselineRequired", steps.size(),
                            new ScenarioFailure("Scenario capture did not match a required baseline: " + capture.name()
                                    + ", path=" + capture.path()
                                    + ", baseline=" + capture.baselinePath()
                                    + ", message=" + capture.comparisonMessage()));
                }
            }
        }
        return ScenarioResult.passed(name, host.frame(), host.elapsedMillis(), operationNames(),
                recentEvents(host, effectiveConfig), host.captures(), visualBaselineRequired);
    }

    private ScenarioResult failed(ScenarioHost host, ScenarioContext context, String operationName, int operationIndex,
            RuntimeException ex) {
        return failed(host, context, operationName, operationIndex, ex, true);
    }

    private ScenarioResult failed(ScenarioHost host, ScenarioContext context, String operationName, int operationIndex,
            RuntimeException ex, boolean captureFailure) {
        String message = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getName();
        ScenarioCapturePolicy policy = context.validationConfig().capturePolicy();
        if (captureFailure && (policy == ScenarioCapturePolicy.ALL || policy == ScenarioCapturePolicy.FAILED)) {
            try {
                host.requestAutomaticCapture(name, context);
            } catch (RuntimeException captureError) {
                String captureMessage = captureError.getMessage() != null
                        ? captureError.getMessage()
                        : captureError.getClass().getName();
                message += "; failure capture failed: " + captureMessage;
            }
        }
        return ScenarioResult.failed(name, operationName, operationIndex, message, host.frame(), host.elapsedMillis(),
                operationNames(), recentEvents(host, context.validationConfig()), host.captures(), visualBaselineRequired);
    }

    private ArrayView<String> recentEvents(ScenarioHost host, ScenarioValidationConfig config) {
        return config.eventsEnabled() ? host.events().recent() : Array.<String>emptyView();
    }

    /**
     * Defines the contract for step implementations.
     *
     * @author xpenatan
     */
    private interface Step {
        /**
         * Returns the name.
         *
         * @return the name
         */
        String name();

        /**
         * Runs the run step.
         *
         * @param context the context
         */
        void run(ScenarioContext context);
    }

    /**
     * Represents an action step.
     *
     * @author xpenatan
     */
    private static final class ActionStep implements Step {
        private final ScenarioAction action;

        ActionStep(ScenarioAction action) {
            this.action = action;
        }

        /**
         * Returns the name.
         *
         * @return the name
         */
        @Override
        public String name() {
            return action.name();
        }

        /**
         * Runs the run step.
         *
         * @param context the context
         */
        @Override
        public void run(ScenarioContext context) {
            action.perform(context);
        }
    }

    /**
     * Represents an assertion step.
     *
     * @author xpenatan
     */
    private static final class AssertionStep implements Step {
        private final ScenarioAssertion assertion;

        AssertionStep(ScenarioAssertion assertion) {
            this.assertion = assertion;
        }

        /**
         * Returns the name.
         *
         * @return the name
         */
        @Override
        public String name() {
            return assertion.name();
        }

        /**
         * Runs the run step.
         *
         * @param context the context
         */
        @Override
        public void run(ScenarioContext context) {
            assertion.verify(context);
        }
    }

    /**
     * Represents a wait step.
     *
     * @author xpenatan
     */
    private static final class WaitStep implements Step {
        private final ScenarioWait wait;

        WaitStep(ScenarioWait wait) {
            this.wait = wait;
        }

        /**
         * Returns the name.
         *
         * @return the name
         */
        @Override
        public String name() {
            return wait.name();
        }

        /**
         * Runs the run step.
         *
         * @param context the context
         */
        @Override
        public void run(ScenarioContext context) {
            long startMillis = context.elapsedMillis();
            int startFrame = context.frame();
            if (wait.complete(context, startMillis, startFrame)) {
                return;
            }
            while (canAdvance(context, startMillis, startFrame)) {
                context.host().advanceFrame(context);
                if (wait.complete(context, startMillis, startFrame)) {
                    return;
                }
            }
            String eventSummary = context.validationConfig().eventsEnabled()
                    ? ", recentEvents=" + context.events().recent()
                    : "";
            context.fail("Wait timed out: " + wait.name() + ", lastObserved=" + wait.lastObservedValue()
                    + eventSummary);
        }

        private boolean canAdvance(ScenarioContext context, long startMillis, int startFrame) {
            int timeoutFrames = wait.timeoutFrames();
            long timeoutMillis = wait.timeoutMillis();
            if (timeoutFrames <= 0 && timeoutMillis <= 0L) {
                timeoutMillis = context.validationConfig().timeoutMillis();
            }
            if (timeoutFrames <= 0 && timeoutMillis <= 0L) {
                return false;
            }
            if (timeoutFrames > 0 && context.frame() - startFrame >= timeoutFrames) {
                return false;
            }
            if (timeoutMillis > 0L && context.elapsedMillis() - startMillis >= timeoutMillis) {
                return false;
            }
            return true;
        }
    }

    /**
     * Represents a callback step.
     *
     * @author xpenatan
     */
    private static final class CallbackStep implements Step {
        private final String name;
        private final ScenarioCallback callback;

        CallbackStep(String name, ScenarioCallback callback) {
            this.name = name != null && name.length() > 0 ? name : "custom";
            this.callback = callback;
        }

        /**
         * Returns the name.
         *
         * @return the name
         */
        @Override
        public String name() {
            return name;
        }

        /**
         * Runs the run step.
         *
         * @param context the context
         */
        @Override
        public void run(ScenarioContext context) {
            callback.run(context);
        }
    }
}
