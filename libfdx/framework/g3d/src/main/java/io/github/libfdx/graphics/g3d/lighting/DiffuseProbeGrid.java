package io.github.libfdx.graphics.g3d.lighting;

/**
 * Layout and shader functions for cached, relightable diffuse probes. Each height slice
 * is a columns-by-rows tile, ordered left to right. The caller owns all textures and
 * chooses the world transform, shadow projection, tracing method and update cadence.
 * A typical update averages paths reaching each probe, weighted by the terminal
 * surface's cosine to the light and current shadow visibility. Store the square root
 * of this unit-light response in a linear, bilinearly filtered atlas. Scale the
 * interpolated result by current light radiance divided by pi at shading time.
 */
public record DiffuseProbeGrid(int columns, int rows, int layers) {
    public DiffuseProbeGrid {
        if (columns < 1 || rows < 1 || layers < 1 || (long) columns * layers > Integer.MAX_VALUE / rows)
            throw new IllegalArgumentException("Invalid diffuse probe dimensions");
    }

    public int width() {
        return columns * layers;
    }

    public int count() {
        return width() * rows;
    }

    /** Row-major texel index for a zero-based column, row and height slice. */
    public int index(int column, int row, int layer) {
        if (column < 0 || column >= columns || row < 0 || row >= rows || layer < 0 || layer >= layers)
            throw new IndexOutOfBoundsException();
        return row * width() + layer * columns + column;
    }

    /**
     * Tight RGB8 storage for the terminal vertices of one or more grids. A row contains
     * complete probes, each using three texels per path. Leave unused final-row slots and
     * missed paths black. The returned offsets address pixels. The probe count is limited
     * to 2^24 so every probe index is exactly representable on WebGL. This layout and
     * the sampling functions do not depend on which light or shadow projection is used.
     */
    public record PathAtlas(int probes, int probesPerRow, int pathsPerProbe) {
        public PathAtlas {
            if (probes <= 0 || probes > 1 << 24 || probesPerRow <= 0 || pathsPerProbe <= 0
                    || (long) probesPerRow * pathsPerProbe > Integer.MAX_VALUE / 3
                    || (long) probesPerRow * pathsPerProbe * 3 > Integer.MAX_VALUE / (1 + (probes - 1) / probesPerRow)) {
                throw new IllegalArgumentException("Invalid probe path layout");
            }
        }

        public int width() {
            return probesPerRow * pathsPerProbe * 3;
        }

        public int height() {
            return 1 + (probes - 1) / probesPerRow;
        }

        /** Offset of the first of the three pixels passed to {@link DiffuseProbeGrid#encodePath}. */
        public int offset(int probe, int path) {
            if (probe < 0 || probe >= probes || path < 0 || path >= pathsPerProbe) {
                throw new IndexOutOfBoundsException();
            }
            return 3 * (probe * pathsPerProbe + path);
        }

        /** A constant expression for the dimensions argument of the WGSL diffusePathStart function. */
        public String wgslDimensions() {
            return "vec2u(" + probesPerRow + "u," + pathsPerProbe + "u)";
        }

    }

    /**
     * Write one path endpoint as three consecutive RGB8 pixels in caller storage.
     * Supply normalized scene coordinates in [0,1], a nonzero normal and linear
     * RGB path throughput. Positions use 16 bits per axis. The last pixel stores
     * an octahedral normal and square-root encoded RGB. Leave missed paths black.
     */
    public static void encodePath(int[] pixels, int offset, float x, float y, float z,
            float nx, float ny, float nz, float red, float green, float blue) {
        float length = Math.abs(nx) + Math.abs(ny) + Math.abs(nz);
        if (!(length > 0) || !Float.isFinite(length)) throw new IllegalArgumentException("Invalid path normal");
        float u = nx / length, v = ny / length;
        if (nz < 0) {
            float old = u;
            u = Math.copySign(1 - Math.abs(v), u);
            v = Math.copySign(1 - Math.abs(old), v);
        }
        int a = coordinate(x), b = coordinate(y), c = coordinate(z);
        pixels[offset] = (a >> 8) << 16 | (b >> 8) << 8 | c >> 8;
        pixels[offset + 1] = (a & 255) << 16 | (b & 255) << 8 | c & 255;
        pixels[offset + 2] = Math.round((u + 1) * 31.5f) << 18 | Math.round((v + 1) * 31.5f) << 12
                | channel(red) << 8 | channel(green) << 4 | channel(blue);
    }

