package io.github.libfdx.backend.web.project;

import io.github.libfdx.backend.web.TeaVMAssetProperties;
import io.github.libfdx.backend.web.WebApp;
import io.github.libfdx.backend.web.WebAppWriter;
import io.github.libfdx.backend.web.WebAsset;
import io.github.libfdx.backend.web.WebAssets;
import io.github.libfdx.tools.font.BitmapFontGenerator;
import io.github.libfdx.tools.font.BitmapFontSpec;
import org.teavm.backend.javascript.JSModuleType;
import org.teavm.diagnostics.ProblemSeverity;
import org.teavm.tooling.EmptyTeaVMToolLog;
import org.teavm.tooling.TeaVMSourceFilePolicy;
import org.teavm.tooling.TeaVMTargetType;
import org.teavm.tooling.TeaVMToolLog;
import org.teavm.tooling.builder.BuildException;
import org.teavm.tooling.builder.BuildResult;
import org.teavm.tooling.builder.BuildStrategy;
import org.teavm.tooling.builder.InProcessBuildStrategy;
import org.teavm.tooling.builder.RenderedProblem;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds web instances and related output.
 *
 * @author xpenatan
 */
public final class WebBuilder {
    private final ArrayList<Path> classpath = new ArrayList<>();
    private final ArrayList<Path> runtimeClasspath = new ArrayList<>();
    private final ArrayList<Path> assets = new ArrayList<>();
    private final ArrayList<BitmapFontSpec> bitmapFonts = new ArrayList<>();
    private final LinkedHashMap<String, String> properties = new LinkedHashMap<>();
    private Path webappDirectory;
    private Path cacheDirectory;
    private String mainClass;
    private String targetFileName = WebApp.DEFAULT_TARGET_FILE_NAME;
    private String entryPointName = "main";
    private String title = "libfdx";
    private String canvasId = "libfdx-canvas";
    private int width = 640;
    private int height = 480;
    private String mainClassArgs = "";
    private TeaVMOptimization optimization = TeaVMOptimization.BALANCED;
    private boolean obfuscated = true;
    private boolean strict;
    private boolean asyncEnabled = true;
    private boolean debugInformation;
    private boolean sourceMaps;
    private boolean sourceFilesCopied;
    private boolean fastDependencyAnalysis;
    private boolean incremental;
    private boolean wasmRuntimeModular;
    private TeaVMToolLog log;

    private WebBuilder() {
    }

    /** Creates a builder for a browser application. */
    public static WebBuilder create() {
        return new WebBuilder();
    }

    /**
     * Sets the classpath and returns this web builder.
     *
     * @param entry the entry
     * @return this web builder for chaining
     */
    public WebBuilder classpath(Path entry) {
        classpath.add(Objects.requireNonNull(entry, "entry"));
        return this;
    }

    /**
     * Sets the classpath and returns this web builder.
     *
     * @param entries the entries
     * @return this web builder for chaining
     */
    public WebBuilder classpath(Collection<Path> entries) {
        classpath.addAll(Objects.requireNonNull(entries, "entries"));
        return this;
    }

    /**
     * Returns the classpath from current jvm.
     *
     * @return this web builder for chaining
     */
    public WebBuilder classpathFromCurrentJvm() {
        String classPath = System.getProperty("java.class.path", "");
        if (!classPath.isBlank()) {
            for (String entry : classPath.split(java.io.File.pathSeparator)) {
                if (!entry.isBlank()) {
                    classpath.add(Path.of(entry));
                }
            }
        }
        return this;
    }

    /**
     * Sets the runtime classpath and returns this web builder.
     *
     * @param entry the entry
     * @return this web builder for chaining
     */
    public WebBuilder runtimeClasspath(Path entry) {
        runtimeClasspath.add(Objects.requireNonNull(entry, "entry"));
        return this;
    }

    /**
     * Sets the runtime classpath and returns this web builder.
     *
     * @param entries the entries
     * @return this web builder for chaining
     */
    public WebBuilder runtimeClasspath(Collection<Path> entries) {
        runtimeClasspath.addAll(Objects.requireNonNull(entries, "entries"));
        return this;
    }

