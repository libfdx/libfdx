package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.pipeline.state.BlendComponent;
import io.github.libfdx.graphics.pipeline.state.BlendFactor;
import io.github.libfdx.graphics.pipeline.state.ColorTargetState;
import io.github.libfdx.graphics.pipeline.state.DepthStencilState;
import io.github.libfdx.graphics.pipeline.state.FrontFace;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import io.github.libfdx.graphics.pipeline.state.StencilFaceState;
import io.github.libfdx.graphics.pipeline.state.StencilOperation;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureWrap;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.graphics.vertex.VertexStepMode;

/** Packs vertex layouts, render state and format codes for the desktop Vulkan bridge. */
final class NativeVulkanFormats {
    private NativeVulkanFormats() {
    }

    static int[] pipelineState(RenderPipelineDescriptor descriptor) {
        RenderTargetLayout targets = descriptor.renderTargetLayout();
        int[] state = new int[23 + targets.colorAttachmentCount() * 9];
        state[0] = targets.colorAttachmentCount();
        state[1] = toNativeTextureFormat(targets.depthStencilFormat());
        state[2] = targets.sampleCount();
        state[3] =
                switch (descriptor.primitiveState().cullMode()) {
                    case NONE -> 0;
                    case FRONT -> 1;
                    case BACK -> 2;
                };
        state[4] = descriptor.primitiveState().frontFace() == FrontFace.COUNTER_CLOCKWISE ? 0 : 1;
        state[5] = descriptor.multisampleState().mask();
        state[6] = descriptor.multisampleState().alphaToCoverageEnabled() ? 1 : 0;
        DepthStencilState depth = descriptor.depthStencilState();
        if (depth != null) {
            state[7] = 1;
            state[8] = depth.depthWriteEnabled() ? 1 : 0;
            state[9] = depth.depthCompare().ordinal();
            state[10] = depth.depthBias();
            state[11] = Float.floatToRawIntBits(depth.depthBiasSlopeScale());
            state[12] = Float.floatToRawIntBits(depth.depthBiasClamp());
            stencilState(state, 13, depth.stencilFront());
            stencilState(state, 17, depth.stencilBack());
            state[21] = depth.stencilReadMask();
            state[22] = depth.stencilWriteMask();
        }
        ColorTargetState[] colors = descriptor.colorTargets();
        for (int i = 0; i < colors.length; i++) {
            int offset = 23 + i * 9;
            state[offset] = toNativeTextureFormat(colors[i].format());
            state[offset + 1] = colors[i].blend() == null ? 0 : 1;
            state[offset + 2] = colors[i].writeMask();
            if (colors[i].blend() != null) {
                blendState(state, offset + 3, colors[i].blend().color());
                blendState(state, offset + 6, colors[i].blend().alpha());
            }
        }
        return state;
    }

    private static void stencilState(int[] state, int offset, StencilFaceState face) {
        state[offset] = face.compare().ordinal();
        state[offset + 1] = stencilOperation(face.fail());
        state[offset + 2] = stencilOperation(face.depthFail());
        state[offset + 3] = stencilOperation(face.pass());
    }

    private static int stencilOperation(StencilOperation operation) {
        return switch (operation) {
            case KEEP -> 0;
            case ZERO -> 1;
            case REPLACE -> 2;
            case INCREMENT_CLAMP -> 3;
            case DECREMENT_CLAMP -> 4;
            case INVERT -> 5;
            case INCREMENT_WRAP -> 6;
            case DECREMENT_WRAP -> 7;
        };
    }

    private static void blendState(int[] state, int offset, BlendComponent blend) {
        state[offset] = blendFactor(blend.sourceFactor());
        state[offset + 1] = blendFactor(blend.destinationFactor());
        state[offset + 2] = blend.operation().ordinal();
    }

    private static int blendFactor(BlendFactor factor) {
        return switch (factor) {
            case ZERO -> 0;
            case ONE -> 1;
            case SOURCE -> 2;
            case ONE_MINUS_SOURCE -> 3;
            case DESTINATION -> 4;
            case ONE_MINUS_DESTINATION -> 5;
            case SOURCE_ALPHA -> 6;
            case ONE_MINUS_SOURCE_ALPHA -> 7;
            case DESTINATION_ALPHA -> 8;
            case ONE_MINUS_DESTINATION_ALPHA -> 9;
            case CONSTANT -> 10;
            case ONE_MINUS_CONSTANT -> 11;
            case SOURCE_ALPHA_SATURATED -> 14;
        };
    }

    static int toNativeBufferUsage(BufferUsage usage) {
        return usage == null ? 0 : usage.ordinal();
    }

    static int toNativeTopology(PrimitiveTopology topology) {
        if (topology == PrimitiveTopology.LINE_LIST) {
            return 2;
        }
        if (topology == PrimitiveTopology.TRIANGLE_STRIP) {
            return 1;
        }
        return 0;
    }

