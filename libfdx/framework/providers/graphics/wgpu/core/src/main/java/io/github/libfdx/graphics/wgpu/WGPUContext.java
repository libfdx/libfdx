package io.github.libfdx.graphics.wgpu;

import static io.github.libfdx.graphics.wgpu.WGPUScratch.API;

import com.github.xpenatan.webgpu.WGPUAdapter;
import com.github.xpenatan.webgpu.WGPUAndroidWindow;
import com.github.xpenatan.webgpu.WGPUBindGroup;
import com.github.xpenatan.webgpu.WGPUBindGroupDescriptor;
import com.github.xpenatan.webgpu.WGPUBindGroupEntry;
import com.github.xpenatan.webgpu.WGPUBindGroupLayout;
import com.github.xpenatan.webgpu.WGPUBuffer;
import com.github.xpenatan.webgpu.WGPUBufferDescriptor;
import com.github.xpenatan.webgpu.WGPUBuffers;
import com.github.xpenatan.webgpu.WGPUBufferMapCallbackRegistration;
import com.github.xpenatan.webgpu.WGPUCallbackMode;
import com.github.xpenatan.webgpu.WGPUCommandBuffer;
import com.github.xpenatan.webgpu.WGPUCommandBufferDescriptor;
import com.github.xpenatan.webgpu.WGPUCommandEncoder;
import com.github.xpenatan.webgpu.WGPUCommandEncoderDescriptor;
import com.github.xpenatan.webgpu.WGPUCompositeAlphaMode;
import com.github.xpenatan.webgpu.WGPUDevice;
import com.github.xpenatan.webgpu.WGPUDeviceDescriptor;
import com.github.xpenatan.webgpu.WGPUDeviceLostCallbackRegistration;
import com.github.xpenatan.webgpu.WGPUErrorType;
import com.github.xpenatan.webgpu.WGPUExtent3D;
import com.github.xpenatan.webgpu.WGPUFeatureName;
import com.github.xpenatan.webgpu.WGPUInstance;
import com.github.xpenatan.webgpu.WGPULoadOp;
import com.github.xpenatan.webgpu.WGPUMapAsyncStatus;
import com.github.xpenatan.webgpu.WGPUMapMode;
import com.github.xpenatan.webgpu.WGPUPlatformType;
import com.github.xpenatan.webgpu.WGPUPowerPreference;
import com.github.xpenatan.webgpu.WGPUPresentMode;
import com.github.xpenatan.webgpu.WGPUQueue;
import com.github.xpenatan.webgpu.WGPURenderPassColorAttachment;
import com.github.xpenatan.webgpu.WGPURenderPassDescriptor;
import com.github.xpenatan.webgpu.WGPURenderPassEncoder;
import com.github.xpenatan.webgpu.WGPURequestAdapterCallbackRegistration;
import com.github.xpenatan.webgpu.WGPURequestAdapterOptions;
import com.github.xpenatan.webgpu.WGPURequestAdapterStatus;
import com.github.xpenatan.webgpu.WGPURequestDeviceCallbackRegistration;
import com.github.xpenatan.webgpu.WGPURequestDeviceStatus;
import com.github.xpenatan.webgpu.WGPUStoreOp;
import com.github.xpenatan.webgpu.WGPUSurface;
import com.github.xpenatan.webgpu.WGPUSurfaceCapabilities;
import com.github.xpenatan.webgpu.WGPUSurfaceConfiguration;
import com.github.xpenatan.webgpu.WGPUSurfaceGetCurrentTextureStatus;
import com.github.xpenatan.webgpu.WGPUSurfaceTexture;
import com.github.xpenatan.webgpu.WGPUTexelCopyBufferInfo;
import com.github.xpenatan.webgpu.WGPUTexelCopyBufferLayout;
import com.github.xpenatan.webgpu.WGPUTexelCopyTextureInfo;
import com.github.xpenatan.webgpu.WGPUTexture;
import com.github.xpenatan.webgpu.WGPUTextureAspect;
import com.github.xpenatan.webgpu.WGPUTextureDescriptor;
import com.github.xpenatan.webgpu.WGPUTextureDimension;
import com.github.xpenatan.webgpu.WGPUTextureFormat;
import com.github.xpenatan.webgpu.WGPUTextureUsage;
import com.github.xpenatan.webgpu.WGPUTextureView;
import com.github.xpenatan.webgpu.WGPUTextureViewDescriptor;
import com.github.xpenatan.webgpu.WGPUTextureViewDimension;
import com.github.xpenatan.webgpu.WGPUUncapturedErrorCallbackRegistration;
import com.github.xpenatan.webgpu.WGPUVectorRenderPassColorAttachment;
import com.github.xpenatan.webgpu.WGPUVectorBindGroupEntry;
import com.github.xpenatan.webgpu.WGPUVectorFeatureName;
import com.github.xpenatan.webgpu.WGPUVectorTextureFormat;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.attachment.NativeWindowPlatform;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.internal.DrawProbe;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Consumer;
import io.github.libfdx.collections.array.Array;

/**
 * Represents a WGPU context.
 *
 * @author xpenatan
 */
public final class WGPUContext implements GraphicsContext, Disposable {
    private static final long INIT_TIMEOUT_NANOS = 10L * 1000L * 1000L * 1000L;
    private static final long READBACK_TIMEOUT_NANOS = 10L * 1000L * 1000L * 1000L;
    private static final int COPY_BYTES_PER_ROW_ALIGNMENT = 256;
    // Dawn's published webgpu.h extension value. jWebGPU exposes extension enums through CUSTOM.
    // https://dawn.googlesource.com/dawn/+/refs/heads/main/docs/dawn/features/implicit_device_synchronization.md
    private static final int DAWN_IMPLICIT_DEVICE_SYNCHRONIZATION = 0x00050004;
    static final WGPUTextureFormat DEPTH_FORMAT = WGPUTextureFormat.Depth32Float;

    private final WGPUConfiguration configuration;
    private final WGPUInstance instance;
    private WGPUSurface surface;
    private Object surfaceOwner;
    private final NativeWindow nativeWindow;
    private final boolean surfaceCopySrc;
    private final boolean ownsDevice;
    private final WGPUResourceDomain resourceDomain;
    private final WGPUCreationErrors creationErrors;
    private WGPUPreparation preparation;
    private WGPUAdapter adapter;
    private WGPUDevice device;
    private WGPUQueue queue;
    private WGPUTextureFormat surfaceFormat;
    private WGPUCommandEncoder frameEncoder;
    private WGPUCommandBuffer frameCommandBuffer;
    private WGPUTexture frameTexture;
    private WGPUTextureView frameTextureView;
    private WGPUTexture offscreenColorTexture;
    private WGPUTextureView offscreenColorRenderTextureView;
    private WGPUTexture depthTexture;
    private WGPUTextureView depthTextureView;
    private WGPURenderPassEncoder clearPassEncoder;
    private final Array<OffscreenDepthResources> offscreenDepthResources =
            new Array<OffscreenDepthResources>();
    private final Array<WGPUTextureBindGroupResource> textureBindGroups =
            new Array<WGPUTextureBindGroupResource>();
    private final Array<WGPUBuffer> submittedBuffers = new Array<WGPUBuffer>();
    private final WGPURecordedResources recordedResources = new WGPURecordedResources();
    final WGPUScratch scratch;
    private WGPUUniformArena uniformArena;
    private WGPUGraphicsDevice graphicsDevice;
    private WGPUCommandEncoderHandle commandEncoder;
    private WGPUTextureViewHandle colorAttachment;
    private WGPUFrameBuffer frameBuffer;
    private WGPUGraphicsFrame currentFrame;
    private boolean surfaceConfigured;
    private boolean frameStarted;
    private boolean encoderPending;
    private boolean drawChecked;
    private boolean frameTextureAcquired;
    private boolean pendingResize;
    private boolean pendingSurfaceRetirement;
    private boolean disposed;
    private boolean initializationStarted;
    private boolean ready;
    private InitState initState;
    private WGPURequestAdapterCallbackRegistration adapterCallback;
    private WGPURequestDeviceCallbackRegistration deviceCallback;
    private WGPUUncapturedErrorCallbackRegistration errorCallback;
    private WGPUDeviceLostCallbackRegistration deviceLostCallback;
    private Consumer<Runnable> deferCallbackRetirement;
    private volatile boolean deviceLossNotified;
    private boolean deviceLossRequested;
    private boolean nativeDeviceReleased;
    private boolean adapterCallbackComplete;
    private boolean deviceCallbackComplete;
    private boolean initializationCancelled;
    private int width;
    private int height;
    private int pendingResizeWidth;
    private int pendingResizeHeight;

    /**
     * Creates a WGPU context.
     *
     * @param configuration the configuration
     * @param instance the instance
     * @param surface the surface
     */
    public WGPUContext(WGPUConfiguration configuration, WGPUInstance instance, WGPUSurface surface) {
        this(configuration, instance, surface, null);
    }