    /**
     * Sets the asset and returns this web builder.
     *
     * @param asset the asset
     * @return this web builder for chaining
     */
    public WebBuilder asset(Path asset) {
        assets.add(Objects.requireNonNull(asset, "asset"));
        return this;
    }

    /**
     * Sets the assets and returns this web builder.
     *
     * @param assets the assets
     * @return this web builder for chaining
     */
    public WebBuilder assets(Collection<Path> assets) {
        this.assets.addAll(Objects.requireNonNull(assets, "assets"));
        return this;
    }

    /**
     * Sets the bitmap font and returns this web builder.
     *
     * @param bitmapFont the bitmap font
     * @return this web builder for chaining
     */
    public WebBuilder bitmapFont(BitmapFontSpec bitmapFont) {
        bitmapFonts.add(Objects.requireNonNull(bitmapFont, "bitmapFont"));
        return this;
    }

    /**
     * Sets the bitmap fonts and returns this web builder.
     *
     * @param bitmapFonts the bitmap fonts
     * @return this web builder for chaining
     */
    public WebBuilder bitmapFonts(Collection<BitmapFontSpec> bitmapFonts) {
        this.bitmapFonts.addAll(Objects.requireNonNull(bitmapFonts, "bitmapFonts"));
        return this;
    }

    /**
     * Sets the bitmap font and returns this web builder.
     *
     * @param sourceFile the source file
     * @param name the name
     * @param size the size
     * @return this web builder for chaining
     */
    public WebBuilder bitmapFont(Path sourceFile, String name, int size) {
        return bitmapFont(sourceFile, name, size, BitmapFontSpec.DEFAULT_ASSET_PATH);
    }

    /**
     * Sets the bitmap font and returns this web builder.
     *
     * @param sourceFile the source file
     * @param name the name
     * @param size the size
     * @param assetPath the asset path
     * @return this web builder for chaining
     */
    public WebBuilder bitmapFont(Path sourceFile, String name, int size, String assetPath) {
        return bitmapFont(BitmapFontSpec.builder()
                .sourceFile(sourceFile)
                .name(name)
                .size(size)
                .assetPath(assetPath)
                .build());
    }

    /**
     * Sets the webapp directory and returns this web builder.
     *
     * @param webappDirectory the webapp directory
     * @return this web builder for chaining
     */
    public WebBuilder webappDirectory(Path webappDirectory) {
        this.webappDirectory = webappDirectory;
        return this;
    }

    /**
     * Sets the cache directory and returns this web builder.
     *
     * @param cacheDirectory the cache directory
     * @return this web builder for chaining
     */
    public WebBuilder cacheDirectory(Path cacheDirectory) {
        this.cacheDirectory = cacheDirectory;
        return this;
    }

    /**
     * Sets the main class and returns this web builder.
     *
     * @param mainClass the main class
     * @return this web builder for chaining
     */
    public WebBuilder mainClass(String mainClass) {
        this.mainClass = Objects.requireNonNull(mainClass, "mainClass");
        return this;
    }

    /**
     * Sets the target file name and returns this web builder.
     *
     * @param targetFileName the target file name
     * @return this web builder for chaining
     */
    public WebBuilder targetFileName(String targetFileName) {
        this.targetFileName = Objects.requireNonNull(targetFileName, "targetFileName");
        return this;
    }

    /**
     * Sets the entry point name and returns this web builder.
     *
     * @param entryPointName the entry point name
     * @return this web builder for chaining
     */
    public WebBuilder entryPointName(String entryPointName) {
        this.entryPointName = Objects.requireNonNull(entryPointName, "entryPointName");
        return this;
    }

    /**
     * Sets the title and returns this web builder.
     *
     * @param title the title
     * @return this web builder for chaining
     */
    public WebBuilder title(String title) {
        this.title = Objects.requireNonNull(title, "title");
        return this;
    }

