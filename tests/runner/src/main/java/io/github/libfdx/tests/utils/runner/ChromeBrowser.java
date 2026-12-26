package io.github.libfdx.tests.utils.runner;

import io.github.libfdx.json.JsonReader;
import io.github.libfdx.json.JsonValue;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Owns a local browser and issues one DevTools command at a time on the runner thread. */
final class ChromeBrowser implements AutoCloseable, WebSocket.Listener {
    private final Path profile;
    private final Process process;
    private final HttpClient client;
    private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    private final StringBuilder fragments = new StringBuilder();
    private final JsonReader reader = new JsonReader();
    private WebSocket socket;
    private Throwable disconnect;
    private int nextId;

    ChromeBrowser(boolean headless, List<String> flags) throws Exception {
        List<String> command = new ArrayList<>(List.of(executable(), "--remote-debugging-port=0",
                "--remote-debugging-address=127.0.0.1", "--no-first-run", "--no-default-browser-check",
                "--disable-background-networking", "--disable-extensions", "--disable-background-timer-throttling",
                "--disable-renderer-backgrounding", "--disable-backgrounding-occluded-windows"));
        if (headless) command.add("--headless=new");
        command.addAll(flags);
        profile = Files.createTempDirectory("libfdx-chrome-");
        client = HttpClient.newHttpClient();
        command.add("--user-data-dir=" + profile);
        command.add("about:blank");
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
            URI endpoint = waitForEndpoint();
            socket = client.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10))
                    .buildAsync(endpoint, this).get(10, TimeUnit.SECONDS);
            System.out.println("Browser " + command("Browser.getVersion", JsonValue.object(), null).requireString("product"));
        } catch (Exception e) {
            try {
                close();
            } catch (Exception cleanup) {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
    }

    private static String executable() {
        String override = System.getProperty("libfdx.test.autoWebExecutable", "");
        if (!override.isBlank()) return override;
        String channel = System.getProperty("libfdx.test.autoWebChannel", "");
        List<Path> candidates = new ArrayList<>();
        if (channel.isBlank() || channel.equals("chrome")) {
            addWindowsInstalls(candidates, "Google/Chrome");
            candidates.add(Path.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"));
            addFromPath(candidates, "google-chrome", "google-chrome-stable", "chrome.exe");
        }
        if (channel.isBlank() || channel.equals("chromium")) {
            addWindowsInstalls(candidates, "Chromium");
            candidates.add(Path.of("/Applications/Chromium.app/Contents/MacOS/Chromium"));
            addFromPath(candidates, "chromium", "chromium-browser", "chromium.exe");
        }
        return candidates.stream().filter(Files::isRegularFile).filter(Files::isExecutable).findFirst()
                .orElseThrow(() -> new IllegalStateException("No installed Chrome or Chromium for channel '" + channel
                        + "'. Set libfdx.test.autoWebExecutable to the browser path.")).toString();
    }

    private static void addWindowsInstalls(List<Path> candidates, String product) {
        for (String variable : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
            String base = System.getenv(variable);
            if (base != null) candidates.add(Path.of(base, product, "Application/chrome.exe"));
        }
    }

    private static void addFromPath(List<Path> candidates, String... names) {
        for (String directory : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            if (File.separatorChar == '\\') directory = directory.replace("\"", "");
            if (directory.isBlank()) continue;
            for (String name : names) candidates.add(Path.of(directory, name));
        }
    }

    private URI waitForEndpoint() throws Exception {
        Path portFile = profile.resolve("DevToolsActivePort");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) throw new IOException("Chrome exited during launch with code " + process.exitValue());
            if (Files.isRegularFile(portFile)) {
                List<String> lines = Files.readAllLines(portFile);
                if (lines.size() >= 2 && lines.get(1).startsWith("/devtools/browser/"))
                    return URI.create("ws://127.0.0.1:" + Integer.parseInt(lines.getFirst()) + lines.get(1));
            }
            Thread.sleep(25);
        }
        throw new IOException("Chrome did not create " + portFile);
    }

    ChromePage openPage(boolean mobile) throws Exception {
        String context = command("Target.createBrowserContext", JsonValue.object().put("disposeOnDetach", true), null)
                .requireString("browserContextId");
        String id = command("Target.createTarget", JsonValue.object().put("url", "about:blank")
                .put("browserContextId", context), null).requireString("targetId");
        String session = command("Target.attachToTarget", JsonValue.object().put("targetId", id)
                .put("flatten", true), null).requireString("sessionId");
        return new ChromePage(this, context, session, mobile);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        fragments.append(data);
        if (last) {
            messages.add(fragments.toString());
            fragments.setLength(0);
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        disconnect = error;
        messages.add("");
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int status, String reason) {
        onError(webSocket, new IOException("Browser disconnected (" + status + ") " + reason));
        return null;
    }

    JsonValue command(String method, JsonValue params, ChromePage page) throws Exception {
        JsonValue request = JsonValue.object().put("id", ++nextId).put("method", method).put("params", params);
        if (page != null) request.put("sessionId", page.sessionId);
        socket.sendText(request.toJson(), true).get(10, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        long remaining;
        while ((remaining = deadline - System.nanoTime()) > 0) {
            JsonValue message = receive(page, remaining);
            if (message == null) break;
            if (message.intValue("id", -1) == nextId) {
                if (message.get("error") != null) throw new IOException(method + " failed: " + message.get("error"));
                return message.require("result");
            }
        }
        throw new IOException("Timed out waiting for " + method);
    }

    // Dispatch events on the same thread that evaluates assertions, including between commands.
    JsonValue receive(ChromePage page, long timeoutNanos) throws IOException, InterruptedException {
        String text = messages.poll(timeoutNanos, TimeUnit.NANOSECONDS);
        if (text == null) return null;
        if (text.isEmpty()) throw new IOException("Browser connection lost", disconnect);
        JsonValue message = reader.parse(text);
        if (page != null && message.get("method") != null && page.sessionId.equals(message.stringValue("sessionId", null)))
            page.event(message.requireString("method"), message.require("params"));
        return message;
    }

    @Override
    public void close() throws Exception {
        if (socket != null) {
            if (!socket.isOutputClosed()) {
                socket.sendText(JsonValue.object().put("id", ++nextId).put("method", "Browser.close").toJson(), true)
                        .orTimeout(2, TimeUnit.SECONDS).exceptionally(error -> null).join();
            }
            socket.abort();
        }
        client.shutdownNow();
        if (process != null && !process.waitFor(5, TimeUnit.SECONDS)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
        }
        try (var files = Files.walk(profile)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        }
    }

}