    private static int coordinate(float value) {
        if (!(value >= 0 && value <= 1)) throw new IllegalArgumentException("Path outside projection bounds");
        return Math.round(value * 65535);
    }

    private static int channel(float energy) {
        return (int) Math.round(15 * Math.sqrt(Math.max(0, Math.min(1, energy))));
    }

    /** Append once to a WGSL module. Path texels must be read without filtering or
     * sRGB conversion. Pass probe coordinates in grid units and tile offsets in texels.
     * For packed paths, call {@code diffusePathStart} once with the probe index and
     * {@link PathAtlas#wgslDimensions()}. Pass the texture extent, start and path index
     * to {@code diffusePathLookup}. It returns normalized texel centres. Read the
     * attributes first, skip black entries, then read high and low and decode all
     * three samples with {@code diffusePath}. The caller owns the sampler and lighting.
     */
    public static final String WGSL = """
            struct DiffusePath { position:vec3f, normal:vec3f, energy:vec3f }
            fn diffusePath(high:vec3f,low:vec3f,attr:vec3f)->DiffusePath {
                let bits=vec3u(round(attr*255.));
                let code=(bits.x<<16u)|(bits.y<<8u)|bits.z;
                let xy=vec2f(f32(code>>18u),f32((code>>12u)&63u))/31.5-1.;
                var n=vec3f(xy,1.-abs(xy.x)-abs(xy.y));
                if(n.z<0.){n=vec3f((1.-abs(xy.yx))*select(vec2f(-1.),vec2f(1.),xy>=vec2f(0.)),n.z);}
                let rgb=vec3f(f32((code>>8u)&15u),f32((code>>4u)&15u),f32(code&15u))/15.;
                return DiffusePath((256.*high+low)/257.,normalize(n),rgb*rgb);
            }
            // dimensions = (probes per row, paths per probe). Float division avoids an
            // integer mix in the translated GLSL ES 3.00 division-by-zero guard.
            fn diffusePathStart(probe:u32,dimensions:vec2u)->vec2f {
                let row=u32(floor(f32(probe)/f32(dimensions.x)));
                return vec2f(f32((probe-row*dimensions.x)*dimensions.y*3u),f32(row))+.5;
            }
            struct DiffusePathLookup { high:vec2f, low:vec2f, attributes:vec2f }
            fn diffusePathLookup(pixels:vec2f,start:vec2f,index:u32)->DiffusePathLookup {
                let uv=start+vec2f(f32(index*3u),0.);
                return DiffusePathLookup(uv/pixels,(uv+vec2f(1.,0.))/pixels,(uv+vec2f(2.,0.))/pixels);
            }
            struct ProbeLookup { lower:vec2f, upper:vec2f, weight:f32 }
            fn diffuseProbeLookup(dimensions:vec2f,offset:vec2f,size:vec3f,coord:vec3f)->ProbeLookup {
                let p=clamp(coord,vec3f(0.),size-1.);
                let uv=offset+p.xy+.5+vec2f(floor(p.z)*size.x,0.);
                let step=vec2f(select(0.,size.x,floor(p.z)+1.<size.z),0.);
                return ProbeLookup(uv/dimensions,(uv+step)/dimensions,fract(p.z));
            }
            fn diffuseProbeLight(lookup:ProbeLookup,a:vec3f,b:vec3f)->vec3f {
                return mix(a*a,b*b,lookup.weight);
            }
            // Filter square-root encoded path estimates once on a lighting
            // change. Four bilinear taps per slice implement a tent filter.
            // Clamp to cell centres to keep separate rooms and layers isolated.
            fn diffuseProbeFilter(source:texture_2d<f32>,linearFilter:sampler,
                                  region:vec2f,size:vec3f,coord:vec3f)->vec3f {
                let scale=1./vec2f(textureDimensions(source,0));
                var sum=vec3f(0.);
                for(var z=-1;z<=1;z++){
                    let layer=clamp(coord.z+f32(z),0.,size.z-1.);
                    let offset=region+vec2f(layer*size.x,0.)+.5;
                    var slice=vec3f(0.);
                    for(var i=0u;i<4u;i++){
                        let delta=vec2f(f32(i&1u),f32(i>>1u))-.5;
                        let at=offset+clamp(coord.xy+delta,vec2f(0.),size.xy-1.);
                        let c=textureSampleLevel(source,linearFilter,at*scale,0.).rgb;
                        slice+=c*c;
                    }
                    sum+=slice*select(.0625,.125,z==0);
                }
                return sqrt(sum);
            }
            """;
}