    /**
     * Returns whether this instance can vas ID.
     *
     * @param canvasId the canvas ID
     * @return this web builder for chaining
     */
    public WebBuilder canvasId(String canvasId) {
        this.canvasId = Objects.requireNonNull(canvasId, "canvasId");
        return this;
    }

    /**
     * Sets the size and returns this web builder.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     * @return this web builder for chaining
     */
    public WebBuilder size(int width, int height) {
        this.width = width;
        this.height = height;
        return this;
    }

    /**
     * Returns the fill window.
     *
     * @return this web builder for chaining
     */
    public WebBuilder fillWindow() {
        this.width = 0;
        this.height = 0;
        return this;
    }

    /**
     * Sets the main class args and returns this web builder.
     *
     * @param args the args
     * @return this web builder for chaining
     */
    public WebBuilder mainClassArgs(String... args) {
        Objects.requireNonNull(args, "args");
        this.mainClassArgs = java.util.Arrays.stream(args)
                .map(value -> "\"" + WebAppWriter.js(value) + "\"")
                .collect(Collectors.joining(", "));
        return this;
    }

    /**
     * Sets the raw main class args and returns this web builder.
     *
     * @param mainClassArgs the main class args
     * @return this web builder for chaining
     */
    public WebBuilder rawMainClassArgs(String mainClassArgs) {
        this.mainClassArgs = Objects.requireNonNull(mainClassArgs, "mainClassArgs");
        return this;
    }

    /**
     * Sets the optimization and returns this web builder.
     *
     * @param optimization the optimization
     * @return this web builder for chaining
     */
    public WebBuilder optimization(TeaVMOptimization optimization) {
        this.optimization = Objects.requireNonNull(optimization, "optimization");
        return this;
    }

    /**
     * Sets the obfuscated and returns this web builder.
     *
     * @param obfuscated the obfuscated
     * @return this web builder for chaining
     */
    public WebBuilder obfuscated(boolean obfuscated) {
        this.obfuscated = obfuscated;
        return this;
    }

    /**
     * Sets the strict and returns this web builder.
     *
     * @param strict the strict
     * @return this web builder for chaining
     */
    public WebBuilder strict(boolean strict) {
        this.strict = strict;
        return this;
    }

    /**
     * Enables TeaVM suspension for operations such as WebGPU readback. Enabled by default.
     *
     * @param asyncEnabled whether the compiled application can suspend
     * @return this web builder for chaining
     */
    public WebBuilder asyncEnabled(boolean asyncEnabled) {
        this.asyncEnabled = asyncEnabled;
        return this;
    }

    /**
     * Sets the debug information and returns this web builder.
     *
     * @param debugInformation the debug information
     * @return this web builder for chaining
     */
    public WebBuilder debugInformation(boolean debugInformation) {
        this.debugInformation = debugInformation;
        return this;
    }

    /**
     * Sets the source maps and returns this web builder.
     *
     * @param sourceMaps the source maps
     * @return this web builder for chaining
     */
    public WebBuilder sourceMaps(boolean sourceMaps) {
        this.sourceMaps = sourceMaps;
        return this;
    }

    /**
     * Sets the source files copied and returns this web builder.
     *
     * @param sourceFilesCopied the source files copied
     * @return this web builder for chaining
     */
    public WebBuilder sourceFilesCopied(boolean sourceFilesCopied) {
        this.sourceFilesCopied = sourceFilesCopied;
        return this;
    }

    /**
     * Sets the fast dependency analysis and returns this web builder.
     *
     * @param fastDependencyAnalysis the fast dependency analysis
     * @return this web builder for chaining
     */
    public WebBuilder fastDependencyAnalysis(boolean fastDependencyAnalysis) {
        this.fastDependencyAnalysis = fastDependencyAnalysis;
        return this;
    }

    /**
     * Sets the incremental and returns this web builder.
     *
     * @param incremental the incremental
     * @return this web builder for chaining
     */
    public WebBuilder incremental(boolean incremental) {
        this.incremental = incremental;
        return this;
    }

