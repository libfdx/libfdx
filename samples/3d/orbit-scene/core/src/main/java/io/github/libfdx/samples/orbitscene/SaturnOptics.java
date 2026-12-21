package io.github.libfdx.samples.orbitscene;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.animation.DefaultModelInstance;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** The haze and rings use the same light, oblate planet and radial optical-density profile. */
final class SaturnOptics implements Disposable {
    private static final float INNER = 1.72f, OUTER = 3.52f;
    private static final int STRIDE = 33 * Float.BYTES;
    private static final int[] CORNERS = {-1, -1, 1, -1, 1, 1, -1, -1, 1, 1, -1, 1};
    private final GraphicsContext graphics;
    private final Texture profile;
    private final ByteBuffer bytes = ByteBuffer.allocateDirect(12 * STRIDE).order(ByteOrder.nativeOrder());
    private final FloatBuffer data = bytes.asFloatBuffer();
    private final ShaderModule shader;
    private final RenderPipelineDescriptor descriptor;
    private final float[] satellites = new float[12];
    private RenderPipeline pipeline;
    private Buffer vertices;

    SaturnOptics(GraphicsContext graphics, String source, Texture profile) {
        this.graphics = graphics;
        this.profile = profile;
        shader = graphics.device().createShaderModule(ShaderModuleDescriptor.wgsl("Saturn optics", source));
        try {
            VertexLayout layout = VertexLayout.of(STRIDE, VertexAttribute.of(0, VertexFormat.FLOAT32X4, 0),
                    VertexAttribute.of(1, VertexFormat.FLOAT32X3, 16), VertexAttribute.of(2, VertexFormat.FLOAT32X3, 28),
                    VertexAttribute.of(3, VertexFormat.FLOAT32X4, 40), VertexAttribute.of(4, VertexFormat.FLOAT32X4, 56),
                    VertexAttribute.of(5, VertexFormat.FLOAT32X3, 72), VertexAttribute.of(6, VertexFormat.FLOAT32X4, 84),
                    VertexAttribute.of(7, VertexFormat.FLOAT32X4, 100), VertexAttribute.of(8, VertexFormat.FLOAT32X4, 116));
            descriptor = RenderPipelineDescriptor.shader(shader, graphics.surfaceFormat())
                    .label("Saturn atmosphere and rings").sampledTextureCount(1).vertexLayout(layout)
                    .depthTestEnabled(true).depthWriteEnabled(false);
            vertices = graphics.device().createBuffer(BufferDescriptor.vertex("Saturn optical layers", bytes.capacity()));
        } catch (RuntimeException | Error failure) {
            dispose();
            throw failure;
        }
    }

    void update(Camera camera, Vector3 pole, Vector3 light, float radius, float polarRatio, DefaultModelInstance[] moons) {
        for (int i = 0; i < moons.length; i++) {
            Matrix4 m = moons[i].transform();
            float x = m.get(0, 0), y = m.get(1, 0), z = m.get(2, 0);
            for (int j = 0; j < 3; j++) satellites[i * 4 + j] = m.get(j, 3);
            satellites[i * 4 + 3] = (float) Math.sqrt(x * x + y * y + z * z);
        }
        Matrix4 view = camera.view(), projection = camera.combined();
        float vertical = (float) Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        float horizontal = vertical * camera.viewportWidth() / camera.viewportHeight();
        // The orbit camera looks at the origin. Restrict atmospheric sampling to the apparent disk.
        float outer = radius * 1.03f, distance = camera.position().length();
        float extent = outer / (float) Math.sqrt(distance * distance - outer * outer);
        float sx = Math.min(1, extent / horizontal), sy = Math.min(1, extent / vertical);
        data.clear();
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < CORNERS.length; i += 2) {
                int u = CORNERS[i], v = CORNERS[i + 1];
                if (layer == 0) {
                    float x = u * sx, y = v * sy;
                    data.put(x).put(y).put(camera.clipDepthRange().nearPlaneDepth()).put(1);
                    float dx = x * horizontal, dy = y * vertical;
                    data.put(camera.direction().x() + dx * view.get(0, 0) + dy * view.get(1, 0));
                    data.put(camera.direction().y() + dx * view.get(0, 1) + dy * view.get(1, 1));
                    data.put(camera.direction().z() + dx * view.get(0, 2) + dy * view.get(1, 2));
                } else {
                    // One quad in the physical ring plane gives a continuous radial profile and correct fragment depth.
                    float x = OUTER * u * pole.y(), y = OUTER * u * -pole.x(), z = OUTER * v;
                    for (int row = 0; row < 4; row++) {
                        data.put(projection.get(row, 0) * x + projection.get(row, 1) * y
                                + projection.get(row, 2) * z + projection.get(row, 3));
                    }
                    data.put(x).put(y).put(z);
                }
                data.put(camera.position().x()).put(camera.position().y()).put(camera.position().z());
                data.put(pole.x()).put(pole.y()).put(pole.z()).put(radius);
                data.put(-light.x()).put(-light.y()).put(-light.z()).put(polarRatio);
                data.put(INNER).put(OUTER).put(layer);
                data.put(satellites);
            }
        }
        bytes.clear();
        graphics.device().writeBuffer(vertices, bytes);
    }

    void drawAtmosphere(RenderPass pass) {
        draw(pass, 0);
    }

    void drawRings(RenderPass pass) {
        draw(pass, 6);
    }

    private void draw(RenderPass pass, int first) {
        if (pipeline == null) {
            pipeline = graphics.device().createRenderPipeline(descriptor.renderTargetLayout(pass.compatibility().targetLayout()));
        }
        pass.setPipeline(pipeline);
        pass.setTexture(0, profile);
        pass.setVertexBuffer(vertices);
        pass.draw(6, 1, first, 0);
    }

    @Override
    public void dispose() {
        if (vertices != null) vertices.dispose();
        if (pipeline != null) pipeline.dispose();
        if (!shader.isDisposed()) shader.dispose();
    }

    @Override
    public boolean isDisposed() {
        return shader.isDisposed();
    }

}
