package io.github.libfdx.graphics.gl;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.internal.DrawValidation;
import io.github.libfdx.graphics.internal.ShaderRenderBindings;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.pipeline.state.ColorWriteMask;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderTargetBinding;
import io.github.libfdx.graphics.vertex.VertexLayout;
import java.nio.ByteBuffer;

/**
 * Represents a GL render pipeline handle.
 *
 * @author xpenatan
 */
final class GLRenderPipelineHandle implements RenderPipeline {
    private final ProviderId providerId;
    private final GLApi gl;
    private final GLResourceDomain resourceDomain;
    private final GLShaderModuleHandle shaderModule;
    private final PrimitiveTopology primitiveTopology;
    private final VertexLayout[] vertexLayouts;
    final DrawValidation draws;
    private final int sampledTextureCount;
    private final boolean depthTestEnabled;
    private final boolean depthWriteEnabled;
    private final boolean alphaBlendEnabled;
    private final int uniformBuffer;
    private byte[] uploadedUniformData;
    private boolean uniformDataUploaded;
    private final ShaderRenderBindings resourceBindings;
    private final RenderTargetLayout targetLayout;
    private final String[][] textureUniformNames;
    private final int[][] textureUniformLocations;
    private boolean disposed;
    private io.github.libfdx.graphics.pipeline.state.PrimitiveState primitiveState;
    private io.github.libfdx.graphics.pipeline.state.ColorTargetState colorState;
    private io.github.libfdx.graphics.pipeline.state.ColorTargetState[] colorStates;
    private io.github.libfdx.graphics.pipeline.state.DepthStencilState depthState;
    private io.github.libfdx.graphics.pipeline.state.MultisampleState sampleState;

    void captureState(io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor descriptor) {
        primitiveState = descriptor.primitiveState();
        colorStates = descriptor.colorTargets();
        colorState = colorStates[0];
        depthState = descriptor.depthStencilState();
        sampleState = descriptor.multisampleState();
    }

    int colorWriteMask() {
        return colorState == null ? ColorWriteMask.ALL : colorState.writeMask();
    }

    void applyCompleteState(boolean multipleTargets) {
        if (primitiveState != null) {
            gl.applyPipelineState(primitiveState, colorState, depthState, sampleState);
            if (multipleTargets) gl.applyColorTargets(colorStates);
        }
    }

    GLRenderPipelineHandle(ProviderId providerId, GLApi gl, GLResourceDomain resourceDomain,
            GLShaderModuleHandle shaderModule, PrimitiveTopology primitiveTopology,
            VertexLayout[] vertexLayouts, int sampledTextureCount, boolean depthTestEnabled,
            boolean depthWriteEnabled, int uniformBuffer, ShaderRenderBindings resourceBindings,
            RenderTargetLayout targetLayout) {
        this(providerId, gl, resourceDomain, shaderModule, primitiveTopology,
                vertexLayouts, sampledTextureCount, depthTestEnabled,
                depthWriteEnabled, true, uniformBuffer, resourceBindings,
                targetLayout, "");
    }

    GLRenderPipelineHandle(ProviderId providerId, GLApi gl,
            GLResourceDomain resourceDomain,
            GLShaderModuleHandle shaderModule,
            PrimitiveTopology primitiveTopology,
            VertexLayout[] vertexLayouts, int sampledTextureCount,
            boolean depthTestEnabled, boolean depthWriteEnabled,
            boolean alphaBlendEnabled, int uniformBuffer,
            ShaderRenderBindings resourceBindings,
            RenderTargetLayout targetLayout, String label) {
        this.providerId = providerId;
        this.gl = gl;
        this.resourceDomain = resourceDomain;
        this.shaderModule = shaderModule;
        this.primitiveTopology = primitiveTopology != null ? primitiveTopology : PrimitiveTopology.TRIANGLE_LIST;
        this.vertexLayouts = vertexLayouts != null ? vertexLayouts.clone() : new VertexLayout[0];
        this.draws = new DrawValidation(label, this.vertexLayouts);
        this.sampledTextureCount = sampledTextureCount;
        this.depthTestEnabled = depthTestEnabled;
        this.depthWriteEnabled = depthWriteEnabled;
        this.alphaBlendEnabled = alphaBlendEnabled;
        this.uniformBuffer = uniformBuffer;
        this.resourceBindings = resourceBindings;
        this.targetLayout = targetLayout;
        textureUniformNames = textureUniformNames(shaderModule, resourceBindings);
        textureUniformLocations = new int[textureUniformNames.length][];
        shaderModule.retainForPipeline();
    }

    int program() {
        return shaderModule.program();
    }

    GLResourceDomain resourceDomain() {
        return resourceDomain;
    }

    PrimitiveTopology primitiveTopology() {
        return primitiveTopology;
    }

    VertexLayout vertexLayout() {
        return vertexLayouts.length > 0 ? vertexLayouts[0] : null;
    }

