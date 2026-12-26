package io.github.libfdx.tests.utils.runner;

import io.github.libfdx.json.JsonValue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/** A single test tab in its own browser context, including cookies and session storage. */
final class ChromePage implements AutoCloseable {
    final String sessionId;
    final List<String> exceptions = new ArrayList<>();
    private final ChromeBrowser browser;
    private final String context;
    private final boolean mobile;
    private String loaded;
    private final List<String> requests = new ArrayList<>();
    private BiConsumer<String, String> consoleError;

    ChromePage(ChromeBrowser browser, String context, String sessionId, boolean mobile) throws Exception {
        this.browser = browser;
        this.context = context;
        this.sessionId = sessionId;
        this.mobile = mobile;
        send("Page.enable", JsonValue.object());
        send("Page.setLifecycleEventsEnabled", JsonValue.object().put("enabled", true));
        send("Runtime.enable", JsonValue.object());
        if (mobile) send("Emulation.setTouchEmulationEnabled", JsonValue.object().put("enabled", true));
        setViewportSize(mobile ? 412 : 1280, mobile ? 775 : 800);
    }

    private JsonValue send(String method, JsonValue params) throws Exception {
        return browser.command(method, params, this);
    }

    void monitorConsole(BiConsumer<String, String> handler) throws Exception {
        consoleError = handler;
        send("Log.enable", JsonValue.object());
    }

    List<String> recordRequests() throws Exception {
        send("Network.enable", JsonValue.object());
        return requests;
    }

    void event(String method, JsonValue params) throws IOException {
        switch (method) {
            case "Network.requestWillBeSent" -> requests.add(params.require("request").requireString("url"));
            case "Page.lifecycleEvent" -> {
                if ("DOMContentLoaded".equals(params.requireString("name"))) loaded = params.requireString("loaderId");
            }
            case "Inspector.targetCrashed", "Inspector.detached" -> throw new IOException(method + ": " + params);
            case "Runtime.exceptionThrown" -> {
                String detail = exceptionText(params.require("exceptionDetails"));
                if (consoleError != null) System.err.println(detail);
                exceptions.add(detail);
            }
            case "Runtime.consoleAPICalled" -> {
                if (consoleError == null) return;
                StringJoiner text = new StringJoiner(" ");
                JsonValue args = params.require("args");
                for (int i = 0; i < args.size(); i++) {
                    JsonValue arg = args.require(i);
                    JsonValue value = arg.get("value");
                    text.add(value == null ? arg.stringValue("description", arg.requireString("type"))
                            : value.isString() ? value.stringValue() : value.toJson());
                }
                log(params.requireString("type"), text.toString(), "");
            }
            case "Log.entryAdded" -> {
                JsonValue entry = params.require("entry");
                log(entry.requireString("level"), entry.requireString("text"), entry.stringValue("url", ""));
            }
        }
    }

    private void log(String level, String text, String url) {
        System.out.println("[browser " + level + "] " + text + (url.isEmpty() ? "" : " at " + url));
        if (level.equals("error") && consoleError != null) consoleError.accept(text, url);
    }

    private static String exceptionText(JsonValue details) {
        JsonValue error = details.get("exception");
        String text = details.requireString("text");
        return error == null ? text : error.stringValue("description", text);
    }

    void setViewportSize(int width, int height) throws Exception {
        send("Emulation.setDeviceMetricsOverride", JsonValue.object().put("width", width).put("height", height)
                .put("mobile", mobile).put("deviceScaleFactor", mobile ? 2.625 : 1));
    }

    void addInitScript(String script) throws Exception {
        send("Page.addScriptToEvaluateOnNewDocument", JsonValue.object().put("source", script));
    }

    void navigate(String url) throws Exception {
        JsonValue result = send("Page.navigate", JsonValue.object().put("url", url));
        if (result.get("errorText") != null) throw new IOException("Cannot open " + url + ": " + result.get("errorText"));
        String loader = result.requireString("loaderId");
        waitUntil(() -> loader.equals(loaded), "DOMContentLoaded for " + url, 30);
    }

    JsonValue evaluate(String expression) throws Exception {
        JsonValue result = send("Runtime.evaluate", JsonValue.object().put("expression", expression)
                .put("awaitPromise", true).put("returnByValue", true));
        if (result.get("exceptionDetails") != null)
            throw new IllegalStateException(exceptionText(result.require("exceptionDetails")));
        JsonValue value = result.require("result").get("value");
        return value == null ? JsonValue.nullValue() : value;
    }

    JsonValue call(String function, JsonValue... arguments) throws Exception {
        StringJoiner args = new StringJoiner(",");
        for (JsonValue argument : arguments) args.add(argument.toJson());
        return evaluate("(" + function + ")(" + args + ")");
    }

    void waitForFunction(String function, JsonValue... arguments) throws Exception {
        waitUntil(() -> call(function, arguments).booleanValue(false), function, 30);
    }

    void waitUntil(Callable<Boolean> condition, String description, long timeoutSeconds) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (!condition.call()) {
            if (System.nanoTime() > deadline) throw new IOException("Timed out waiting for " + description);
            browser.receive(this, TimeUnit.MILLISECONDS.toNanos(25));
        }
    }

    void move(double x, double y) throws Exception {
        mouseEvent("mouseMoved", x, y);
    }

    private void mouseEvent(String type, double x, double y) throws Exception {
        JsonValue params = JsonValue.object().put("type", type).put("x", x).put("y", y);
        if (!type.equals("mouseMoved")) params.put("button", "left").put("clickCount", 1);
        send("Input.dispatchMouseEvent", params);
    }

    void tap(double x, double y) throws Exception {
        JsonValue points = JsonValue.array().add(JsonValue.object().put("x", x).put("y", y));
        send("Input.dispatchTouchEvent", JsonValue.object().put("type", "touchStart").put("touchPoints", points));
        send("Input.dispatchTouchEvent", JsonValue.object().put("type", "touchEnd").put("touchPoints", JsonValue.array()));
    }

    private JsonValue bounds(String selector) throws Exception {
        return call("s => document.querySelector(s).getBoundingClientRect().toJSON()", JsonValue.value(selector));
    }

    void activate(String selector) throws Exception {
        JsonValue rect = bounds(selector);
        double x = rect.require("x").doubleValue() + rect.require("width").doubleValue() / 2;
        double y = rect.require("y").doubleValue() + rect.require("height").doubleValue() / 2;
        if (mobile) {
            tap(x, y);
        } else {
            move(x, y);
            mouseEvent("mousePressed", x, y);
            mouseEvent("mouseReleased", x, y);
        }
    }

    void screenshot(Path output, String selector) throws Exception {
        JsonValue params = JsonValue.object().put("format", "png");
        if (selector != null) params.put("clip", bounds(selector).put("scale", 1));
        String data = send("Page.captureScreenshot", params).requireString("data");
        Files.write(output, Base64.getDecoder().decode(data));
    }

    @Override
    public void close() throws Exception {
        browser.command("Target.disposeBrowserContext", JsonValue.object().put("browserContextId", context), null);
    }

}
