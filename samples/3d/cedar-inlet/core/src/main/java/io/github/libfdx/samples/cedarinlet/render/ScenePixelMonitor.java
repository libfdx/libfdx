package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.core.FdxFuture;
import io.github.libfdx.core.Logger;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import java.nio.ByteBuffer;

/** Low-rate check of the actual scene and post-process textures. Never waits for a readback. */
public final class ScenePixelMonitor {
    static final int COLUMNS = 64, ROWS = 40, SAMPLES = COLUMNS * ROWS * 16;
    private static final String LABEL = "Cedar visual check";
    // Two adjacent 64x40 grids. Use individual texels because filtering hides black
    // cutouts. Each tile counts 4x4 samples. The high bit marks a completed draw.
    static final String SHADER = ScenePixelCheck.PROBE_INPUTS + """
            @fragment fn fragmentMain(@builtin(position) p:vec4f)->@location(0) vec4f {
                let outputStage=p.x>=64.;
                let tile=floor(p.xy)-vec2f(select(0.,64.,outputStage),0.);
                let size=vec2f(textureDimensions(imageA,0));
                var counts=vec3f(128.,0.,0.);
                for(var y=0;y<4;y++){
                    for(var x=0;x<4;x++){
                        let uv=(tile*4.+vec2f(f32(x)+.5,f32(y)+.5))/vec2f(256.,160.);
                        let at=vec2i(uv*size);
                        var value:vec4f;
                        if(outputStage){value=textureLoad(imageB,at,0);}
                        else{value=textureLoad(imageA,at,0);}
                        if(invalid(value.rgb)){counts.x+=1.;}
                        else if(max(value.r,max(value.g,value.b))<=.0001){counts.y+=1.;}
                        else if(!outputStage && all(abs(value-vec4f(.018,.025,.03,1.))<vec4f(.00004))){counts.z+=1.;}
                    }
                }
                return vec4f(counts/255.,1.);
            }
            """;

    private ShaderModule shader;
    private RenderPipeline pipeline;
    private FdxFuture<ByteBuffer> pending;
    private String context;
    private boolean daylight, failed;
    private int width, height;
    private float delay = 1;
    private Finding previous, reported;

    /** Forget evidence across camera cuts and ineligible frames. The provider still owns any in-flight copy. */
    public void reset() {
        context = null;
        previous = reported = null;
        delay = 1;
    }

    public boolean due(float dt, Logger logger) {
        if (failed) return false;
        if (pending != null) {
            if (!pending.isDone()) return false;
            try {
                var pixels = pending.get();
                if (context != null) {
                    var alert = check(pixels, daylight);
                    // The browser sends each line of stderr as a separate console error.
                    if (alert != null)
                        logger.error(LABEL + " / " + alert.describe(width, height)
                                + " / Press P over the region for pass comparisons / " + context.replace('\n', ' '));
                }
            } catch (RuntimeException error) {
                disable(logger, error);
                return false;
            } finally {
                pending = null;
                context = null;
            }
        }
        delay -= dt;
        return delay <= 0;
    }