    VertexLayout[] vertexLayouts() {
        return vertexLayouts.clone();
    }

    int vertexLayoutCount() {
        return vertexLayouts.length;
    }

    VertexLayout vertexLayout(int index) {
        return vertexLayouts[index];
    }

    int sampledTextureCount() {
        return sampledTextureCount;
    }

    boolean depthTestEnabled() {
        return depthTestEnabled;
    }

    boolean depthWriteEnabled() {
        return depthWriteEnabled;
    }

    boolean alphaBlendEnabled() {
        return alphaBlendEnabled;
    }

    int uniformBuffer() {
        return uniformBuffer;
    }

    void uploadUniformData(GLApi currentGl, ByteBuffer data) {
        // Uploads through a shared attachment invalidate the creating context's snapshot.
        boolean owningContext = currentGl == gl;
        if (owningContext && uniformDataUploaded && matchesUniformData(data)) {
            return;
        }
        uniformDataUploaded = false;
        if (owningContext) {
            if (uploadedUniformData == null || uploadedUniformData.length != data.remaining()) {
                uploadedUniformData = new byte[data.remaining()];
            }
            for (int i = 0; i < uploadedUniformData.length; i++) {
                uploadedUniformData[i] = data.get(data.position() + i);
            }
        }
        currentGl.bindUniformBuffer(uniformBuffer);
        currentGl.uniformBufferSubData(data);
        currentGl.bindUniformBuffer(0);
        uniformDataUploaded = owningContext;
    }

    private boolean matchesUniformData(ByteBuffer data) {
        if (uploadedUniformData.length != data.remaining()) {
            return false;
        }
        for (int i = 0; i < uploadedUniformData.length; i++) {
            if (uploadedUniformData[i] != data.get(data.position() + i)) {
                return false;
            }
        }
        return true;
    }

    boolean uniformBufferEnabled() {
        return uniformBuffer != 0;
    }

    ShaderRenderBindings resourceBindings() {
        return resourceBindings;
    }

    String[] textureUniformNames(int slot) {
        return textureUniformNames[slot];
    }

    int uniformLocation(String name) {
        return shaderModule.uniformLocation(name);
    }

    int[] textureUniformLocations(int slot) {
        int[] locations = textureUniformLocations[slot];
        if (locations == null) {
            String[] names = textureUniformNames[slot];
            locations = new int[names.length + 2];
            locations[0] = uniformLocation("u_texture");
            locations[1] = uniformLocation("f_u_texture_u_sampler");
            for (int i = 0; i < names.length; i++) locations[i + 2] = uniformLocation(names[i]);
            textureUniformLocations[slot] = locations;
        }
        return locations;
    }

    @Override
    public RenderTargetLayout targetLayout() {
        return targetLayout;
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return providerId;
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
        if (uniformBuffer != 0) {
            if (resourceDomain.makeAnyContextCurrent()) {
                gl.deleteBuffer(uniformBuffer);
            }
        }
        disposed = true;
        uploadedUniformData = null;
        shaderModule.releaseFromPipeline();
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

    private static String[][] textureUniformNames(GLShaderModuleHandle module,
            ShaderRenderBindings bindings) {
        String[][] result = new String[bindings.sampledTextureCount()][];
        for (int slot = 0; slot < result.length; slot++) {
            Array<String> names = new Array<String>();
            ShaderBinding texture = bindings.texture(slot);
            ShaderBinding sampler = bindings.sampler(slot);
            addTargetNames(module, texture, names);
            addTargetNames(module, sampler, names);
            addTextureUniformNames(texture, sampler, names);
            result[slot] = names.toArray(new String[0]);
        }
        return result;
    }

    private static void addTextureUniformNames(ShaderBinding texture,
            ShaderBinding sampler, Array<String> names) {
        if (texture == null) return;
        // Tint also prefixes samplerless textureLoad uniforms by stage. Without
        // their locations every texelFetch would read the default texture unit 0.
        String name = sampler == null ? texture.name() : texture.name() + '_' + sampler.name();
        if (name == null || name.isEmpty()) return;
        addName(names, name);
        addName(names, "v_" + name);
        addName(names, "f_" + name);
    }

    private static void addTargetNames(GLShaderModuleHandle module, ShaderBinding binding,
            Array<String> names) {
        if (binding == null || module.translatedInterface() == null) {
            return;
        }
        for (ShaderBindingRemap remap : module.translatedInterface().bindings()) {
            if (remap.sourceGroup() != binding.group()
                    || remap.sourceBinding() != binding.binding()) {
                continue;
            }
            for (ShaderTargetBinding target : remap.targets()) {
                addName(names, target.name());
            }
        }
    }

    private static void addName(Array<String> names, String name) {
        if (name != null && !name.isEmpty() && !names.contains(name)) {
            names.add(name);
        }
    }
}
