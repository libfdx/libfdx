package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import java.nio.ByteBuffer;

/** Checks actual packed geometry, camera culling and LOD offsets before committing the first layer. */
public final class SceneryCheck {
    private static final int SIZE = 32;
    private static final String SHADER = """
            struct View { projection:mat4x4f };
            @group(0) @binding(0) var<uniform> view:View;
            struct Pixel { @builtin(position) clip:vec4f, @location(0) data:vec2f };
            @vertex fn vertexMain(@location(0) p:vec3f, @location(1) n:vec4f,
                                  @location(2) uv:vec2f, @location(3) paint:vec4f)->Pixel {
                return Pixel(view.projection*vec4f(p,1.),n.xy*paint.xy+fract(uv));
            }
            @fragment fn fragmentMain(pixel:Pixel)->@location(0) vec4f {
                return vec4f(1.,pixel.data,1.);
            }
            """;

    private SceneryCheck() {}

    public record Result(int nearVertices, int farVertices, int nearPixels, int farPixels) {
        public boolean visible() {
            // The cabin roof spans much of either 32x32 view. Allow for rasterization and LOD differences.
            return nearPixels >= 32 && farPixels >= 32;
        }

        public String describe() {
            return "vertices " + nearVertices + "/" + farVertices + ", pixels " + nearPixels + "/" + farPixels;
        }

    }

    /** Consumes the loading frame. Check both full and reduced geometry without depending on any material. */
    public static Result checkDock(GraphicsDevice device, GraphicsFrame frame, SceneryCells dock) {
        var shader = device.createShaderModule(ShaderModuleDescriptor.wgsl("Cedar scenery check", SHADER));
        try {
            var pipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                    .label("Cedar scenery check").vertexLayout(SceneryMesh.VERTICES)
                    .depthTestEnabled(false).depthWriteEnabled(false));
            try {
                var layout = shader.reflection().requireBinding(0, 0).bufferLayout();
                var projection = layout.requireHandle("projection");
                var parameters = ShaderParameterBlock.allocate(layout);
                var camera = new Camera().projection(CameraProjection.PERSPECTIVE).nearFar(.18f, 22000)
                        .viewport(SIZE, SIZE);
                float[] matrix = new float[16];
                int[] vertices = new int[2];
                ByteBuffer pixels = frame.readOffscreenRgba8(SIZE * 2, SIZE, target -> {
                    var pass = frame.commandEncoder().beginRenderPass(new RenderPassDescriptor().label("Cedar scenery check")
                            .colorAttachment(target).colorLoadOp(LoadOp.clear(0, 0, 0, 1)).colorStoreOp(StoreOp.store()));
                    try {
                        pass.setPipeline(pipeline);
                        for (int i = 0; i < 2; i++) {
                            // Look down at the same roof from both sides of the dock's 18 m LOD threshold.
                            camera.position(-7, i == 0 ? 12 : 85, -6).up(0, 0, -1).lookAt(-7, 0, -6)
                                    .fieldOfView(i == 0 ? 62 : 9).update();
                            camera.combined().copyValues(matrix, 0);
                            parameters.setFloatMatrix(projection, matrix, 0);
                            pass.setViewport(i * SIZE, 0, SIZE, SIZE);
                            pass.setParameterBlock(0, 0, parameters);
                            dock.draw(pass, camera, false, false, 0, 0, 0);
                            vertices[i] = dock.lastElements();
                        }
                    } finally {
                        pass.end();
                    }
                });
                return result(pixels, vertices[0], vertices[1]);
            } finally {
                pipeline.dispose();
            }
        } finally {
            shader.dispose();
        }
    }

    static Result result(ByteBuffer pixels, int near, int far) {
        if (pixels.remaining() != 2 * SIZE * SIZE * 4)
            throw new IllegalStateException("Incomplete Cedar scenery readback");
        int left = 0, right = 0;
        for (int i = 0; i < 2 * SIZE * SIZE; i++) {
            if ((pixels.get(pixels.position() + 4 * i) & 255) < 250) continue;
            if (i % (2 * SIZE) < SIZE) left++;
            else right++;
        }
        return new Result(near, far, left, right);
    }

}