    /**
     * Creates a WGPU context.
     *
     * @param configuration the configuration
     * @param instance the instance
     * @param surface the surface
     * @param surfaceOwner the surface owner
     */
    public WGPUContext(WGPUConfiguration configuration, WGPUInstance instance, WGPUSurface surface,
            Object surfaceOwner) {
        this(configuration, instance, surface, surfaceOwner, true);
    }

    /**
     * Creates a WGPU context.
     *
     * @param configuration the configuration
     * @param instance the instance
     * @param surface the surface
     * @param surfaceOwner the surface owner
     * @param surfaceCopySrc whether the surface may be configured for copy-source readback
     */
    WGPUContext(WGPUConfiguration configuration, WGPUInstance instance, WGPUSurface surface,
            Object surfaceOwner, boolean surfaceCopySrc) {
        this(configuration, instance, surface, surfaceOwner, surfaceCopySrc, null, null);
    }

    WGPUContext(WGPUConfiguration configuration, WGPUInstance instance, NativeWindow window, boolean surfaceCopySrc) {
        this(configuration, instance, null, null, surfaceCopySrc, null, window);
    }

    WGPUContext(WGPUConfiguration configuration, WGPUInstance instance, WGPUSurface surface,
            Object surfaceOwner, boolean surfaceCopySrc, WGPUContext sharedContext, NativeWindow nativeWindow) {
        if (configuration == null) {
            throw new FdxException("WGPUConfiguration cannot be null");
        }
        if (instance == null || !instance.isValid()) {
            throw new FdxException("WGPU instance is not valid");
        }
        if (surface == null && nativeWindow == null) {
            throw new FdxException("WGPU surface is not valid");
        }
        this.configuration = configuration;
        this.instance = instance;
        this.surface = surface;
        this.surfaceOwner = surfaceOwner;
        this.nativeWindow = nativeWindow;
        this.surfaceCopySrc = surfaceCopySrc;
        ownsDevice = sharedContext == null;
        resourceDomain = sharedContext != null ? sharedContext.resourceDomain : new WGPUResourceDomain();
        creationErrors = sharedContext != null ? sharedContext.creationErrors : new WGPUCreationErrors();
        if (sharedContext != null) {
            if (sharedContext.disposed || !sharedContext.ready) {
                throw new FdxException("The shared WGPU context is not ready");
            }
            adapter = sharedContext.adapter;
            device = sharedContext.device;
            queue = sharedContext.queue;
        } else {
            resourceDomain.setNativeRelease(this::releaseOwnedDevice);
        }
        scratch = new WGPUScratch();
        resourceDomain.retainContext();
        resourceDomain.registerContext(this);
    }

    /**
     * Runs the initialize blocking step.
     */
    public void initializeBlocking() {
        requireNotDisposed("initialize");
        try {
            startInitialization();
            waitFor(initState);
            finishInitialization();
        } finally {
            releaseInitializationCallbacks();
        }
    }

    /**
     * Runs the initialize async step.
     */
    public void initializeAsync() {
        requireNotDisposed("initialize");
        startInitialization();
        finishInitializationIfReady();
    }

    void initializeShared() {
        requireNotDisposed("initialize");
        if (ownsDevice) {
            throw new FdxException("This WGPU context does not share a device");
        }
        if (ready) {
            return;
        }
        initializationStarted = true;
        finishInitialization();
    }

    private void startInitialization() {
        if (initializationStarted) {
            return;
        }
        initializationStarted = true;
        initState = new InitState();
        debugInit("adapter-request");
        adapterCallback = API.createWGPURequestAdapterCallbackRegistration();
        adapterCallback.setCallback((status, selectedAdapter, message) -> {
            adapterCallbackComplete = true;
            if (initializationCancelled) deferCallbackRetirement.accept(this::dispose);
            debugInit("adapter-callback " + status + (message != null ? ": " + message : ""));
            if (status == WGPURequestAdapterStatus.Success) adapter = API.createWGPUAdapter();
            if (adapter == null || !adapter.takeFrom(selectedAdapter)) {
                initState.fail("Could not request WGPU adapter: " + message);
                return;
            }
            if (!initializationCancelled) {
                try {
                    requestDevice(initState, adapter);
                } catch (RuntimeException failure) {
                    // The adapter callback may run after initializeAsync has returned.
                    initState.fail("Could not request WGPU device: " + failure);
                }
            }
        });
        WGPURequestAdapterOptions options = API.createWGPURequestAdapterOptions();
        try {
            options.setPowerPreference(WGPUPowerPreference.HighPerformance);
            options.setBackendType(configuration.backend().toNative());
            if (surface != null) options.setCompatibleSurface(surface);
            instance.requestAdapter(options, callbackMode(), adapterCallback);
        } catch (RuntimeException | Error failure) {
            adapterCallbackComplete = true;
            throw failure;
        } finally {
            options.dispose();
        }
    }

    private void finishInitializationIfReady() {
        releaseInitializationCallbacks();
        if (ready || initState == null || !initState.complete) {
            return;
        }
        finishInitialization();
    }

    private void finishInitialization() {
        checkDeviceLoss();
        if (ready) {
            return;
        }
        if (initState != null && initState.error != null) {
            throw new FdxException(initState.error);
        }
        ensureSurface();
        selectSurfaceFormat();
        frameEncoder = API.createWGPUCommandEncoder();
        frameCommandBuffer = API.createWGPUCommandBuffer();
        frameTexture = API.createWGPUTexture();
        frameTextureView = API.createWGPUTextureView();
        clearPassEncoder = API.createWGPURenderPassEncoder();
        if (usesOffscreenFrame()) {
            offscreenColorRenderTextureView = API.createWGPUTextureView();
        }
        graphicsDevice = new WGPUGraphicsDevice(this);
        uniformArena = new WGPUUniformArena(this);
        commandEncoder = new WGPUCommandEncoderHandle(this);
        colorAttachment = new WGPUTextureViewHandle(this, activeColorAttachmentView(),
                WGPUTextureFormats.toCommon(surfaceFormat));
        frameBuffer = new WGPUFrameBuffer(this, colorAttachment);
        currentFrame = new WGPUGraphicsFrame(this, commandEncoder, frameBuffer, colorAttachment);
        ready = true;
        debugInit("ready");
        applyPendingResize();
    }

    private void requestDevice(final InitState state, WGPUAdapter selectedAdapter) {
        // Callback arguments expire on return. Transfer the device into our own wrapper.
        deviceCallbackComplete = true;
        deviceCallback = API.createWGPURequestDeviceCallbackRegistration();
        deviceCallback.setCallback((status, selectedDevice, message) -> {
            deviceCallbackComplete = true;
            if (initializationCancelled) deferCallbackRetirement.accept(this::dispose);
            debugInit("device-callback " + status + (message != null ? ": " + message : ""));
            if (status == WGPURequestDeviceStatus.Success) device = API.createWGPUDevice();
            if (device == null || !device.takeFrom(selectedDevice)) {
                state.fail("Could not request WGPU device: " + message);
                return;
            }
            if (initializationCancelled) return;
            queue = device.getQueue();
            state.complete = true;
        });
        errorCallback = API.createWGPUUncapturedErrorCallbackRegistration();
        errorCallback.setCallback((errorType, message) -> {
            boolean recoverable = errorType == WGPUErrorType.Validation || errorType == WGPUErrorType.OutOfMemory;
            if (!recoverable || !creationErrors.capture(errorType + ": " + message)) {
                state.fail("Uncaptured WGPU error: " + errorType + ": " + message);
            }
        });
        deviceLostCallback = API.createWGPUDeviceLostCallbackRegistration();
        deviceLostCallback.setCallback((reason, message) -> {
            resourceDomain.deviceLost("WGPU device lost (" + reason + "): " + message);
            deviceLossNotified = true;
            // Browser notifications can arrive after destroy/release and must return before disposal.
            if (deferCallbackRetirement != null)
                deferCallbackRetirement.accept(this::retireDeviceLossCallback);
        });
        WGPUDeviceDescriptor descriptor = API.createWGPUDeviceDescriptor();
        WGPUVectorFeatureName features = null;
        try {
            descriptor.setLabel("libfdx WGPU Device");
            descriptor.getDefaultQueue().setLabel("libfdx WGPU Queue");
            if (configuration.loaderBackend() == WGPULoaderBackend.DAWN) {
                features = API.createWGPUVectorFeatureName();
                // CUSTOM is mutable shared storage. Copy the value into the native vector while
                // locked, then restore it before invoking any asynchronous device callback.
                synchronized (WGPUFeatureName.CUSTOM) {
                    int previous = WGPUFeatureName.CUSTOM.getValue();
                    try {
                        WGPUFeatureName feature = WGPUFeatureName.CUSTOM.setValue(DAWN_IMPLICIT_DEVICE_SYNCHRONIZATION);
                        if (!selectedAdapter.hasFeature(feature))
                            throw new FdxException("Dawn requires implicit device synchronization for concurrent preparation");
                        features.push_back(feature);
                    } finally { WGPUFeatureName.CUSTOM.setValue(previous); }
                }
                descriptor.setRequiredFeatures(features);
            }
            descriptor.setDeviceLostCallback(callbackMode(), deviceLostCallback);
            deviceLossRequested = true;
            deviceCallbackComplete = false;
            try {
                selectedAdapter.requestDevice(descriptor, callbackMode(), deviceCallback, errorCallback);
            } catch (RuntimeException | Error failure) {
                deviceCallbackComplete = true;
                deviceLossRequested = false;
                throw failure;
            }
        } finally {
            // requestDevice consumes its descriptor synchronously; the callback has separate ownership.
            descriptor.dispose();
            if (features != null) features.dispose();
        }
    }