    /** Submit last, after presentation has been recorded. Only call when due and async readback is supported. */
    public void sample(GraphicsFrame frame, GraphicsDevice device, Texture scene, Texture output,
            boolean daylight, String context, Logger logger) {
        try {
            if (pipeline == null) {
                shader = device.createShaderModule(ShaderModuleDescriptor.wgsl(LABEL, SHADER));
                pipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                        .label(LABEL).sampledTextureCount(2).depthTestEnabled(false).depthWriteEnabled(false));
            }
            width = scene.width();
            height = scene.height();
            if (width != output.width() || height != output.height())
                throw new IllegalStateException("Mismatched scene and output sizes");
            this.context = context;
            this.daylight = daylight;
            delay = 2;
            pending = frame.readOffscreenRgba8Async(COLUMNS * 2, ROWS, target -> {
                var pass = frame.commandEncoder().beginRenderPass(new RenderPassDescriptor().label(LABEL)
                        .colorAttachment(target).colorLoadOp(LoadOp.clear(0, 0, 0, 0)).colorStoreOp(StoreOp.store()));
                try {
                    pass.setPipeline(pipeline);
                    pass.setTextureBinding(0, 0, scene);
                    pass.setTextureBinding(0, 1, output);
                    pass.draw(3, 1, 0, 0);
                } finally {
                    pass.end();
                }
            });
        } catch (RuntimeException error) {
            disable(logger, error);
        }
    }

    private void disable(Logger logger, RuntimeException error) {
        failed = true;
        String message = error.toString().replace('\n', ' ');
        logger.error(LABEL + " disabled. " + message.substring(0, Math.min(300, message.length())));
    }

    public void dispose() {
        if (pipeline != null) pipeline.dispose();
        if (shader != null) shader.dispose();
    }

    enum Kind { INVALID, BLACK, CLEAR }

    record Finding(Kind kind, boolean output, int count, int tile) {
        boolean same(Finding other) {
            return other != null && other.kind == kind && other.output == output;
        }

        String describe(int width, int height) {
            String reason = switch (kind) {
                case INVALID -> "Non-finite RGB";
                case BLACK -> "Suspected black rendering in two samples";
                case CLEAR -> "Suspected uncovered background in two samples";
            };
            int x = (2 * (tile % COLUMNS) + 1) * width / (2 * COLUMNS);
            int y = (2 * (tile / COLUMNS) + 1) * height / (2 * ROWS);
            return reason + " / " + (output ? "after post-processing" : "raw scene") + " / " + count + "/" + SAMPLES
                    + " points, peak tile near " + x + "," + y + " from top left";
        }

    }

    // Require repeated evidence for plausible colors. Small dark shadows are common.
    // At night or indoors only an almost black frame qualifies. Invalid RGB is always actionable.
    Finding check(ByteBuffer pixels, boolean daylight) {
        if (pixels.remaining() != COLUMNS * 2 * ROWS * 4) throw new IllegalStateException("Incomplete pixel counts");
        Finding raw = scan(pixels, false, daylight);
        Finding output = scan(pixels, true, daylight);
        Finding current = raw;
        if (raw == null || (raw.kind != Kind.INVALID && output != null && output.kind == Kind.INVALID)) current = output;
        if (current == null) {
            previous = reported = null;
            return null;
        }
        boolean confirmed = current.kind == Kind.INVALID || current.same(previous);
        previous = current;
        if (!confirmed || current.same(reported)) return null;
        reported = current;
        return current;
    }

    private static Finding scan(ByteBuffer pixels, boolean output, boolean daylight) {
        int bad = 0, black = 0, clear = 0;
        int peakBad = 0, peakBlack = 0, peakClear = 0, badAt = 0, blackAt = 0, clearAt = 0;
        for (int row = 0; row < ROWS; row++) {
            int offset = pixels.position() + ((ROWS - 1 - row) * 2 + (output ? 1 : 0)) * COLUMNS * 4;
            for (int col = 0; col < COLUMNS; col++, offset += 4) {
                int r = (pixels.get(offset) & 255) - 128;
                int g = pixels.get(offset + 1) & 255;
                int b = pixels.get(offset + 2) & 255;
                if (r < 0 || r + g + b > 16 || (pixels.get(offset + 3) & 255) != 255)
                    throw new IllegalStateException("Invalid or missing pixel counts");
                bad += r;
                black += g;
                clear += b;
                int tile = row * COLUMNS + col;
                if (r > peakBad) { peakBad = r; badAt = tile; }
                if (g > peakBlack) { peakBlack = g; blackAt = tile; }
                if (b > peakClear) { peakClear = b; clearAt = tile; }
            }
        }
        if (bad > 0) return new Finding(Kind.INVALID, output, bad, badAt);
        if (black > (daylight ? SAMPLES / 200 : SAMPLES * 95 / 100))
            return new Finding(Kind.BLACK, output, black, blackAt);
        if (daylight && !output && clear > SAMPLES / 200) return new Finding(Kind.CLEAR, false, clear, clearAt);
        return null;
    }

}