    /**
     * Chooses whether to emit the browser loader as a JavaScript module.
     *
     * @param wasmRuntimeModular true to emit a module
     * @return this web builder for chaining
     */
    public WebBuilder wasmRuntimeModular(boolean wasmRuntimeModular) {
        this.wasmRuntimeModular = wasmRuntimeModular;
        return this;
    }

    /**
     * Sets the property and returns this web builder.
     *
     * @param key the key
     * @param value the value
     * @return this web builder for chaining
     */
    public WebBuilder property(String key, String value) {
        properties.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
        return this;
    }

    /**
     * Sets the properties and returns this web builder.
     *
     * @param properties the properties
     * @return this web builder for chaining
     */
    public WebBuilder properties(Map<String, String> properties) {
        this.properties.putAll(Objects.requireNonNull(properties, "properties"));
        return this;
    }

    /**
     * Sets the log and returns this web builder.
     *
     * @param log the log
     * @return this web builder for chaining
     */
    public WebBuilder log(TeaVMToolLog log) {
        this.log = log;
        return this;
    }

    /**
     * Compiles the Wasm GC application and packages its runtime and assets.
     *
     * @return the application output, generated files and copied assets
     */
    public WebBuildResult build() {
        Path output = requirePath(webappDirectory, "webappDirectory");
        String actualMainClass = requireText(mainClass, "mainClass");
        List<Path> actualClasspath = requireClasspath();
        List<Path> actualRuntimeClasspath = runtimeClasspath.isEmpty() ? actualClasspath : normalized(runtimeClasspath);
        List<Path> actualAssets = new ArrayList<>(normalized(assets));
        actualAssets.addAll(generateBitmapFontAssets(output.resolve("generated-assets/bitmap-fonts")));
        List<WebAsset> assetEntries = WebAssets.collect(actualAssets);
        Properties teaVMProperties = new Properties();
        teaVMProperties.putAll(properties);
        TeaVMAssetProperties.putInto(teaVMProperties, assetEntries);
        TeaVMAssetProperties.putRuntimeClasspath(teaVMProperties, actualRuntimeClasspath, output);
        compile(TeaVMTargetType.WEBASSEMBLY_GC, actualMainClass, actualClasspath, output, targetFileName, teaVMProperties);
        try {
            Set<Path> generatedFiles = generatedFiles(output);
            WebAppWriter.copyWasmRuntime(output.resolve(targetFileName + "-runtime.js"), wasmRuntimeModular, obfuscated);
            List<WebAsset> copiedAssets = WebAppWriter.write(WebApp.builder()
                    .webappDirectory(output)
                    .title(title)
                    .width(width)
                    .height(height)
                    .canvasId(canvasId)
                    .entryPointName(entryPointName)
                    .mainClassArgs(mainClassArgs)
                    .targetFileName(targetFileName)
                    .assets(actualAssets)
                    .runtimeClasspath(actualRuntimeClasspath)
                    .build());
            return new WebBuildResult(output, output.resolve(targetFileName), copiedAssets, generatedFiles);
        } catch (IOException error) {
            throw new BuilderException("Could not write libfdx web application to " + output, error);
        }
    }

    /**
     * Compiles the configured main class as a JavaScript worker without building an application shell.
     * The web backend uses this when packaging its built-in workers. Games receive them automatically.
     *
     * @param outputFile destination for the worker script
     */
    public void buildWorker(Path outputFile) {
        Path script = requirePath(outputFile, "outputFile");
        if (script.getFileName() == null || Files.isDirectory(script)) {
            throw new BuilderException("outputFile must name a worker script");
        }
        String workerMain = requireText(mainClass, "mainClass");
        Properties workerProperties = new Properties();
        workerProperties.putAll(properties);
        compile(TeaVMTargetType.JAVASCRIPT, workerMain, requireClasspath(), script.getParent(),
                script.getFileName().toString(), workerProperties);
    }

    private List<Path> requireClasspath() {
        if (classpath.isEmpty()) {
            throw new BuilderException("Classpath is empty. Add game/framework jars or call classpathFromCurrentJvm().");
        }
        return normalized(classpath);
    }

