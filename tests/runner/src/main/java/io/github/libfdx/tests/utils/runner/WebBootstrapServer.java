package io.github.libfdx.tests.utils.runner;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Serves the generated app under a nested path with one scenario's download failures or delays. */
final class WebBootstrapServer implements AutoCloseable {
    private static final String PREFIX = "/nested/game/";
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Path root;
    private final String scenario;
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch held = new CountDownLatch(1);

    WebBootstrapServer(Path root, String scenario) throws IOException {
        this.root = root;
        this.scenario = scenario;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(executor);
        server.createContext(PREFIX, this::serve);
        server.createContext("/favicon.ico", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(204, -1);
            }
        });
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + PREFIX;
    }

    void awaitDownload() throws InterruptedException {
        if (!held.await(30, TimeUnit.SECONDS)) throw new AssertionError("No pending download for " + scenario);
    }

    void releaseDownload() {
        release.countDown();
    }

    private void serve(HttpExchange exchange) throws IOException {
        try (exchange) {
            String relative = exchange.getRequestURI().getPath().substring(PREFIX.length());
            Path file = root.resolve(relative.isEmpty() ? "index.html" : relative).normalize();
            boolean script = relative.equals("scripts/fdx.js");
            boolean wasm = relative.equals("scripts/fdx.wasm");
            if (!file.startsWith(root) || !Files.isRegularFile(file)
                    || (script && scenario.equals("missing-script"))
                    || (wasm && scenario.equals("missing-wasm"))
                    || (relative.equals("app.wasm-runtime.js") && scenario.equals("missing-app"))) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            if ((script && scenario.equals("delayed-script"))
                    || (wasm && (scenario.equals("delayed-wasm") || scenario.equals("dispose")))) {
                held.countDown();
                try {
                    if (!release.await(45, TimeUnit.SECONDS)) throw new IOException("Download was never released");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            String mime = relative.isEmpty() ? "text/html"
                    : relative.endsWith(".wasm") ? "application/wasm"
                    : relative.endsWith(".js") ? "application/javascript" : Files.probeContentType(file);
            exchange.getResponseHeaders().set("Content-Type", mime == null ? "application/octet-stream" : mime);
            if (script) {
                String source = scenario.equals("invalid-script") ? "/* no FdxModule */" : Files.readString(file) + """
                        \nvar originalFdxModule=FdxModule;
                        FdxModule=function(options){window.nativeStarts++;return originalFdxModule(options).then(function(module){
                            window.nativeReady=true;return module;
                        });};
                        """;
                respond(exchange, source);
            } else if ((wasm && scenario.equals("invalid-wasm"))
                    || (relative.equals("app.wasm") && scenario.equals("invalid-app"))) {
                respond(exchange, "invalid wasm");
            } else {
                exchange.sendResponseHeaders(200, Files.size(file));
                Files.copy(file, exchange.getResponseBody());
            }
        }
    }

    private static void respond(HttpExchange exchange, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    @Override
    public void close() {
        releaseDownload();
        server.stop(0);
        executor.close();
    }

}
