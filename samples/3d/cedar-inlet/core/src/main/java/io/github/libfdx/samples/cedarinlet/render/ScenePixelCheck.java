package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import java.nio.ByteBuffer;
import java.util.function.BiConsumer;

/** One user-requested check of the live eye. Replays share the camera, simulation, shadows and reflection. */
public final class ScenePixelCheck {
    public record Result(String status, String treeStatus, String report, boolean error) {

        public static Result unavailable(String message) {
            return new Result(message, null, message, false);
        }

    }

    public enum View {
        CONTROL("Repeat unchanged"),
        WATER_DEPTH("Skip water depth"),
        NEEDLE_DEPTH("Skip needle depth"),
        WATER("Omit water"),
        NEEDLES("Omit mesh needles"),
        CARDS("Omit tree cards"),
        RESOLVED("After relief/contacts"),
        OUTPUT("After post-processing"),
        BACKDROP("Cached background");

        final String label;

        View(String label) {
            this.label = label;
        }

    }

    private static final int TILE = 8;
    // A 3x3 grid keeps both readback dimensions below the size of the scene.
    private static final int GRID = 3;
    // Use integer bits to inspect stored half/float values before arithmetic or color conversion.
    static final String PROBE_INPUTS = """
            @group(0) @binding(0) var imageA:texture_2d<f32>;
            @group(0) @binding(1) var imageB:texture_2d<f32>;
            @vertex fn vertexMain(@builtin(vertex_index) i:u32)->@builtin(position) vec4f {
                let corner=vec2f(f32((i<<1u)&2u),f32(i&2u));
                return vec4f(corner*2.-1.,0.,1.);
            }
            fn invalid(rgb:vec3f)->bool {
                return any((bitcast<vec3u>(rgb)&vec3u(0x7f800000u))==vec3u(0x7f800000u));
            }
            """;
    static final String SHADER = PROBE_INPUTS + """
            @fragment fn fragmentMain(@builtin(position) p:vec4f)->@location(0) vec4f {
                let size=vec2i(textureDimensions(imageA,0));
                // Avoid signed integer division guards that use integer mix on GLSL ES 3.00.
                let tiles=ceil(vec2f(size)*.125);
                let slot=floor(p.xy/tiles);
                let block=vec2i(p.xy-slot*tiles)*8;
                // Mark every written tile so a failed draw cannot look like a clean frame.
                var counts=vec3f(128.,0.,0.);
                for(var y=0;y<8;y++){
                    for(var x=0;x<8;x++){
                        let at=block+vec2i(x,y);
                        if(any(at>=size)){continue;}
                        let a=textureLoad(imageA,at,0);
                        let b=textureLoad(imageB,at,0).rgb;
                        let bad=invalid(a.rgb);
                        let dark=max(a.r,max(a.g,a.b))<.004;
                        let clear=all(abs(a-vec4f(.018,.025,.03,1.))<vec4f(.0021));
                        let luma=vec3f(.2126,.7152,.0722);
                        let light=dot(a.rgb,luma);
                        let brighter=dot(b,luma)>max(light*2.,light+.025);
                        // Only the control and depth-only changes should preserve all shading.
                        // Removing an object or resolving contact shadows changes real lighting.
                        let suspect=dark || clear || (slot.y==0. && light<.12);
                        let lift=!invalid(b) && (bad || (suspect && brighter));
                        // Last tile set is the reprojected background by itself. The scratch
                        // clear is above the dark threshold so uncovered sky cannot match.
                        let same=(bad && invalid(b)) || (dark && !bad && all(a.rgb==b));
                        // Boolean select can lower to an unsupported mix overload on GLSL ES 3.00.
                        let background=all(slot==vec2f(2.));
                        let found=(background && same) || (!background && lift);
                        counts+=vec3f(select(0.,1.,bad),select(0.,1.,(dark || clear) && !bad),select(0.,1.,found));
                    }
                }
                // Alpha must stay opaque even on backends with fixed alpha blending.
                return vec4f(counts/255.,1.);
            }
            """;

