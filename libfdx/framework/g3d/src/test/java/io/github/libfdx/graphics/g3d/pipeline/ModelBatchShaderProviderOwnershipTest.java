package io.github.libfdx.graphics.g3d.pipeline;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.animation.Renderable3D;
import io.github.libfdx.graphics.g3d.material.Material;
import io.github.libfdx.graphics.g3d.model.MeshPart;
import io.github.libfdx.graphics.g3d.shader.Shader3D;
import io.github.libfdx.graphics.g3d.shader.ShaderProvider3D;
import io.github.libfdx.graphics.mesh.Mesh;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderLanguage;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.spatial.BoundingBox;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ModelBatchShaderProviderOwnershipTest {
    private static final ProviderId PROVIDER_ID = ProviderId.of("model-batch-ownership-test");

    @Test
    void optionalCullingUsesFlushCameraAndTransformsBeforeShaderSelection() {
        var graphics=new FakeGraphicsContext();var provider=new CountingShaderProvider();
        var batch=new ModelBatch(graphics,new ModelBatchConfig().shaderProvider(provider));
        Mesh mesh=Mesh.coloredTriangle(graphics,"culling");
        var transform=new Matrix4().setToTranslation(100,0,-3);
        var renderable=new Renderable3D(new MeshPart(mesh,0,3),new Material("culling"),transform,BoundingBox.empty());
        var camera=new Camera().viewport(4,4).position(0,0,0);var pass=new FakeRenderPass();
        batch.begin(pass,camera);batch.render(renderable);batch.end();assertEquals(1,provider.shaderRequestCount);
        batch.frustumCulling(true);batch.begin(pass,camera);batch.render(renderable);
        assertThrows(FdxException.class,()->batch.frustumCulling(false));
        batch.end();assertEquals(1,batch.lastFlushCulledCount());assertEquals(0,batch.lastFlushVisibleCount());
        assertEquals(1,provider.shaderRequestCount);
        batch.begin(pass,camera);batch.render(renderable);transform.setToTranslation(0,0,-3);batch.end();
        assertEquals(0,batch.lastFlushCulledCount());assertEquals(1,batch.lastFlushVisibleCount());assertEquals(2,provider.shaderRequestCount);
        batch.begin(pass,camera);batch.render(renderable);camera.position(100,0,0);batch.end();
        assertEquals(1,batch.lastFlushCulledCount());assertEquals(2,provider.shaderRequestCount);
        batch.dispose();mesh.dispose();
    }

    @Test
    void failedFlushEndsShaderClearsQueuedWorkAndAllowsTheNextFrame() {
        var graphics = new FakeGraphicsContext(); var provider = new CountingShaderProvider();
        var batch = new ModelBatch(graphics,new ModelBatchConfig().shaderProvider(provider));
        Mesh mesh = Mesh.coloredTriangle(graphics,"failure cleanup");
        var renderable = new Renderable3D(new MeshPart(mesh,0,3),new Material("failure cleanup"),Matrix4.IDENTITY,BoundingBox.empty());
        var pass = new FakeRenderPass(); var camera = new Camera();
        provider.shader.failure = new FdxException("Injected shader failure");
        batch.begin(pass,camera); batch.render(renderable);
        var error = assertThrows(FdxException.class,batch::end);
        assertTrue(error == provider.shader.failure); assertEquals(1,provider.shader.endCount);
        provider.shader.failure = null;
        batch.shaderProvider(provider); // No stale drawing/frame state.
        batch.begin(pass,camera); batch.end();
        assertEquals(1,provider.shader.renderCount); // Failed queued work was discarded.
        batch.begin(pass,camera); batch.render(renderable); batch.end();
        assertEquals(2,provider.shader.renderCount); assertEquals(2,provider.shader.endCount);
        batch.dispose(); mesh.dispose(); assertEquals(0,provider.disposeCount);
    }

    @Test
    void disposesOwnedDefaultAfterReplacementWithoutDisposingBorrowedReplacement() {
        FakeGraphicsContext graphics = new FakeGraphicsContext();
        ModelBatch batch = new ModelBatch(graphics);
        CountingShaderProvider replacement = new CountingShaderProvider();

        assertEquals(1, graphics.device.shaderModuleCount);
        assertFalse(graphics.device.shaderModule.isDisposed());

        batch.shaderProvider(replacement);
        assertFalse(graphics.device.shaderModule.isDisposed());
        assertEquals(0, replacement.disposeCount);

        batch.dispose();
        batch.dispose();

        assertTrue(graphics.device.shaderModule.isDisposed());
        assertEquals(1, graphics.device.shaderModule.disposeCount);
        assertEquals(0, replacement.disposeCount);
    }

    @Test
    void neverDisposesConfiguredOrReplacementBorrowedProviders() {
        FakeGraphicsContext graphics = new FakeGraphicsContext();
        CountingShaderProvider configured = new CountingShaderProvider();
        CountingShaderProvider replacement = new CountingShaderProvider();
        ModelBatch batch = new ModelBatch(graphics,
                new ModelBatchConfig().shaderProvider(configured));

        assertEquals(0, graphics.device.shaderModuleCount);
        batch.shaderProvider(replacement);
        assertEquals(0, configured.disposeCount);
        assertEquals(0, replacement.disposeCount);

        batch.dispose();

        assertEquals(0, configured.disposeCount);
        assertEquals(0, replacement.disposeCount);
    }

    @Test
    void rejectsReplacementWhileDrawingAndKeepsPendingWorkOnTheOriginalProvider() {
        FakeGraphicsContext graphics = new FakeGraphicsContext();
        CountingShaderProvider original = new CountingShaderProvider();
        CountingShaderProvider replacement = new CountingShaderProvider();
        ModelBatch batch = new ModelBatch(graphics,
                new ModelBatchConfig().shaderProvider(original));
        Mesh mesh = Mesh.coloredTriangle(graphics, "provider replacement");
        Renderable3D renderable = new Renderable3D(
                new MeshPart(mesh, 0, 3),
                new Material("provider replacement"),
                Matrix4.IDENTITY,
                BoundingBox.empty());
        FakeRenderPass pass = new FakeRenderPass();
        Camera camera = new Camera();

        batch.begin(pass, camera);
        batch.render(renderable);

        assertThrows(FdxException.class, () -> batch.shaderProvider(replacement));

        batch.end();
        assertEquals(1, original.shaderRequestCount);
        assertEquals(1, original.shader.renderCount);
        assertEquals(0, replacement.shaderRequestCount);

        batch.shaderProvider(replacement);
        batch.begin(pass, camera);
        batch.render(renderable);
        batch.end();

        assertEquals(1, replacement.shaderRequestCount);
        assertEquals(1, replacement.shader.renderCount);

        batch.dispose();
        mesh.dispose();
        assertEquals(0, original.disposeCount);
        assertEquals(0, replacement.disposeCount);
    }

    private static final class CountingShaderProvider implements ShaderProvider3D, Disposable {
        private final CountingShader shader = new CountingShader();
        private int shaderRequestCount;
        private int disposeCount;

        @Override
        public Shader3D shader(Renderable3D renderable, RenderContext3D context) {
            shaderRequestCount++;
            return shader;
        }

        @Override
        public void dispose() {
            disposeCount++;
        }

        @Override
        public boolean isDisposed() {
            return disposeCount > 0;
        }
    }

    private static final class CountingShader implements Shader3D {
        private int renderCount;
        private int endCount;
        private FdxException failure;
        private boolean disposed;

        @Override
        public boolean canRender(Renderable3D renderable) {
            return true;
        }

        @Override
        public void begin(RenderContext3D context) {
        }

        @Override
        public void render(Renderable3D renderable) {
            renderCount++;
            if (failure != null) throw failure;
        }

        @Override
        public void end() {
            endCount++;
        }

        @Override
        public void dispose() {
            disposed = true;
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }
    }

    private static final class FakeGraphicsContext implements GraphicsContext {
        private final FakeGraphicsDevice device = new FakeGraphicsDevice();

        @Override
        public GraphicsDevice device() {
            return device;
        }

        @Override
        public TextureFormat surfaceFormat() {
            return TextureFormat.RGBA8_UNORM;
        }

        @Override
        public GraphicsFrame currentFrame() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void clear(float red, float green, float blue, float alpha) {
        }

        @Override
        public ProviderId providerId() {
            return PROVIDER_ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T)this;
        }
    }

    private static final class FakeGraphicsDevice implements GraphicsDevice {
        private FakeShaderModule shaderModule;
        private int shaderModuleCount;

        @Override
        public Buffer createBuffer(BufferDescriptor descriptor) {
            return new FakeBuffer(descriptor.size(), descriptor.usage());
        }

        @Override
        public void writeBuffer(Buffer buffer, ByteBuffer data) {
        }

        @Override
        public Texture createTexture(TextureDescriptor descriptor) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void writeTexture(Texture texture, ByteBuffer data) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ShaderModule createShaderModule(ShaderModuleDescriptor descriptor) {
            shaderModule = new FakeShaderModule();
            shaderModuleCount++;
            return shaderModule;
        }

        @Override
        public RenderPipeline createRenderPipeline(RenderPipelineDescriptor descriptor) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ProviderId providerId() {
            return PROVIDER_ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T)this;
        }
    }

    private static final class FakeShaderModule implements ShaderModule {
        private int disposeCount;

        @Override
        public ShaderLanguage language() {
            return ShaderLanguage.WGSL;
        }

        @Override
        public ProviderId providerId() {
            return PROVIDER_ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T)this;
        }

        @Override
        public void dispose() {
            disposeCount++;
        }

        @Override
        public boolean isDisposed() {
            return disposeCount > 0;
        }
    }

    private static final class FakeBuffer implements Buffer {
        private final int size;
        private final BufferUsage usage;
        private boolean disposed;

        FakeBuffer(int size, BufferUsage usage) {
            this.size = size;
            this.usage = usage;
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public BufferUsage usage() {
            return usage;
        }

        @Override
        public ProviderId providerId() {
            return PROVIDER_ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T)this;
        }

        @Override
        public void dispose() {
            disposed = true;
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }
    }

    private static final class FakeRenderPass implements RenderPass {
        @Override
        public void setPipeline(RenderPipeline pipeline) {
        }

        @Override
        public void setVertexBuffer(Buffer buffer) {
        }

        @Override
        public void setTexture(int slot, Texture texture) {
        }

        @Override
        public void draw(int vertexCount, int instanceCount, int firstVertex, int firstInstance) {
        }

        @Override
        public void end() {
        }

        @Override
        public ProviderId providerId() {
            return PROVIDER_ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T)this;
        }
    }
}