    // Only called after the request/processEvents call has returned, never from inside a callback.
    private void releaseInitializationCallbacks() {
        if(adapterCallbackComplete && adapterCallback != null) {
            adapterCallback.dispose();
            adapterCallback = null;
        }
        if(deviceCallbackComplete && deviceCallback != null) {
            deviceCallback.dispose();
            deviceCallback = null;
        }
    }

    private WGPUCallbackMode callbackMode() {
        return deferCallbackRetirement != null ? WGPUCallbackMode.AllowSpontaneous : WGPUCallbackMode.AllowProcessEvents;
    }

    /** Browser requests can finish after the last frame. Retire their handles after the callback returns. */
    void disposeAfterWebRequests() {
        if ((adapterCallback != null && !adapterCallbackComplete) || (deviceCallback != null && !deviceCallbackComplete)) {
            initializationCancelled = true;
        } else {
            dispose();
        }
    }

    private void waitFor(InitState state) {
        long deadline = System.nanoTime() + INIT_TIMEOUT_NANOS;
        while (!state.complete && state.error == null) {
            processNativeEvents();
            if (System.nanoTime() > deadline) {
                throw new FdxException("Timed out while initializing WGPU");
            }
            try {
                Thread.sleep(1L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FdxException("Interrupted while initializing WGPU", e);
            }
        }
        if (state.error != null) {
            throw new FdxException(state.error);
        }
    }

    private static void debugInit(String message) {
        if (Boolean.getBoolean("libfdx.wgpu.debugInit")) {
            System.out.println("[libfdx-wgpu] " + message);
        }
    }

    private void selectSurfaceFormat() {
        WGPUSurfaceCapabilities capabilities = API.createWGPUSurfaceCapabilities();
        try {
            surface.getCapabilities(adapter, capabilities);
            WGPUVectorTextureFormat formats = capabilities.getFormats();
            try {
                if (formats.size() == 0) throw new FdxException("Adapter does not expose any WGPU surface formats");
                surfaceFormat = preferredSurfaceFormat(formats);
            } finally {
                formats.dispose();
            }
        } finally {
            capabilities.dispose();
        }
        if (Boolean.getBoolean("libfdx.wgpu.debugSurfaceFormat")) {
            System.out.println("[libfdx-wgpu] selected surface format: " + surfaceFormat);
        }
    }

    private WGPUTextureFormat preferredSurfaceFormat(WGPUVectorTextureFormat formats) {
        WGPUTextureFormat fallback = formats.get(0);
        WGPUTextureFormat[] preferred = {
                WGPUTextureFormat.RGBA8Unorm,
                WGPUTextureFormat.BGRA8Unorm,
                WGPUTextureFormat.BGRA8UnormSrgb,
                WGPUTextureFormat.RGBA8UnormSrgb
        };
        for (int preferredIndex = 0; preferredIndex < preferred.length; preferredIndex++) {
            WGPUTextureFormat candidate = preferred[preferredIndex];
            for (int i = 0; i < formats.size(); i++) {
                if (formats.get(i) == candidate) {
                    return candidate;
                }
            }
        }
        return fallback;
    }

    private void ensureSurface() {
        if (surface != null) return;
        WGPUNativeSurface.SurfaceHandle created = WGPUNativeSurface.create(instance, nativeWindow);
        surface = created.surface();
        surfaceOwner = created.owner();
    }

    /**
     * Handles a framebuffer size change on the graphics thread. On Windows a zero
     * extent retires the window surface after the active frame. The device remains
     * ready, but beginFrame returns false until a positive size restores the surface.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     */
    public void resize(int width, int height) {
        if (disposed) {
            return;
        }
        if ((width <= 0 || height <= 0)
                && (nativeWindow == null || nativeWindow.platform() != NativeWindowPlatform.WINDOWS)) {
            return;
        }
        if (!ready || frameStarted) {
            // A restore in the same frame can replace the target size, but it
            // must not cancel retirement of the previous swapchain.
            if (width <= 0 || height <= 0) pendingSurfaceRetirement = true;
            pendingResize = true;
            pendingResizeWidth = width;
            pendingResizeHeight = height;
            return;
        }
        configureSurface(width, height);
    }

    private void configureSurface(int width, int height) {
        boolean suspend = width <= 0 || height <= 0;
        boolean retire = suspend || pendingSurfaceRetirement;
        pendingSurfaceRetirement = false;
        if (suspend && surface == null) return;
        WGPUCleanup cleanup = new WGPUCleanup();
        if (surfaceConfigured) {
            surfaceConfigured = false;
            cleanup.run(surface::unconfigure);
        }
        cleanup.run(this::releaseDepthResources);
        cleanup.run(this::releaseOffscreenDepthResources);
        cleanup.run(this::releaseOffscreenColorResources);
        if (retire && surface != null) {
            // wgpu-native unconfigure alone can retain the Win32 swapchain. Drop
            // the surface so a restore at the same size cannot reuse it.
            this.width = 0;
            this.height = 0;
            cleanup.run(surface::release);
            cleanup.run(surface::dispose);
            surface = null;
        }
        cleanup.throwIfFailed();
        if (suspend) return;

        ensureSurface();
        WGPUSurfaceConfiguration surfaceConfiguration = scratch.surfaceConfiguration;
        surfaceConfiguration.setWidth(width);
        surfaceConfiguration.setHeight(height);
        surfaceConfiguration.setFormat(surfaceFormat);
        int flags = WGPUTextureUsage.RenderAttachment.getValue();
        if (surfaceCopySrc) flags |= WGPUTextureUsage.CopySrc.getValue();
        surfaceConfiguration.setUsage(WGPUTextureUsage.fromValue(flags));
        surfaceConfiguration.setDevice(device);
        surfaceConfiguration.setPresentMode(configuration.vSync() ? WGPUPresentMode.Fifo : WGPUPresentMode.Immediate);
        surfaceConfiguration.setAlphaMode(WGPUCompositeAlphaMode.Auto);
        boolean configured = false;
        try {
            surface.configure(surfaceConfiguration);
            configured = true;
            if (usesOffscreenFrame()) {
                createOffscreenColorResources(width, height);
            }
            createDepthResources(width, height);
            this.width = width;
            this.height = height;
            surfaceConfigured = true;
        }
        catch (RuntimeException | Error failure) {
            suppressRollback(failure, this::releaseDepthResources);
            suppressRollback(failure, this::releaseOffscreenColorResources);
            if (configured) {
                suppressRollback(failure, surface::unconfigure);
            }
            this.width = 0;
            this.height = 0;
            throw failure;
        }
    }

    private void createOffscreenColorResources(int width, int height) {
        WGPUTextureDescriptor textureDescriptor = scratch.textureDescriptor;
        textureDescriptor.setLabel("libfdx offscreen color texture");
        textureDescriptor.setUsage(WGPUTextureUsage.fromValue(WGPUTextureUsage.RenderAttachment.getValue()
                | WGPUTextureUsage.CopySrc.getValue()));
        textureDescriptor.setDimension(WGPUTextureDimension._2D);
        textureDescriptor.getSize().setWidth(width);
        textureDescriptor.getSize().setHeight(height);
        textureDescriptor.getSize().setDepthOrArrayLayers(1);
        textureDescriptor.setFormat(surfaceFormat);
        textureDescriptor.setMipLevelCount(1);
        textureDescriptor.setSampleCount(1);

        WGPUTexture texture = API.createWGPUTexture();
        try {
            device.createTexture(textureDescriptor, texture);

        WGPUTextureViewDescriptor viewDescriptor = scratch.textureViewDescriptor;
        viewDescriptor.setLabel("libfdx offscreen color render texture view");
        viewDescriptor.setFormat(surfaceFormat);
        viewDescriptor.setDimension(WGPUTextureViewDimension._2D);
        viewDescriptor.setBaseMipLevel(0);
        viewDescriptor.setMipLevelCount(1);
        viewDescriptor.setBaseArrayLayer(0);
        viewDescriptor.setArrayLayerCount(1);
        viewDescriptor.setAspect(WGPUTextureAspect.All);
        viewDescriptor.setUsage(WGPUTextureUsage.RenderAttachment);

            texture.createView(viewDescriptor, offscreenColorRenderTextureView);
            offscreenColorTexture = texture;
        }
        catch (RuntimeException | Error failure) {
            rollbackTexture(texture, offscreenColorRenderTextureView, false, failure);
            throw failure;
        }
    }

    private void createDepthResources(int width, int height) {
        OffscreenDepthResources resources = createDepthResources(
                "libfdx depth texture", width, height, 1);
        depthTexture = resources.texture;
        depthTextureView = resources.view;
    }

    private void releaseDepthResources() {
        WGPUTextureView view = depthTextureView;
        WGPUTexture texture = depthTexture;
        depthTextureView = null;
        depthTexture = null;
        WGPUCleanup cleanup = new WGPUCleanup();
        if (view != null) {
            cleanup.run(() -> {
                if (view.isValid()) {
                    view.release();
                }
            });
            cleanup.run(view::dispose);
        }
        if (texture != null) {
            cleanup.run(() -> {
                if (texture.isValid()) {
                    texture.destroyHandle();
                }
            });
            cleanup.run(() -> {
                if (texture.isValid()) {
                    texture.release();
                }
            });
            cleanup.run(texture::dispose);
        }
        cleanup.throwIfFailed();
    }

    private OffscreenDepthResources createDepthResources(
            String label, int width, int height, int sampleCount) {
        WGPUTextureDescriptor textureDescriptor = scratch.textureDescriptor;
        textureDescriptor.setLabel(label);
        textureDescriptor.setUsage(WGPUTextureUsage.RenderAttachment);
        textureDescriptor.setDimension(WGPUTextureDimension._2D);
        textureDescriptor.getSize().setWidth(width);
        textureDescriptor.getSize().setHeight(height);
        textureDescriptor.getSize().setDepthOrArrayLayers(1);
        textureDescriptor.setFormat(DEPTH_FORMAT);
        textureDescriptor.setMipLevelCount(1);
        textureDescriptor.setSampleCount(sampleCount);

        WGPUTexture texture = API.createWGPUTexture();
        WGPUTextureView view = API.createWGPUTextureView();
        try {
            device.createTexture(textureDescriptor, texture);

        WGPUTextureViewDescriptor viewDescriptor = scratch.textureViewDescriptor;
        viewDescriptor.setLabel(label + " view");
        viewDescriptor.setFormat(DEPTH_FORMAT);
        viewDescriptor.setDimension(WGPUTextureViewDimension._2D);
        viewDescriptor.setBaseMipLevel(0);
        viewDescriptor.setMipLevelCount(1);
        viewDescriptor.setBaseArrayLayer(0);
        viewDescriptor.setArrayLayerCount(1);
        viewDescriptor.setAspect(WGPUTextureAspect.DepthOnly);
        viewDescriptor.setUsage(WGPUTextureUsage.RenderAttachment);

            texture.createView(viewDescriptor, view);
            return new OffscreenDepthResources(width, height, sampleCount, texture, view);
        }
        catch (RuntimeException | Error failure) {
            rollbackTexture(texture, view, true, failure);
            throw failure;
        }
    }

    private void releaseOffscreenDepthResources() {
        WGPUCleanup cleanup = new WGPUCleanup();
        for (int i = 0; i < offscreenDepthResources.size(); i++) {
            cleanup.run(offscreenDepthResources.get(i)::dispose);
        }
        offscreenDepthResources.clear();
        cleanup.throwIfFailed();
    }

    private void releaseOffscreenColorResources() {
        WGPUTexture texture = offscreenColorTexture;
        offscreenColorTexture = null;
        WGPUCleanup cleanup = new WGPUCleanup();
        if (offscreenColorRenderTextureView != null) {
            cleanup.run(() -> {
                if (offscreenColorRenderTextureView.isValid()) {
                    offscreenColorRenderTextureView.release();
                }
            });
        }
        if (texture != null) {
            cleanup.run(() -> {
                if (texture.isValid()) {
                    texture.destroyHandle();
                }
            });
            cleanup.run(() -> {
                if (texture.isValid()) {
                    texture.release();
                }
            });
            cleanup.run(texture::dispose);
        }
        cleanup.throwIfFailed();
    }

    /**
     * Returns the begin frame.
     *
     * @return true if begin frame succeeds or is active; false otherwise
     */
    public boolean beginFrame() {
        checkDeviceLoss();
        if (disposed || !ready || !surfaceConfigured || width <= 0 || height <= 0) {
            return false;
        }
        if (frameStarted) {
            throw new FdxException("WGPU frame is already started");
        }
        if (!drawChecked) {
            if (DrawProbe.supported(graphicsDevice)) checkDraws();
            drawChecked = true;
        }
        commandEncoder.beginFrame();

        // Browser canvas textures expire when execution yields to the event loop.
        boolean browser = API.getPlatformType() == WGPUPlatformType.WGPU_Web;
        if (!browser && !acquireFrameTexture()) {
            return false;
        }

        startEncoder(browser);
        return true;
    }

    private void startEncoder(boolean defer) {
        encoderPending = true;
        if (!defer) recordingEncoder();
        uniformArena.beginFrame();
        frameStarted = true;
    }

    // A browser loading callback can just poll assets or pipeline jobs. Start recording on
    // first use, including offscreen passes, copies, readback and the native escape hatch.
    private WGPUCommandEncoder recordingEncoder() {
        if (encoderPending) {
            WGPUCommandEncoderDescriptor descriptor = scratch.commandEncoderDescriptor;
            descriptor.setLabel("libfdx frame command encoder");
            device.createCommandEncoder(descriptor, frameEncoder);
            encoderPending = false;
        }
        return frameEncoder;
    }

    // Submit and map before acquiring a swap-chain texture. Browser textures
    // expire across the asynchronous wait, and some surfaces lack CopySrc.
    private void checkDraws() {
        try (var probe = new DrawProbe()) {
            commandEncoder.beginFrame();
            startEncoder(false);
            ByteBuffer pixels = readOffscreenRgba8(DrawProbe.WIDTH, DrawProbe.HEIGHT,
                    target -> probe.record(graphicsDevice, commandEncoder, target, DrawProbe.HEIGHT, false));
            DrawProbe.verify(providerId().value(), pixels, DrawProbe.WIDTH * 4, DrawProbe.HEIGHT, false);
        } catch (RuntimeException | Error failure) {
            // Before submission the private encoder still owns any recorded buffers.
            if (frameStarted) {
                frameStarted = false;
                try {
                    var cleanup = new WGPUCleanup();
                    cleanup.run(frameEncoder::release);
                    cleanup.run(recordedResources::releaseAll);
                    cleanup.throwIfFailed();
                } catch (RuntimeException | Error cleanupFailure) {
                    WGPUCleanup.merge(failure, cleanupFailure);
                }
            }
            throw failure;
        }
    }

    ByteBuffer readOffscreenRgba8(int width, int height, Consumer<TextureView> record) {
        return submitOffscreen(width, height, record).read(false);
    }

    boolean supportsAsyncOffscreenReadback() {
        // Only the browser attachment can currently retire the map callback on the
        // application thread after it returns, even if rendering has stopped.
        return deferCallbackRetirement != null;
    }

    FdxFuture<ByteBuffer> readOffscreenRgba8Async(int width, int height, Consumer<TextureView> record) {
        if (!supportsAsyncOffscreenReadback())
            throw new UnsupportedOperationException("Asynchronous readback requires the browser WGPU attachment");
        return submitOffscreen(width, height, record).readAsync();
    }

    private TextureReadback submitOffscreen(int width, int height, Consumer<TextureView> record) {
        if (!frameStarted) throw new FdxException("Offscreen readback requires an active frame");
        commandEncoder.ensurePassesEnded();
        var descriptor = TextureDescriptor.rgba8RenderTarget("libFDX offscreen readback", width, height);
        int stride = align(Math.multiplyExact(width, 4), COPY_BYTES_PER_ROW_ALIGNMENT);
        Math.multiplyExact(stride, height);
        var target = graphicsDevice.createTexture(descriptor, true);
        try {
            record.accept(target.view());
            commandEncoder.ensurePassesEnded();
            return new TextureReadback(target.nativeTexture(), width, height, stride);
        } finally {
            target.dispose();
        }
    }

    private boolean acquireFrameTexture() {
        if (!usesOffscreenFrame()) {
            WGPUSurfaceTexture surfaceTexture = scratch.surfaceTexture;
            surface.getCurrentTexture(surfaceTexture);
            WGPUSurfaceGetCurrentTextureStatus status = surfaceTexture.getStatus();
            if (status == WGPUSurfaceGetCurrentTextureStatus.Timeout) {
                debugSurfaceAcquire(status, "retrying on the next frame");
                return false;
            }
            if (status == WGPUSurfaceGetCurrentTextureStatus.Outdated
                    || status == WGPUSurfaceGetCurrentTextureStatus.Lost) {
                debugSurfaceAcquire(status, "reconfiguring the surface");
                reconfigureSurfaceAfterAcquireFailure();
                return false;
            }
            if (status != WGPUSurfaceGetCurrentTextureStatus.SuccessOptimal
                    && status != WGPUSurfaceGetCurrentTextureStatus.SuccessSuboptimal) {
                throw new FdxException("Unable to acquire WGPU surface texture: "
                        + status + " (" + width + "x" + height + ")");
            }

            surfaceTexture.getTexture(frameTexture);
            if (!frameTexture.isValid()) {
                throw new FdxException("WGPU surface acquisition " + status
                        + " returned an invalid texture (" + width + "x" + height + ")");
            }
            frameTextureAcquired = true;

            if (status == WGPUSurfaceGetCurrentTextureStatus.SuccessSuboptimal
                    && !pendingResize) {
                pendingResize = true;
                pendingResizeWidth = width;
                pendingResizeHeight = height;
            }

            WGPUTextureViewDescriptor viewDescriptor = scratch.textureViewDescriptor;
            viewDescriptor.setLabel("libfdx surface texture view");
            viewDescriptor.setFormat(frameTexture.getFormat());
            viewDescriptor.setDimension(WGPUTextureViewDimension._2D);
            viewDescriptor.setBaseMipLevel(0);
            viewDescriptor.setMipLevelCount(1);
            viewDescriptor.setBaseArrayLayer(0);
            viewDescriptor.setArrayLayerCount(1);
            viewDescriptor.setAspect(WGPUTextureAspect.All);
            viewDescriptor.setUsage(WGPUTextureUsage.RenderAttachment);
            frameTexture.createView(viewDescriptor, frameTextureView);
        }

        return true;
    }

    void ensureFrameTexture() {
        checkDeviceLoss();
        if (frameStarted && !frameTextureAcquired && !usesOffscreenFrame() && !acquireFrameTexture()) {
            throw new FdxException("WGPU surface texture is unavailable for the active frame");
        }
    }

    /**
     * Returns the device.
     *
     * @return the device
     */
    @Override
    public GraphicsDevice device() {
        return graphicsDevice;
    }

    /**
     * Returns the surface format.
     *
     * @return the surface format
     */
    @Override
    public TextureFormat surfaceFormat() {
        return WGPUTextureFormats.toCommon(surfaceFormat);
    }

    /**
     * Returns the current frame.
     *
     * @return the current frame
     */
    @Override
    public GraphicsFrame currentFrame() {
        if (!frameStarted) {
            throw new FdxException("No WGPU frame is active");
        }
        return currentFrame;
    }

    /**
     * Runs the clear step.
     *
     * @param red the red
     * @param green the green
     * @param blue the blue
     * @param alpha the alpha
     */
    @Override
    public void clear(float red, float green, float blue, float alpha) {
        if (!frameStarted) {
            throw new FdxException("Cannot clear before beginFrame()");
        }

        WGPURenderPassDescriptor passDescriptor = scratch.renderPassDescriptor;
        passDescriptor.reset();
        passDescriptor.setLabel("libfdx clear pass");

        WGPURenderPassColorAttachment colorAttachment = scratch.renderPassColorAttachment;
        colorAttachment.reset();
        colorAttachment.setView(activeColorAttachmentView());
        colorAttachment.setLoadOp(WGPULoadOp.Clear);
        colorAttachment.setStoreOp(WGPUStoreOp.Store);
        colorAttachment.setDepthSlice(-1);
        scratch.clearValue.setColor(red, green, blue, alpha);

        WGPUVectorRenderPassColorAttachment colorAttachments = scratch.vectorRenderPassColorAttachment;
        colorAttachments.clear();
        colorAttachments.push_back(colorAttachment);
        passDescriptor.setColorAttachments(colorAttachments);

        commandEncoder.ensureNoOpenPass();
        recordingEncoder().beginRenderPass(passDescriptor, clearPassEncoder);
        try {
            clearPassEncoder.end();
        } finally {
            clearPassEncoder.release();
        }
    }

    /**
     * Ends frame.
     */
    public void endFrame() {
        endFrame(null);
    }

    /** Marks only actual presentations. Offscreen work submits without a presentation marker. */
    boolean endFrame(WGPUBuffer completion) {
        checkDeviceLoss();
        if (!frameStarted) {
            return false;
        }
        boolean mark = completion != null && frameTextureAcquired;
        if (mark) {
            commandEncoder.ensurePassesEnded();
            recordingEncoder().clearBuffer(completion, 0, 4);
        }
        submitCurrentFrame();
        return mark;
    }

    /**
     * Returns the read pixels RGBA8.
     *
     * @return the read pixels RGBA8
     * @throws UnsupportedOperationException when neither surface copies nor offscreen readback are enabled;
     *         the active frame remains usable
     */
    public ByteBuffer readPixelsRgba8() {
        if (!frameStarted) {
            throw new FdxException("Cannot read pixels before beginFrame()");
        }
        if (!supportsReadPixelsRgba8()) {
            throw new UnsupportedOperationException("WGPU surface readback requires CopySrc usage; "
                    + "configure offscreenReadback(true) before attachment for offscreen capture");
        }
        WGPUTexture sourceTexture = readbackTexture();

        int rowBytes = width * 4;
        int bytesPerRow = align(rowBytes, COPY_BYTES_PER_ROW_ALIGNMENT);
        return new TextureReadback(sourceTexture, width, height, bytesPerRow).read(isBgraSurfaceFormat());
    }

    /** Owns one staging allocation from submission until the mapped bytes have been copied. */
    private final class TextureReadback {
        private final int rowBytes, height, stride, size;
        private final WGPUBufferAllocation staging;

        TextureReadback(WGPUTexture source, int width, int height, int stride) {
            this.rowBytes = width * 4;
            this.height = height;
            this.stride = stride;
            size = Math.multiplyExact(stride, height);
            staging = new WGPUBufferAllocation(resourceDomain, createReadbackBuffer(size));
            try {
                copyTextureToBuffer(source, staging.nativeBuffer(), stride, width, height);
                submitCurrentFrame();
            } catch (RuntimeException | Error failure) {
                suppressRollback(failure, staging::retire);
                throw failure;
            }
        }

        ByteBuffer read(boolean bgra) {
            try {
                ByteBuffer pixels = mapReadbackBuffer(staging.nativeBuffer(), 0, size);
                return packRows(pixels, rowBytes, stride, height, bgra);
            } finally {
                staging.retire();
            }
        }

        FdxFuture<ByteBuffer> readAsync() {
            FdxFuture<ByteBuffer> result = FdxFuture.pending();
            WGPUBufferMapCallbackRegistration callback = null;
            boolean retained = false;
            try {
                // Keep the device and instance alive across application shutdown until
                // the browser delivers the final map callback.
                resourceDomain.retainPreparation();
                retained = true;
                callback = API.createWGPUBufferMapCallbackRegistration();
                var registration = callback;
                callback.setCallback((status, message) -> deferCallbackRetirement.accept(
                        () -> finish(result, registration, status, message)));
                staging.nativeBuffer().mapAsync(WGPUMapMode.Read, 0, size, callbackMode(), callback).dispose();
            } catch (RuntimeException | Error failure) {
                if (callback != null) suppressRollback(failure, callback::dispose);
                suppressRollback(failure, staging::retire);
                if (retained) suppressRollback(failure, resourceDomain::releasePreparation);
                throw failure;
            }
            return result;
        }

        private void finish(FdxFuture<ByteBuffer> result, WGPUBufferMapCallbackRegistration callback,
                WGPUMapAsyncStatus status, String message) {
            ByteBuffer pixels = null;
            Throwable failure = null;
            try {
                if (disposed || resourceDomain.isClosed()) throw new FdxException("WGPU context closed during readback");
                ByteBuffer mapped = mappedPixels(staging.nativeBuffer(), 0, size, status, message);
                pixels = packRows(mapped, rowBytes, stride, height, false);
            } catch (RuntimeException | Error error) {
                failure = error;
            }
            WGPUCleanup cleanup = new WGPUCleanup();
            cleanup.run(staging::retire);
            cleanup.run(callback::dispose);
            cleanup.run(resourceDomain::releasePreparation);
            try { cleanup.throwIfFailed(); }
            catch (RuntimeException | Error error) { failure = WGPUCleanup.merge(failure, error); }
            if (failure == null) result.complete(pixels);
            else result.completeExceptionally(failure);
        }

    }

    private void submitCurrentFrame() {
        checkDeviceLoss();
        commandEncoder.ensurePassesEnded();
        if (encoderPending && !frameTextureAcquired && submittedBuffers.isEmpty() && recordedResources.size() == 0) {
            encoderPending = false;
            frameStarted = false;
            applyPendingResize();
            return;
        }
        recordingEncoder();
        frameStarted = false;
        Throwable firstFailure = null;
        boolean commandBufferReady = false;
        WGPUCommandBufferDescriptor commandBufferDescriptor = scratch.commandBufferDescriptor;
        commandBufferDescriptor.setLabel("libfdx frame command buffer");
        try {
            frameEncoder.finish(commandBufferDescriptor, frameCommandBuffer);
            commandBufferReady = true;
        } catch (RuntimeException | Error failure) {
            firstFailure = WGPUCleanup.merge(firstFailure, failure);
        }
        try {
            if (frameEncoder.isValid()) {
                frameEncoder.release();
            }
        } catch (RuntimeException | Error failure) {
            firstFailure = WGPUCleanup.merge(firstFailure, failure);
        }

        boolean submitted = false;
        if (commandBufferReady) {
            try {
                queue.submit(frameCommandBuffer);
                submitted = true;
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
        }
        try {
            releaseSubmittedResources();
        } catch (RuntimeException | Error failure) {
            firstFailure = WGPUCleanup.merge(firstFailure, failure);
        }
        try {
            recordedResources.releaseAll();
        } catch (RuntimeException | Error failure) {
            firstFailure = WGPUCleanup.merge(firstFailure, failure);
        }
        try {
            if (frameCommandBuffer.isValid()) {
                frameCommandBuffer.release();
            }
        } catch (RuntimeException | Error failure) {
            firstFailure = WGPUCleanup.merge(firstFailure, failure);
        }

        if (frameTextureAcquired) {
            try {
                if (frameTextureView.isValid()) {
                    frameTextureView.release();
                }
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
            if (submitted && API.getPlatformType() != WGPUPlatformType.WGPU_Web) {
                try {
                    surface.present();
                } catch (RuntimeException | Error failure) {
                    firstFailure = WGPUCleanup.merge(firstFailure, failure);
                }
            }
            try {
                if (frameTexture.isValid()) {
                    frameTexture.release();
                }
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
            frameTextureAcquired = false;
        }

        if (submitted) {
            try {
                applyPendingResize();
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
        }
        WGPUCleanup.rethrow(firstFailure);
    }

    private WGPUBuffer createReadbackBuffer(int size) {
        return createReadbackBuffer(size, "libfdx surface readback");
    }

    WGPUBuffer createReadbackBuffer(int size, String label) {
        WGPUBufferDescriptor descriptor = scratch.bufferDescriptor;
        descriptor.setLabel(label);
        descriptor.setSize(size);
        WGPUGraphicsDevice.setBufferUsage(descriptor, BufferUsage.READBACK);
        descriptor.setMappedAtCreation(false);

        WGPUBuffer buffer = API.createWGPUBuffer();
        try {
            device.createBuffer(descriptor, buffer);
            return buffer;
        }
        catch (RuntimeException | Error failure) {
            suppressRollback(failure,
                    () -> new WGPUBufferAllocation(resourceDomain, buffer).retire());
            throw failure;
        }
    }

    private void copyTextureToBuffer(WGPUTexture sourceTexture, WGPUBuffer readbackBuffer, int bytesPerRow,
            int width, int height) {
        WGPUTexelCopyTextureInfo source = scratch.texelCopyTextureInfo;
        source.setTexture(sourceTexture);
        source.setMipLevel(0);
        source.getOrigin().set(0, 0, 0);
        source.setAspect(WGPUTextureAspect.All);

        WGPUTexelCopyBufferInfo destination = scratch.texelCopyBufferInfo;
        destination.setBuffer(readbackBuffer);
        WGPUTexelCopyBufferLayout layout = destination.getLayout();
        layout.setOffset(0);
        layout.setBytesPerRow(bytesPerRow);
        layout.setRowsPerImage(height);

        WGPUExtent3D copySize = scratch.extent3D;
        copySize.setWidth(width);
        copySize.setHeight(height);
        copySize.setDepthOrArrayLayers(1);
        recordingEncoder().copyTextureToBuffer(source, destination, copySize);
    }

    ByteBuffer mapReadbackBuffer(WGPUBuffer readbackBuffer, int offset, int readbackSize) {
        if (frameTextureAcquired && API.getPlatformType() == WGPUPlatformType.WGPU_Web) {
            throw new FdxException("Browser WGPU buffer readback must occur before using the frame's surface attachment");
        }
        final MapState state = new MapState();
        var callback = API.createWGPUBufferMapCallbackRegistration();
        try {
            callback.setCallback((status, message) -> {
                state.status = status;
                state.message = message;
                state.complete = true;
            });
            readbackBuffer.mapAsync(WGPUMapMode.Read, offset, readbackSize,
                    WGPUCallbackMode.AllowProcessEvents, callback).dispose();
            waitForMap(state);
        } finally {
            callback.dispose();
        }
        return mappedPixels(readbackBuffer, offset, readbackSize, state.status, state.message);
    }

    private ByteBuffer mappedPixels(WGPUBuffer readbackBuffer, int offset, int readbackSize,
            WGPUMapAsyncStatus status, String detail) {
        if (status != WGPUMapAsyncStatus.Success) {
            String message = detail != null && !detail.isEmpty() ? ": " + detail : "";
            throw new FdxException("Could not map WGPU readback buffer: " + status + message);
        }
        ByteBuffer pixels = ByteBuffer.allocateDirect(readbackSize).order(ByteOrder.nativeOrder());
        try {
            WGPUBuffers.getConstMappedRange(readbackBuffer, offset, pixels, readbackSize);
        } finally {
            readbackBuffer.unmap();
        }
        pixels.position(0);
        pixels.limit(readbackSize);
        return pixels;
    }

    private void waitForMap(MapState state) {
        long deadline = System.nanoTime() + READBACK_TIMEOUT_NANOS;
        while (!state.complete) {
            processNativeEvents();
            if (System.nanoTime() > deadline) {
                throw new FdxException("Timed out while reading WGPU framebuffer");
            }
            try {
                Thread.sleep(1L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FdxException("Interrupted while reading WGPU framebuffer", e);
            }
        }
    }

    private ByteBuffer packRows(ByteBuffer paddedPixels, int rowBytes, int bytesPerRow, int rows,
            boolean bgraToRgba) {
        ByteBuffer packed = ByteBuffer.allocateDirect(rowBytes * rows).order(ByteOrder.nativeOrder());
        // Keep raw row order aligned with GL backend readback so shared test capture logic can stay uniform.
        for (int y = rows - 1; y >= 0; y--) {
            ByteBuffer source = paddedPixels.duplicate();
            int sourceOffset = y * bytesPerRow;
            source.position(sourceOffset);
            source.limit(sourceOffset + rowBytes);
            if (!bgraToRgba) {
                packed.put(source);
            } else {
                while (source.hasRemaining()) {
                    byte blue = source.get();
                    byte green = source.get();
                    byte red = source.get();
                    byte alpha = source.get();
                    packed.put(red);
                    packed.put(green);
                    packed.put(blue);
                    packed.put(alpha);
                }
            }
        }
        packed.flip();
        return packed;
    }

    private boolean isBgraSurfaceFormat() {
        return surfaceFormat == WGPUTextureFormat.BGRA8Unorm
                || surfaceFormat == WGPUTextureFormat.BGRA8UnormSrgb;
    }

    private int align(int value, int alignment) {
        return ((value + alignment - 1) / alignment) * alignment;
    }

    /**
     * Returns whether frame started is enabled or true.
     *
     * @return true if frame started is enabled or true; false otherwise
     */
    public boolean isFrameStarted() {
        return frameStarted;
    }

    /**
     * Returns the frame encoder.
     *
     * @return the frame encoder
     */
    public WGPUCommandEncoder frameEncoder() {
        requireDeviceUsable("record frame commands");
        return recordingEncoder();
    }

    /**
     * Returns the frame texture view.
     *
     * @return the frame texture view
     */
    public WGPUTextureView frameTextureView() {
        ensureFrameTexture();
        return frameTextureView;
    }

    WGPUTextureView depthTextureView() {
        return depthTextureView;
    }

    WGPUTextureView depthTextureView(int attachmentWidth, int attachmentHeight) {
        return depthTextureView(attachmentWidth, attachmentHeight, 1);
    }

    WGPUTextureView depthTextureView(int attachmentWidth, int attachmentHeight,
            int sampleCount) {
        if (attachmentWidth <= 0 || attachmentHeight <= 0
                || (attachmentWidth == width && attachmentHeight == height
                && sampleCount == 1)) {
            return depthTextureView;
        }
        for (int i = 0; i < offscreenDepthResources.size(); i++) {
            OffscreenDepthResources resources = offscreenDepthResources.get(i);
            if (resources.width == attachmentWidth
                    && resources.height == attachmentHeight
                    && resources.sampleCount == sampleCount) {
                return resources.view;
            }
        }
        OffscreenDepthResources resources = createDepthResources("libfdx offscreen depth texture",
                attachmentWidth, attachmentHeight, sampleCount);
        offscreenDepthResources.add(resources);
        return resources.view;
    }

    WGPUTextureBindGroupResource textureBindGroup(WGPURenderPipelineHandle pipeline,
            WGPUTextureAllocation[] allocations, int count,
            WGPUSamplerAllocation[] samplerAllocations,
            WGPUTextureAllocation[] samplerTextureAllocations, int samplerCount) {
        for (int i = 0; i < textureBindGroups.size(); i++) {
            WGPUTextureBindGroupResource existing = textureBindGroups.get(i);
            if (existing.matches(pipeline, allocations, count,
                    samplerAllocations, samplerTextureAllocations, samplerCount)) {
                markRecordedResource(existing);
                return existing;
            }
        }

        WGPUVectorBindGroupEntry entries = scratch.vectorBindGroupEntry;
        entries.clear();
        for (int slot = 0; slot < count; slot++) {
            WGPUTextureAllocation allocation = allocations[slot];
            WGPUBindGroupEntry textureEntry = scratch.bindGroupEntry;
            textureEntry.reset();
            textureEntry.setBinding(pipeline.resourceBindings().reflected()
                    ? pipeline.resourceBindings().texture(slot).binding() : slot * 2);
            textureEntry.setTextureView(allocation.nativeView());
            entries.push_back(textureEntry);

        }
        for (int slot = 0; slot < samplerCount; slot++) {
            WGPUBindGroupEntry samplerEntry = scratch.bindGroupEntry;
            samplerEntry.reset();
            samplerEntry.setBinding(pipeline.resourceBindings().reflected()
                    ? pipeline.resourceBindings().sampler(slot).binding() : slot * 2 + 1);
            WGPUSamplerAllocation samplerAllocation = samplerAllocations[slot];
            WGPUTextureAllocation samplerTextureAllocation =
                    samplerTextureAllocations[slot];
            samplerEntry.setSampler(samplerAllocation != null
                    ? samplerAllocation.nativeSampler()
                    : samplerTextureAllocation.nativeSampler());
            entries.push_back(samplerEntry);
        }

        WGPUBindGroupDescriptor descriptor = scratch.bindGroupDescriptor;
        descriptor.setLabel("libfdx cached texture bind group");
        descriptor.setLayout(pipeline.textureBindGroupLayout());
        descriptor.setEntries(entries);
        WGPUBindGroup bindGroup = API.createWGPUBindGroup();
        WGPUTextureBindGroupResource resource = null;
        try {
            nativeDevice().createBindGroup(descriptor, bindGroup);
            if (!bindGroup.isValid()) {
                throw new FdxException("Could not create WGPU texture bind group");
            }
            resource = new WGPUTextureBindGroupResource(this, pipeline,
                    allocations, count, samplerAllocations,
                    samplerTextureAllocations, samplerCount, bindGroup);
            textureBindGroups.add(resource);
            resource.attach();
            markRecordedResource(resource);
            return resource;
        } catch (RuntimeException | Error failure) {
            if (resource != null) {
                try {
                    resource.invalidate();
                } catch (RuntimeException | Error cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            } else {
                try {
                    if (bindGroup.isValid()) {
                        bindGroup.release();
                    }
                } catch (RuntimeException | Error cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
                try {
                    bindGroup.dispose();
                } catch (RuntimeException | Error cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }

    void removeTextureBindGroup(WGPUTextureBindGroupResource resource) {
        for (int i = 0; i < textureBindGroups.size(); i++) {
            if (textureBindGroups.get(i) == resource) {
                textureBindGroups.removeIndex(i);
                return;
            }
        }
    }

    private void releaseTextureBindGroups() {
        WGPUCleanup cleanup = new WGPUCleanup();
        while (!textureBindGroups.isEmpty()) {
            WGPUTextureBindGroupResource resource = textureBindGroups.get(textureBindGroups.size() - 1);
            cleanup.run(resource::invalidate);
        }
        cleanup.throwIfFailed();
    }

    void destroyAfterSubmit(WGPUBuffer buffer) {
        if (buffer != null) {
            submittedBuffers.add(buffer);
        }
    }

    void markRecordedResource(WGPURecordedResource resource) {
        recordedResources.mark(resource);
    }

    void bindUniforms(WGPURenderPassEncoder pass,
            WGPURenderPipelineHandle pipeline, int uniformIndex,
            ByteBuffer data) {
        uniformArena.bind(pass, pipeline, uniformIndex, data);
    }

    void releaseUniformBindGroups(WGPUBindGroupLayout layout) {
        if (uniformArena != null) {
            uniformArena.releaseLayout(layout);
        }
    }

    private void releaseSubmittedResources() {
        Throwable firstFailure = null;
        for (int i = 0; i < submittedBuffers.size(); i++) {
            WGPUBuffer buffer = submittedBuffers.get(i);
            try {
                if (buffer.isValid()) {
                    buffer.destroyHandle();
                }
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
            try {
                if (buffer.isValid()) {
                    buffer.release();
                }
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
            try {
                buffer.dispose();
            } catch (RuntimeException | Error failure) {
                firstFailure = WGPUCleanup.merge(firstFailure, failure);
            }
        }
        submittedBuffers.clear();
        WGPUCleanup.rethrow(firstFailure);
    }

    private boolean usesOffscreenFrame() {
        return !surfaceCopySrc && configuration.offscreenReadback();
    }

    boolean supportsReadPixelsRgba8() {
        return surfaceCopySrc || usesOffscreenFrame();
    }

    private WGPUTextureView activeColorAttachmentView() {
        ensureFrameTexture();
        return usesOffscreenFrame() ? offscreenColorRenderTextureView : frameTextureView;
    }

    private WGPUTexture readbackTexture() {
        ensureFrameTexture();
        WGPUTexture texture = usesOffscreenFrame() ? offscreenColorTexture : frameTexture;
        if (texture == null || !texture.isValid()) {
            throw new FdxException("WGPU readback texture is not valid");
        }
        return texture;
    }

    private void applyPendingResize() {
        if (!pendingResize) {
            return;
        }
        int resizeWidth = pendingResizeWidth;
        int resizeHeight = pendingResizeHeight;
        pendingResize = false;
        configureSurface(resizeWidth, resizeHeight);
    }

    private void reconfigureSurfaceAfterAcquireFailure() {
        if (pendingResize) {
            applyPendingResize();
        } else if (width > 0 && height > 0) {
            configureSurface(width, height);
        }
    }

    private void debugSurfaceAcquire(WGPUSurfaceGetCurrentTextureStatus status, String action) {
        if (Boolean.getBoolean("libfdx.wgpu.debugSurfaceStatus")) {
            System.err.println("[libfdx-wgpu] surface acquisition " + status
                    + " at " + width + "x" + height + "; " + action);
        }
    }

    private void rollbackTexture(WGPUTexture texture, WGPUTextureView view, boolean disposeView,
            Throwable failure) {
        suppressRollback(failure, () -> {
            WGPUCleanup cleanup = new WGPUCleanup();
            if (view != null) {
                cleanup.run(() -> {
                    if (view.isValid()) {
                        view.release();
                    }
                });
                if (disposeView) {
                    cleanup.run(view::dispose);
                }
            }
            if (texture != null) {
                cleanup.run(() -> {
                    if (texture.isValid()) {
                        texture.destroyHandle();
                    }
                });
                cleanup.run(() -> {
                    if (texture.isValid()) {
                        texture.release();
                    }
                });
                cleanup.run(texture::dispose);
            }
            cleanup.throwIfFailed();
        });
    }

    private void suppressRollback(Throwable failure, Runnable rollback) {
        try {
            rollback.run();
        }
        catch (RuntimeException | Error cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    /**
     * Runs the process events step.
     */
    public void processEvents() {
        if (disposed) {
            return;
        }
        checkDeviceLoss();
        if (initializationStarted && (!ready || configuration.processEventsEachFrame()
                || deviceLostCallback != null || !ownsDevice)) {
            processNativeEvents();
            checkDeviceLoss();
            if (initState != null && initState.error != null) {
                throw new FdxException(initState.error);
            }
            finishInitializationIfReady();
        }
    }

    /**
     * Returns whether ready is enabled or true.
     *
     * @return true if ready is enabled or true; false otherwise
     */
    public boolean isReady() {
        return ready && !disposed && !resourceDomain.isClosed();
    }

    /**
     * Returns the configuration.
     *
     * @return the configuration
     */
    public WGPUConfiguration configuration() {
        return configuration;
    }

    /**
     * Returns the instance.
     *
     * @return the instance
     */
    public WGPUInstance instance() {
        return instance;
    }

    /**
     * Returns the borrowed surface. Do not retain it across window size changes.
     *
     * @return the surface, or null before creation or while suspended on Windows
     */
    public WGPUSurface surface() {
        return surface;
    }

    /**
     * Returns the surface owner.
     *
     * @return the surface owner
     */
    public Object surfaceOwner() {
        return surfaceOwner;
    }

    /**
     * Returns the adapter.
     *
     * @return the adapter
     */
    public WGPUAdapter adapter() {
        return adapter;
    }

    /**
     * Returns the native device.
     *
     * @return the native device
     */
    public WGPUDevice nativeDevice() {
        return device;
    }

    /**
     * Returns the native queue.
     *
     * @return the native queue
     */
    public WGPUQueue nativeQueue() {
        return queue;
    }

    WGPUInstance nativeInstance() {
        return instance;
    }

    private void processNativeEvents() {
        // Native Dawn preparation retires callbacks only after every concurrent event pump
        // has returned. Shared contexts and the background drain use the same domain lock.
        synchronized (resourceDomain) { instance.processEvents(); }
    }

    /**
     * Returns the native surface format.
     *
     * @return the native surface format
     */
    public WGPUTextureFormat nativeSurfaceFormat() {
        return surfaceFormat;
    }

    /**
     * Returns the width.
     *
     * @return the width
     */
    public int width() {
        return width;
    }

    /**
     * Returns the height.
     *
     * @return the height
     */
    public int height() {
        return height;
    }

    WGPUResourceDomain resourceDomain() {
        return resourceDomain;
    }

    // Installed by the browser attachment before initialization; native event pumps retire inline after release.
    void deferCallbackRetirement(Consumer<Runnable> defer) {
        if (initializationStarted) throw new FdxException("Callback dispatch must be set before initialization");
        deferCallbackRetirement = defer;
    }

    void cancelLostDevicePreparation() {
        ready = false;
        if (preparation != null) preparation.close();
    }

    private void checkDeviceLoss() {
        if (resourceDomain.deviceLoss() == null) return;
        resourceDomain.handleDeviceLoss();
        throw resourceDomain.lossException();
    }

    private void retireDeviceLossCallback() {
        if (!nativeDeviceReleased || deviceLostCallback == null) return;
        if (deferCallbackRetirement != null && deviceLossRequested && !deviceLossNotified) return;
        deviceLostCallback.dispose();
        deviceLostCallback = null;
    }

    void initializePreparation(WGPUPreparation value, int workers) {
        requireDeviceUsable("initialize shader preparation");
        value.initialize(this, workers);
        preparation = value;
    }

    WGPUPreparation preparation() { return preparation; }

    WGPUCreationErrors creationErrors() { return creationErrors; }

    WGPUCreationErrors.Scope beginNativeCreation(String operation) {
        return configuration.loaderBackend() == WGPULoaderBackend.WGPU
                && API.getPlatformType() != WGPUPlatformType.WGPU_Web
                ? creationErrors.begin(operation) : null;
    }

    void requireDeviceUsable(String action) {
        if (resourceDomain.deviceLoss() != null) throw resourceDomain.lossException();
        if (disposed || !ready || resourceDomain.isClosed() || initState != null && initState.error != null) {
            throw new FdxException("Cannot " + action + " with an unavailable WGPU context");
        }
    }

    private void requireNotDisposed(String action) {
        if (disposed) {
            throw new FdxException("Cannot " + action + " a disposed WGPU context");
        }
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return WGPUProvider.ID;
    }

    /**
     * Returns the provider-specific representation requested by the caller.
     *
     * @param <T> the value type
     * @return the as
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) this;
    }

    /**
     * Releases resources held by this instance.
     */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        ready = false;
        boolean abandoningFrame = frameStarted && !encoderPending;
        frameStarted = false;
        WGPUCleanup cleanup = new WGPUCleanup();
        if (preparation != null) cleanup.run(preparation::close);
        if (commandEncoder != null) {
            cleanup.run(commandEncoder::dispose);
            commandEncoder = null;
        }
        cleanup.run(recordedResources::releaseAll);
        cleanup.run(this::releaseTextureBindGroups);
        if (surfaceConfigured) {
            surfaceConfigured = false;
            cleanup.run(surface::unconfigure);
        }
        cleanup.run(this::releaseSubmittedResources);
        cleanup.run(this::releaseDepthResources);
        cleanup.run(this::releaseOffscreenDepthResources);
        cleanup.run(this::releaseOffscreenColorResources);
        if (uniformArena != null) {
            cleanup.run(uniformArena::dispose);
            uniformArena = null;
        }
        if (frameCommandBuffer != null) {
            cleanup.run(frameCommandBuffer::dispose);
        }
        if (clearPassEncoder != null) {
            cleanup.run(clearPassEncoder::dispose);
            clearPassEncoder = null;
        }
        if (frameEncoder != null) {
            if (abandoningFrame) {
                cleanup.run(() -> {
                    frameEncoder.release();
                });
            }
            cleanup.run(frameEncoder::dispose);
        }
        if (frameTextureView != null) {
            if (frameTextureAcquired) {
                cleanup.run(() -> {
                    frameTextureView.release();
                });
            }
            cleanup.run(frameTextureView::dispose);
        }
        if (offscreenColorRenderTextureView != null) {
            cleanup.run(offscreenColorRenderTextureView::dispose);
        }
        if (frameTexture != null) {
            if (frameTextureAcquired) {
                cleanup.run(() -> {
                    frameTexture.release();
                });
            }
            cleanup.run(frameTexture::dispose);
        }
        frameTextureAcquired = false;
        if (surface != null) {
            cleanup.run(surface::release);
            cleanup.run(surface::dispose);
        }
        if (surfaceOwner instanceof WGPUAndroidWindow owner) {
            cleanup.run(owner::dispose);
        }
        scratch.dispose(cleanup);
        cleanup.run(() -> resourceDomain.unregisterContext(this));
        cleanup.run(resourceDomain::releaseContext);
        cleanup.throwIfFailed();
    }

    private void releaseOwnedDevice() {
        WGPUCleanup cleanup = new WGPUCleanup();
        cleanup.run(this::releaseInitializationCallbacks);
        if (queue != null) {
            cleanup.run(queue::release);
        }
        if (device != null) {
            if (queue != null) cleanup.run(device::destroyHandle);
            cleanup.run(device::release);
            cleanup.run(device::dispose);
        }
        if (adapter != null) {
            cleanup.run(adapter::release);
            cleanup.run(adapter::dispose);
        }
        if (instance != null) {
            cleanup.run(instance::release);
            cleanup.run(instance::dispose);
        }
        if (errorCallback != null) {
            cleanup.run(errorCallback::dispose);
            errorCallback = null;
        }
        nativeDeviceReleased = true;
        if (deferCallbackRetirement != null) {
            cleanup.run(() -> deferCallbackRetirement.accept(this::retireDeviceLossCallback));
        } else cleanup.run(this::retireDeviceLossCallback);
        cleanup.throwIfFailed();
    }

    /**
     * Returns whether this instance has already been disposed.
     *
     * @return true if disposed is enabled or true; false otherwise
     */
    @Override
    public boolean isDisposed() {
        return disposed;
    }

    /**
     * Represents an init state.
     *
     * @author xpenatan
     */
    private static final class InitState {
        volatile boolean complete;
        volatile String error;

        void fail(String error) {
            if (this.error != null) {
                return;
            }
            this.error = error;
            this.complete = true;
        }
    }

    /**
     * Represents a map state.
     *
     * @author xpenatan
     */
    private static final class MapState {
        volatile boolean complete;
        WGPUMapAsyncStatus status;
        String message;
    }

    private static final class OffscreenDepthResources {
        private final int width;
        private final int height;
        private final int sampleCount;
        private final WGPUTexture texture;
        private final WGPUTextureView view;

        OffscreenDepthResources(int width, int height, int sampleCount,
                WGPUTexture texture, WGPUTextureView view) {
            this.width = width;
            this.height = height;
            this.sampleCount = sampleCount;
            this.texture = texture;
            this.view = view;
        }

        void dispose() {
            WGPUCleanup cleanup = new WGPUCleanup();
            if (view != null) {
                cleanup.run(() -> {
                    if (view.isValid()) {
                        view.release();
                    }
                });
                cleanup.run(view::dispose);
            }
            if (texture != null) {
                cleanup.run(() -> {
                    if (texture.isValid()) {
                        texture.destroyHandle();
                    }
                });
                cleanup.run(() -> {
                    if (texture.isValid()) {
                        texture.release();
                    }
                });
                cleanup.run(texture::dispose);
            }
            cleanup.throwIfFailed();
        }
    }
}