    private ScenePixelCheck() {
    }

    /** Records only offscreen work. The caller ends the replay pass. Successful readback consumes this frame. */
    public static Result inspect(GraphicsDevice device, GraphicsFrame frame, Texture raw, Texture resolved, Texture output,
            boolean water, boolean waterDepth, boolean trees, boolean needleDepth, boolean cached, int pointerX, int pointerY,
            BiConsumer<RenderPass, View> replay) {
        if (!frame.supportsOffscreenReadback()) return Result.unavailable("Pixel readback unavailable on this provider.");
        int width = raw.width(), height = raw.height();
        if (resolved.width() != width || resolved.height() != height || output.width() != width || output.height() != height)
            return Result.unavailable("Pixel check unavailable for mismatched scene sizes.");
        int columns = (width + TILE - 1) / TILE, rows = (height + TILE - 1) / TILE;
        View[] views = View.values();
        boolean[] active = {true, waterDepth, needleDepth, water, trees, trees, resolved != raw, true, cached};
        var shader = device.createShaderModule(ShaderModuleDescriptor.wgsl("Cedar pixel check", SHADER));
        try {
            var pipeline = device.createRenderPipeline(RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                    .label("Cedar pixel check").sampledTextureCount(2).depthTestEnabled(false).depthWriteEnabled(false));
            try {
                var scratch = new OffscreenTarget(device, raw.format(), TextureFormat.DEPTH32_FLOAT, 1, TextureFilter.LINEAR);
                try {
                    scratch.clearColor(.018f, .025f, .03f, 1).resize(width, height);
                    ByteBuffer counts = frame.readOffscreenRgba8(columns * GRID, rows * GRID, target -> {
                        var descriptor = new RenderPassDescriptor().label("Cedar pixel counts").colorAttachment(target)
                                .colorLoadOp(LoadOp.clear(0, 0, 0, 0)).colorStoreOp(StoreOp.store());
                        for (View view : views) {
                            if (!active[view.ordinal()]) continue;
                            Texture a = raw, b = scratch.color();
                            if (view == View.OUTPUT) {
                                a = output;
                                b = resolved;
                            } else if (view == View.RESOLVED) {
                                a = resolved;
                                b = raw;
                            } else {
                                replay.accept(scratch.begin(frame, true), view);
                            }
                            var pass = frame.commandEncoder().beginRenderPass(descriptor);
                            try {
                                pass.setViewport(view.ordinal() % GRID * columns, band(view, scratch.origin()) * rows, columns, rows);
                                pass.setPipeline(pipeline);
                                pass.setTextureBinding(0, 0, a);
                                pass.setTextureBinding(0, 1, b);
                                pass.draw(3, 1, 0, 0);
                            } finally {
                                pass.end();
                            }
                            descriptor.colorLoadOp(LoadOp.load());
                        }
                    });
                    return summarize(counts, width, height, active, scratch.origin(), pointerX, pointerY);
                } finally {
                    scratch.dispose();
                }
            } finally {
                pipeline.dispose();
            }
        } finally {
            shader.dispose();
        }
    }

    // Viewports and readback start at the bottom. The fragment shader identifies its
    // comparison from the native pixel position, which starts at the top on WebGPU.
    static int band(View view, TextureOrigin origin) {
        int row = view.ordinal() / GRID;
        return origin == TextureOrigin.TOP_LEFT ? GRID - 1 - row : row;
    }