    static int[] vertexStrides(VertexLayout[] layouts) {
        if (layouts == null || layouts.length == 0) {
            return new int[0];
        }
        int[] strides = new int[layouts.length];
        for (int i = 0; i < layouts.length; i++) {
            strides[i] = layouts[i].arrayStride();
        }
        return strides;
    }

    static int[] vertexStepModes(VertexLayout[] layouts) {
        if (layouts == null || layouts.length == 0) {
            return new int[0];
        }
        int[] stepModes = new int[layouts.length];
        for (int i = 0; i < layouts.length; i++) {
            stepModes[i] = layouts[i].stepMode() == VertexStepMode.INSTANCE ? 1 : 0;
        }
        return stepModes;
    }

    static int[] attributeBindings(VertexLayout[] layouts) {
        int count = attributeCount(layouts);
        int[] bindings = new int[count];
        int out = 0;
        if (layouts != null) {
            for (int i = 0; i < layouts.length; i++) {
                VertexAttribute[] attributes = layouts[i].attributes();
                for (int j = 0; j < attributes.length; j++) {
                    bindings[out++] = i;
                }
            }
        }
        return bindings;
    }

    static int[] attributeLocations(VertexLayout[] layouts) {
        int count = attributeCount(layouts);
        if (count == 0) {
            return new int[0];
        }
        int[] locations = new int[count];
        int out = 0;
        for (int i = 0; i < layouts.length; i++) {
            VertexAttribute[] attributes = layouts[i].attributes();
            for (int j = 0; j < attributes.length; j++) {
                locations[out++] = attributes[j].location();
            }
        }
        return locations;
    }

    static int[] attributeFormats(VertexLayout[] layouts) {
        int count = attributeCount(layouts);
        if (count == 0) {
            return new int[0];
        }
        int[] formats = new int[count];
        int out = 0;
        for (int i = 0; i < layouts.length; i++) {
            VertexAttribute[] attributes = layouts[i].attributes();
            for (int j = 0; j < attributes.length; j++) {
                formats[out++] = toNativeFormat(attributes[j].format());
            }
        }
        return formats;
    }

    static int[] attributeOffsets(VertexLayout[] layouts) {
        int count = attributeCount(layouts);
        if (count == 0) {
            return new int[0];
        }
        int[] offsets = new int[count];
        int out = 0;
        for (int i = 0; i < layouts.length; i++) {
            VertexAttribute[] attributes = layouts[i].attributes();
            for (int j = 0; j < attributes.length; j++) {
                offsets[out++] = attributes[j].offset();
            }
        }
        return offsets;
    }

    private static int attributeCount(VertexLayout[] layouts) {
        int count = 0;
        if (layouts != null) {
            for (int i = 0; i < layouts.length; i++) {
                count += layouts[i].attributes().length;
            }
        }
        return count;
    }

    private static int toNativeFormat(VertexFormat format) {
        switch (format) {
            case FLOAT32:
                return 100;
            case FLOAT32X2:
                return 103;
            case FLOAT32X3:
                return 106;
            case UNORM8X4:
                return 37;
            case FLOAT32X4:
            default:
                return 109;
        }
    }

    static int toNativeTextureFormat(TextureFormat format) {
        if (format == TextureFormat.RGBA16_FLOAT) return 97;
        if (format == TextureFormat.R32_FLOAT) return 100;
        if (format == TextureFormat.DEPTH32_FLOAT) return 126;
        if (format == TextureFormat.DEPTH24_STENCIL8) return 129;
        if (format == TextureFormat.RGBA8_UNORM) {
            return 37;
        }
        if (format == TextureFormat.RGBA8_UNORM_SRGB) {
            return 43;
        }
        if (format == TextureFormat.BGRA8_UNORM) {
            return 44;
        }
        if (format == TextureFormat.BGRA8_UNORM_SRGB) {
            return 50;
        }
        return 0;
    }

    static int toNativeWrap(TextureWrap wrap) {
        if (wrap == TextureWrap.REPEAT) {
            return 1;
        }
        if (wrap == TextureWrap.MIRRORED_REPEAT) {
            return 2;
        }
        return 0;
    }

    static int toNativeFilter(TextureFilter filter) {
        return filter == TextureFilter.NEAREST ? 0 : 1;
    }

    static TextureFormat toCommonFormat(int format) {
        switch (format) {
            case 44:
                return TextureFormat.BGRA8_UNORM;
            case 50:
                return TextureFormat.BGRA8_UNORM_SRGB;
            case 37:
                return TextureFormat.RGBA8_UNORM;
            case 43:
                return TextureFormat.RGBA8_UNORM_SRGB;
            default:
                return TextureFormat.UNKNOWN;
        }
    }

}