    private void compile(TeaVMTargetType target, String actualMainClass, List<Path> actualClasspath,
            Path output, String fileName, Properties teaVMProperties) {
        TeaVMToolLog actualLog = log != null ? log : new EmptyTeaVMToolLog();
        BuildStrategy strategy = new InProcessBuildStrategy();
        strategy.init();
        strategy.setLog(actualLog);
        strategy.setTargetType(target);
        if (target == TeaVMTargetType.JAVASCRIPT) {
            // The browser starts a classic worker and calls its exported main function.
            strategy.setJsModuleType(JSModuleType.UMD);
        }
        strategy.setMainClass(actualMainClass);
        if (entryPointName != null) {
            strategy.setEntryPointName(entryPointName);
        }
        strategy.setClassPathEntries(actualClasspath.stream().map(Path::toString).toList());
        strategy.setTargetFileName(fileName);
        strategy.setTargetDirectory(output.toString());
        strategy.setOptimizationLevel(optimization.teaVMOptimizationLevel());
        strategy.setObfuscated(obfuscated);
        strategy.setStrict(strict);
        strategy.setDebugInformationGenerated(debugInformation);
        strategy.setSourceMapsFileGenerated(sourceMaps);
        strategy.setSourceFilesCopied(sourceFilesCopied);
        strategy.setSourceFilePolicy(sourceFilesCopied
                ? TeaVMSourceFilePolicy.COPY
                : TeaVMSourceFilePolicy.LINK_LOCAL_FILES);
        strategy.setFastDependencyAnalysis(fastDependencyAnalysis);
        strategy.setIncremental(incremental);
        strategy.setProperties(teaVMProperties);
        strategy.setClassesToPreserve(new String[0]);
        if (cacheDirectory != null) {
            strategy.setCacheDirectory(cacheDirectory.toAbsolutePath().normalize().toString());
        }
        strategy.setAsyncEnabled(asyncEnabled);
        String failureMessage = "TeaVM web build failed for " + actualMainClass;
        try {
            Files.createDirectories(output);
            BuildResult result = strategy.build();
            int errorCount = 0;
            for (RenderedProblem problem : result.getProblems()) {
                String message = problem.getText() + problem.getStackTrace();
                if (problem.getSeverity() == ProblemSeverity.ERROR) {
                    actualLog.error(message);
                    errorCount++;
                } else {
                    actualLog.warning(message);
                }
            }
            if (errorCount > 0) {
                throw new BuilderException(failureMessage + ": TeaVM reported "
                        + errorCount + " severe problem(s)");
            }
        } catch (BuildException error) {
            throw new BuilderException(failureMessage, error);
        } catch (IOException error) {
            throw new BuilderException("Could not create TeaVM output directory " + output, error);
        }
    }

    private static Set<Path> generatedFiles(Path targetDirectory) throws IOException {
        if (!Files.exists(targetDirectory)) {
            return Set.of();
        }
        try (Stream<Path> stream = Files.walk(targetDirectory)) {
            return stream.filter(Files::isRegularFile)
                    .map(path -> path.toAbsolutePath().normalize())
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    private List<Path> generateBitmapFontAssets(Path defaultRoot) {
        ArrayList<Path> generated = new ArrayList<>();
        for (BitmapFontSpec bitmapFont : bitmapFonts) {
            BitmapFontSpec actual = bitmapFont.outputDirectory() != null
                    ? bitmapFont
                    : bitmapFont.withOutputDirectory(defaultRoot.resolve(bitmapFont.name()));
            generated.add(BitmapFontGenerator.generate(actual).assetRoot());
        }
        return generated;
    }

    private static List<Path> normalized(List<Path> paths) {
        return paths.stream().map(path -> path.toAbsolutePath().normalize()).toList();
    }

    private static Path requirePath(Path path, String name) {
        if (path == null) {
            throw new BuilderException(name + " must be set");
        }
        return path.toAbsolutePath().normalize();
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new BuilderException(name + " must be set");
        }
        return value;
    }
}