    static Result summarize(ByteBuffer pixels, int width, int height, boolean[] active, TextureOrigin origin,
            int pointerX, int pointerY) {
        int columns = (width + TILE - 1) / TILE, rows = (height + TILE - 1) / TILE;
        int stride = columns * GRID;
        if (pixels.remaining() != stride * rows * GRID * 4)
            throw new IllegalStateException("Incomplete Cedar pixel check");
        var report = new StringBuilder();
        report.append("8x8 tiles from top left. Local = tiles within 32 px of pointer ")
                .append(pointerX).append(',').append(pointerY).append('\n');
        int control = 0, invalid = 0, depthChanges = 0;
        String water = "off", needles = "off", mesh = "off", cards = "off", bank = "off";
        for (View view : View.values()) {
            if (!active[view.ordinal()]) {
                report.append(view.label).append(" inactive\n");
                continue;
            }
            int bad = 0, dark = 0, lifted = 0, local = 0, peak = 0, x = 0, y = 0;
            int band = band(view, origin);
            for (int row = 0; row < rows; row++) {
                int offset = pixels.position() + ((band * rows + row) * stride + view.ordinal() % GRID * columns) * 4;
                int top = origin == TextureOrigin.TOP_LEFT ? TILE * (rows - row - 1) : Math.max(0, height - TILE * (row + 1));
                for (int col = 0; col < columns; col++, offset += 4) {
                    int red = pixels.get(offset) & 255;
                    int black = pixels.get(offset + 1) & 255;
                    int count = pixels.get(offset + 2) & 255;
                    if (red < 128 || red - 128 + black > TILE * TILE || count > TILE * TILE
                            || (pixels.get(offset + 3) & 255) != 255)
                        throw new IllegalStateException("Missing or invalid tile in " + view.label);
                    bad += red - 128;
                    dark += black;
                    lifted += count;
                    if (Math.abs(top + TILE / 2 - pointerY) <= 32 && Math.abs(TILE * col + TILE / 2 - pointerX) <= 32)
                        local += count;
                    if (count > peak) {
                        peak = count;
                        x = TILE * col;
                        y = top;
                    }
                }
            }
            if (view == View.CONTROL || view == View.RESOLVED || view == View.OUTPUT) {
                invalid = Math.max(invalid, bad);
                report.append(view == View.CONTROL ? "Raw scene" : view.label).append(" invalid=").append(bad)
                        .append(" black/clear=").append(dark).append('\n');
            }
            if (view == View.CONTROL) control = lifted;
            if (view == View.WATER_DEPTH || view == View.NEEDLE_DEPTH) depthChanges = Math.max(depthChanges, lifted);
            if (view == View.WATER_DEPTH) water = Integer.toString(lifted);
            if (view == View.NEEDLE_DEPTH) needles = Integer.toString(lifted);
            if (view == View.NEEDLES) mesh = Integer.toString(lifted);
            if (view == View.CARDS) cards = Integer.toString(lifted);
            if (view == View.BACKDROP) bank = Integer.toString(lifted);
            report.append(view.label).append(switch (view) {
                case RESOLVED, OUTPUT -> " darker=";
                case BACKDROP -> " matched=";
                default -> " lifted=";
            })
                    .append(lifted).append(" local=").append(local);
            if (peak > 0) report.append(" peak=").append(peak).append(" at ").append(x).append(',').append(y);
            report.append('\n');
        }
        boolean depthMismatch = control == 0 && depthChanges > Math.max(16, width * height / 10000);
        String status = control > 0 ? "Unstable repeat (" + control + " pixels). Press P again."
                : invalid > 0 ? "Invalid RGB detected. Check report for stage."
                : depthMismatch ? "Suspect depth coverage. Water " + water + "   Needles " + needles
                : "Lifted pixels   Water " + water + "   Needles " + needles;
        report.append("Lifted = dark pixels that brighten strongly on replay, or invalid RGB becoming finite. ")
                .append("Omissions cover live draws. Matched = dark RGB or invalid pixels shared with the cached background. ")
                .append("Compare depth skips with the repeat. Counts alone do not prove errors.");
        String treeStatus = "Mesh " + mesh + "   Cards " + cards + "   Bank " + bank;
        return new Result(status, treeStatus, report.toString(), invalid > 0 || depthMismatch);
    }

}
