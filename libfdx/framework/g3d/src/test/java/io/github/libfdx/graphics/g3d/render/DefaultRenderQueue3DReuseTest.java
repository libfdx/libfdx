package io.github.libfdx.graphics.g3d.render;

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
import io.github.libfdx.graphics.g3d.material.MaterialAlphaMode;
import io.github.libfdx.graphics.g3d.model.MeshPart;
import io.github.libfdx.graphics.mesh.Mesh;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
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
import static org.junit.jupiter.api.Assertions.assertSame;

public final class DefaultRenderQueue3DReuseTest {
    private static final ProviderId PROVIDER_ID = ProviderId.of("queue-test");

    @Test
    void repeatedOpaqueSortPreservesOrderAndAccessorIdentity() {
        assertRepeatedSorting(false);
    }

    @Test
    void repeatedBlendedSortPreservesOrderAndAccessorIdentity() {
        assertRepeatedSorting(true);
    }

    private void assertRepeatedSorting(boolean blended) {
        DefaultRenderQueue3D queue = new DefaultRenderQueue3D();
        Mesh mesh = new Mesh(new FakeGraphicsContext(), "queue-mesh", Mesh.POSITION_COLOR_LAYOUT,
                new float[] {
                        0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f,
                        1.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f,
                        0.0f, 1.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f
                }, 3, BoundingBox.empty());
        for (int i = 63; i >= 0; i--) {
            Material material = new Material(String.format("material-%02d", i))
                    .alphaMode(blended ? MaterialAlphaMode.BLEND : MaterialAlphaMode.OPAQUE);
            queue.add(new Renderable3D(new MeshPart(mesh, 0, 3), material,
                    new Matrix4().setToTranslation(0.0f, 0.0f, i - 63.0f),
                    BoundingBox.empty()));
        }
        Camera camera = new Camera();
        queue.sort(camera);
        assertEquals("material-00", queue.get(0).material().id());
        assertEquals("material-63", queue.get(63).material().id());
        assertSame(queue.renderables(), queue.renderables());
        assertSame(Mesh.POSITION_COLOR_LAYOUT.attribute(0), Mesh.POSITION_COLOR_LAYOUT.attribute(0));

        var renderables = queue.renderables();
        var attribute = Mesh.POSITION_COLOR_LAYOUT.attribute(0);
        for (int i = 0; i < 2_000; i++) {
            queue.sort(camera);
            assertEquals("material-00", queue.get(0).material().id());
            assertEquals("material-63", queue.get(63).material().id());
            assertEquals(64, queue.renderables().size());
            assertSame(renderables, queue.renderables());
            assertSame(attribute, Mesh.POSITION_COLOR_LAYOUT.attribute(0));
        }
        mesh.dispose();
    }

    public static final class FakeGraphicsContext implements GraphicsContext {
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
            throw new UnsupportedOperationException();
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
}
