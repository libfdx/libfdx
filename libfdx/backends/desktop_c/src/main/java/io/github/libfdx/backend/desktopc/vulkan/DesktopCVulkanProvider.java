package io.github.libfdx.backend.desktopc.vulkan;

import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsEnvironment;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentRequirements;
import io.github.libfdx.graphics.attachment.GraphicsProviderSupport;
import io.github.libfdx.graphics.vulkan.VulkanConfiguration;
import io.github.libfdx.graphics.vulkan.VulkanProvider;
import io.github.libfdx.graphics.vulkan.internal.NativeVulkanAttachment;

/**
 * Provides native Vulkan rendering and bounded background shader preparation.
 *
 * @author xpenatan
 */
public final class DesktopCVulkanProvider
        implements GraphicsAttachmentProvider, GraphicsProviderSupport {
    public static final ProviderId ID = VulkanProvider.ID;

    private VulkanConfiguration configuration = new VulkanConfiguration();

    @Override
    public ProviderId providerId() {
        return ID;
    }

    @Override
    public GraphicsAttachmentRequirements requirements() {
        return GraphicsAttachmentRequirements.vulkan();
    }

    @Override
    public GraphicsAttachment create(GraphicsEnvironment environment) {
        return NativeVulkanAttachment.create(DesktopCVulkan.INSTANCE, configuration, environment);
    }

    @Override
    public boolean isSupported() {
        return supportFailureReason() == null;
    }

    @Override
    public String supportFailureReason() {
        return DesktopCVulkan.INSTANCE.supportFailureReason();
    }

    /**
     * Returns the configuration.
     *
     * @return the configuration
     */
    public VulkanConfiguration configuration() {
        return configuration;
    }

    /**
     * Sets the configuration and returns this desktop C vulkan provider.
     *
     * @param configuration the configuration
     * @return this desktop C vulkan provider for chaining
     */
    public DesktopCVulkanProvider configuration(VulkanConfiguration configuration) {
        this.configuration = configuration != null ? configuration : new VulkanConfiguration();
        return this;
    }

    /**
     * Sets the v sync and returns this desktop C vulkan provider.
     *
     * @param vSync the v sync
     * @return this desktop C vulkan provider for chaining
     */
    public DesktopCVulkanProvider vSync(boolean vSync) {
        configuration.vSync(vSync);
        return this;
    }

    /**
     * Sets the validation and returns this desktop C vulkan provider.
     *
     * @param validation the validation
     * @return this desktop C vulkan provider for chaining
     */
    public DesktopCVulkanProvider validation(boolean validation) {
        configuration.validation(validation);
        return this;
    }

    /**
     * Sets the frames in flight and returns this desktop C vulkan provider.
     *
     * @param framesInFlight the frames in flight
     * @return this desktop C vulkan provider for chaining
     */
    public DesktopCVulkanProvider framesInFlight(int framesInFlight) {
        configuration.framesInFlight(framesInFlight);
        return this;
    }

}
