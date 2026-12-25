#include "libfdx_desktop_vulkan.h"

#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#endif

#if defined(LIBFDX_USE_SYSTEM_VULKAN_SDK)
#define GLFW_INCLUDE_VULKAN
#include <GLFW/glfw3.h>
#else
#include "libfdx_vulkan_minimal.h"
#include <GLFW/glfw3.h>
#endif

#include <cstdio>
#include <cstddef>
#include <cstdlib>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

#ifndef _WIN32
#include <dlfcn.h>
#endif

static bool verboseLoggingEnabled() {
    static const bool enabled = [] {
#ifdef _WIN32
        char buffer[8] = {};
        DWORD length = GetEnvironmentVariableA("LIBFDX_VULKAN_VERBOSE", buffer, sizeof(buffer));
        if (length == 0 || length >= sizeof(buffer)) {
            return false;
        }
        const char* value = buffer;
#else
        const char* value = std::getenv("LIBFDX_VULKAN_VERBOSE");
        if (value == nullptr) {
            return false;
        }
#endif
        return std::strcmp(value, "1") == 0
                || std::strcmp(value, "true") == 0
                || std::strcmp(value, "yes") == 0
                || std::strcmp(value, "on") == 0;
    }();
    return enabled;
}

#define LOG_LINE(prefix, ...) do { \
    std::fprintf(stderr, prefix __VA_ARGS__); \
    std::fputc('\n', stderr); \
    std::fflush(stderr); \
} while (0)
#define LOGI(...) do { if (verboseLoggingEnabled()) { LOG_LINE("[libfdx-vulkan] ", __VA_ARGS__); } } while (0)
#define LOGW(...) LOG_LINE("[libfdx-vulkan] warn: ", __VA_ARGS__)
#define LOGE(...) LOG_LINE("[libfdx-vulkan] error: ", __VA_ARGS__)

#ifndef LIBFDX_VULKAN_FUNCTIONS
#define LIBFDX_VULKAN_FUNCTIONS(_) \
    _(vkAcquireNextImageKHR) \
    _(vkAllocateCommandBuffers) \
    _(vkAllocateDescriptorSets) \
    _(vkAllocateMemory) \
    _(vkBeginCommandBuffer) \
    _(vkBindBufferMemory) \
    _(vkBindImageMemory) \
    _(vkCmdBeginRenderPass) \
    _(vkCmdBindDescriptorSets) \
    _(vkCmdBindIndexBuffer) \
    _(vkCmdBindPipeline) \
    _(vkCmdBindVertexBuffers) \
    _(vkCmdCopyBufferToImage) \
    _(vkCmdCopyBuffer) \
    _(vkCmdDispatch) \
    _(vkCmdCopyImageToBuffer) \
    _(vkCmdDraw) \
    _(vkCmdDrawIndexed) \
    _(vkCmdEndRenderPass) \
    _(vkCmdPipelineBarrier) \
    _(vkCmdSetScissor) \
    _(vkCmdSetViewport) \
    _(vkCreateBuffer) \
    _(vkCreateCommandPool) \
    _(vkCreateDescriptorPool) \
    _(vkCreateDescriptorSetLayout) \
    _(vkCreateDevice) \
    _(vkCreateFence) \
    _(vkCreateFramebuffer) \
    _(vkCreateGraphicsPipelines) \
    _(vkCreateComputePipelines) \
    _(vkCreateImage) \
    _(vkCreateImageView) \
    _(vkCreateInstance) \
    _(vkCreatePipelineLayout) \
    _(vkCreateRenderPass) \
    _(vkCreateSampler) \
    _(vkCreateSemaphore) \
    _(vkCreateShaderModule) \
    _(vkCreateSwapchainKHR) \
    _(vkDestroyBuffer) \
    _(vkDestroyCommandPool) \
    _(vkDestroyDescriptorPool) \
    _(vkDestroyDescriptorSetLayout) \
    _(vkDestroyDevice) \
    _(vkDestroyFence) \
    _(vkDestroyFramebuffer) \
    _(vkDestroyImage) \
    _(vkDestroyImageView) \
    _(vkDestroyInstance) \
    _(vkDestroyPipeline) \
    _(vkDestroyPipelineLayout) \
    _(vkDestroyRenderPass) \
    _(vkDestroySampler) \
    _(vkDestroySemaphore) \
    _(vkDestroyShaderModule) \
    _(vkDestroySurfaceKHR) \
    _(vkDestroySwapchainKHR) \
    _(vkDeviceWaitIdle) \
    _(vkEndCommandBuffer) \
    _(vkEnumerateDeviceExtensionProperties) \
    _(vkEnumerateInstanceExtensionProperties) \
    _(vkEnumeratePhysicalDevices) \
    _(vkFreeCommandBuffers) \
    _(vkFreeMemory) \
    _(vkGetBufferMemoryRequirements) \
    _(vkGetDeviceQueue) \
    _(vkGetImageMemoryRequirements) \
    _(vkGetPhysicalDeviceMemoryProperties) \
    _(vkGetPhysicalDeviceProperties) \
    _(vkGetPhysicalDeviceQueueFamilyProperties) \
    _(vkGetPhysicalDeviceSurfaceCapabilitiesKHR) \
    _(vkGetPhysicalDeviceSurfaceFormatsKHR) \
    _(vkGetPhysicalDeviceSurfacePresentModesKHR) \
    _(vkGetPhysicalDeviceSurfaceSupportKHR) \
    _(vkGetSwapchainImagesKHR) \
    _(vkMapMemory) \
    _(vkQueuePresentKHR) \
    _(vkQueueSubmit) \
    _(vkQueueWaitIdle) \
    _(vkResetCommandBuffer) \
    _(vkResetDescriptorPool) \
    _(vkResetFences) \
    _(vkUnmapMemory) \
    _(vkUpdateDescriptorSets) \
    _(vkWaitForFences)
#endif

static PFN_vkGetInstanceProcAddr pfn_vkGetInstanceProcAddr = nullptr;
static PFN_vkGetDeviceProcAddr pfn_vkGetDeviceProcAddr = nullptr;

#define LIBFDX_DECLARE_VULKAN_POINTER(name) static decltype(&name) pfn_##name = nullptr;
LIBFDX_VULKAN_FUNCTIONS(LIBFDX_DECLARE_VULKAN_POINTER)
#undef LIBFDX_DECLARE_VULKAN_POINTER

#define vkAcquireNextImageKHR pfn_vkAcquireNextImageKHR
#define vkAllocateCommandBuffers pfn_vkAllocateCommandBuffers
#define vkAllocateDescriptorSets pfn_vkAllocateDescriptorSets
#define vkAllocateMemory pfn_vkAllocateMemory
#define vkBeginCommandBuffer pfn_vkBeginCommandBuffer
#define vkBindBufferMemory pfn_vkBindBufferMemory
#define vkBindImageMemory pfn_vkBindImageMemory
#define vkCmdBeginRenderPass pfn_vkCmdBeginRenderPass
#define vkCmdBindDescriptorSets pfn_vkCmdBindDescriptorSets
#define vkCmdBindIndexBuffer pfn_vkCmdBindIndexBuffer
#define vkCmdBindPipeline pfn_vkCmdBindPipeline
#define vkCmdBindVertexBuffers pfn_vkCmdBindVertexBuffers
#define vkCmdCopyBufferToImage pfn_vkCmdCopyBufferToImage
#define vkCmdCopyBuffer pfn_vkCmdCopyBuffer
#define vkCmdDispatch pfn_vkCmdDispatch
#define vkCreateComputePipelines pfn_vkCreateComputePipelines
#define vkCmdCopyImageToBuffer pfn_vkCmdCopyImageToBuffer
#define vkCmdDraw pfn_vkCmdDraw
#define vkCmdDrawIndexed pfn_vkCmdDrawIndexed
#define vkCmdEndRenderPass pfn_vkCmdEndRenderPass
#define vkCmdPipelineBarrier pfn_vkCmdPipelineBarrier
#define vkCmdSetScissor pfn_vkCmdSetScissor
#define vkCmdSetViewport pfn_vkCmdSetViewport
#define vkCreateBuffer pfn_vkCreateBuffer
#define vkCreateCommandPool pfn_vkCreateCommandPool
#define vkCreateDescriptorPool pfn_vkCreateDescriptorPool
#define vkCreateDescriptorSetLayout pfn_vkCreateDescriptorSetLayout
#define vkCreateDevice pfn_vkCreateDevice
#define vkCreateFence pfn_vkCreateFence
#define vkCreateFramebuffer pfn_vkCreateFramebuffer
#define vkCreateGraphicsPipelines pfn_vkCreateGraphicsPipelines
#define vkCreateImage pfn_vkCreateImage
#define vkCreateImageView pfn_vkCreateImageView
#define vkCreateInstance pfn_vkCreateInstance
#define vkCreatePipelineLayout pfn_vkCreatePipelineLayout
#define vkCreateRenderPass pfn_vkCreateRenderPass
#define vkCreateSampler pfn_vkCreateSampler
#define vkCreateSemaphore pfn_vkCreateSemaphore
#define vkCreateShaderModule pfn_vkCreateShaderModule
#define vkCreateSwapchainKHR pfn_vkCreateSwapchainKHR
#define vkDestroyBuffer pfn_vkDestroyBuffer
#define vkDestroyCommandPool pfn_vkDestroyCommandPool
#define vkDestroyDescriptorPool pfn_vkDestroyDescriptorPool
#define vkDestroyDescriptorSetLayout pfn_vkDestroyDescriptorSetLayout
#define vkDestroyDevice pfn_vkDestroyDevice
#define vkDestroyFence pfn_vkDestroyFence
#define vkDestroyFramebuffer pfn_vkDestroyFramebuffer
#define vkDestroyImage pfn_vkDestroyImage
#define vkDestroyImageView pfn_vkDestroyImageView
#define vkDestroyInstance pfn_vkDestroyInstance
#define vkDestroyPipeline pfn_vkDestroyPipeline
#define vkDestroyPipelineLayout pfn_vkDestroyPipelineLayout
#define vkDestroyRenderPass pfn_vkDestroyRenderPass
#define vkDestroySampler pfn_vkDestroySampler
#define vkDestroySemaphore pfn_vkDestroySemaphore
#define vkDestroyShaderModule pfn_vkDestroyShaderModule
#define vkDestroySurfaceKHR pfn_vkDestroySurfaceKHR
#define vkDestroySwapchainKHR pfn_vkDestroySwapchainKHR
#define vkDeviceWaitIdle pfn_vkDeviceWaitIdle
#define vkEndCommandBuffer pfn_vkEndCommandBuffer
#define vkEnumerateDeviceExtensionProperties pfn_vkEnumerateDeviceExtensionProperties
#define vkEnumerateInstanceExtensionProperties pfn_vkEnumerateInstanceExtensionProperties
#define vkEnumeratePhysicalDevices pfn_vkEnumeratePhysicalDevices
#define vkFreeCommandBuffers pfn_vkFreeCommandBuffers
#define vkFreeMemory pfn_vkFreeMemory
#define vkGetBufferMemoryRequirements pfn_vkGetBufferMemoryRequirements
#define vkGetDeviceQueue pfn_vkGetDeviceQueue
#define vkGetImageMemoryRequirements pfn_vkGetImageMemoryRequirements
#define vkGetPhysicalDeviceMemoryProperties pfn_vkGetPhysicalDeviceMemoryProperties
#define vkGetPhysicalDeviceProperties pfn_vkGetPhysicalDeviceProperties
#define vkGetPhysicalDeviceQueueFamilyProperties pfn_vkGetPhysicalDeviceQueueFamilyProperties
#define vkGetPhysicalDeviceSurfaceCapabilitiesKHR pfn_vkGetPhysicalDeviceSurfaceCapabilitiesKHR
#define vkGetPhysicalDeviceSurfaceFormatsKHR pfn_vkGetPhysicalDeviceSurfaceFormatsKHR
#define vkGetPhysicalDeviceSurfacePresentModesKHR pfn_vkGetPhysicalDeviceSurfacePresentModesKHR
#define vkGetPhysicalDeviceSurfaceSupportKHR pfn_vkGetPhysicalDeviceSurfaceSupportKHR
#define vkGetSwapchainImagesKHR pfn_vkGetSwapchainImagesKHR
#define vkMapMemory pfn_vkMapMemory
#define vkQueuePresentKHR pfn_vkQueuePresentKHR
#define vkQueueSubmit pfn_vkQueueSubmit
#define vkQueueWaitIdle pfn_vkQueueWaitIdle
#define vkResetCommandBuffer pfn_vkResetCommandBuffer
#define vkResetDescriptorPool pfn_vkResetDescriptorPool
#define vkResetFences pfn_vkResetFences
#define vkUnmapMemory pfn_vkUnmapMemory
#define vkUpdateDescriptorSets pfn_vkUpdateDescriptorSets
#define vkWaitForFences pfn_vkWaitForFences

namespace {

#ifdef _WIN32
HMODULE vulkanLibrary = nullptr;
#else
void* vulkanLibrary = nullptr;
#endif
bool vulkanLoaderAttempted = false;
std::string vulkanLoaderError;

template <typename T>
bool loadInstanceFunction(VkInstance instance, T& target, const char* name) {
    target = reinterpret_cast<T>(pfn_vkGetInstanceProcAddr(instance, name));
    if (target == nullptr) {
        LOGE("desktop C++ Vulkan loader did not provide %s", name);
        return false;
    }
    return true;
}

template <typename T>
bool loadDeviceFunction(VkDevice device, T& target, const char* name) {
    target = reinterpret_cast<T>(pfn_vkGetDeviceProcAddr(device, name));
    if (target == nullptr) {
        LOGE("desktop C++ Vulkan device did not provide %s", name);
        return false;
    }
    return true;
}

bool loadVulkanLoader() {
    if (pfn_vkGetInstanceProcAddr != nullptr) {
        return true;
    }
    if (vulkanLoaderAttempted) {
        return false;
    }
    vulkanLoaderAttempted = true;

#ifdef _WIN32
    vulkanLibrary = LoadLibraryA("vulkan-1.dll");
    if (vulkanLibrary == nullptr) {
        vulkanLoaderError = "Could not load vulkan-1.dll. Install a Vulkan runtime/driver.";
        return false;
    }
    pfn_vkGetInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(
            GetProcAddress(vulkanLibrary, "vkGetInstanceProcAddr"));
#else
    vulkanLibrary = dlopen("libvulkan.so.1", RTLD_NOW | RTLD_LOCAL);
    if (vulkanLibrary == nullptr) {
        vulkanLibrary = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    }
    if (vulkanLibrary == nullptr) {
        vulkanLoaderError = "Could not load libvulkan.so.1. Install a Vulkan runtime/driver.";
        return false;
    }
    pfn_vkGetInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(
            dlsym(vulkanLibrary, "vkGetInstanceProcAddr"));
#endif

    if (pfn_vkGetInstanceProcAddr == nullptr) {
        vulkanLoaderError = "The Vulkan runtime did not export vkGetInstanceProcAddr.";
        return false;
    }

    glfwInitVulkanLoader(pfn_vkGetInstanceProcAddr);
    bool ok = true;
    ok &= loadInstanceFunction(VK_NULL_HANDLE, pfn_vkCreateInstance, "vkCreateInstance");
    ok &= loadInstanceFunction(VK_NULL_HANDLE, pfn_vkEnumerateInstanceExtensionProperties,
            "vkEnumerateInstanceExtensionProperties");
    if (!ok) {
        vulkanLoaderError = "The Vulkan runtime is missing required global entry points.";
    }
    return ok;
}

void ensureVulkanLoader() {
    if (!loadVulkanLoader()) {
        throw std::runtime_error(vulkanLoaderError.empty()
                ? "Could not load desktop C++ Vulkan runtime"
                : vulkanLoaderError);
    }
    if (!glfwVulkanSupported()) {
        throw std::runtime_error("GLFW reports that Vulkan is not available on this machine");
    }
}

void loadVulkanInstanceFunctions(VkInstance instance) {
    bool ok = true;
    ok &= loadInstanceFunction(instance, pfn_vkGetDeviceProcAddr, "vkGetDeviceProcAddr");
    ok &= loadInstanceFunction(instance, pfn_vkDestroyInstance, "vkDestroyInstance");
    ok &= loadInstanceFunction(instance, pfn_vkEnumeratePhysicalDevices, "vkEnumeratePhysicalDevices");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceProperties, "vkGetPhysicalDeviceProperties");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceQueueFamilyProperties,
            "vkGetPhysicalDeviceQueueFamilyProperties");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceMemoryProperties,
            "vkGetPhysicalDeviceMemoryProperties");
    ok &= loadInstanceFunction(instance, pfn_vkEnumerateDeviceExtensionProperties,
            "vkEnumerateDeviceExtensionProperties");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceSurfaceSupportKHR,
            "vkGetPhysicalDeviceSurfaceSupportKHR");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceSurfaceCapabilitiesKHR,
            "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceSurfaceFormatsKHR,
            "vkGetPhysicalDeviceSurfaceFormatsKHR");
    ok &= loadInstanceFunction(instance, pfn_vkGetPhysicalDeviceSurfacePresentModesKHR,
            "vkGetPhysicalDeviceSurfacePresentModesKHR");
    ok &= loadInstanceFunction(instance, pfn_vkCreateDevice, "vkCreateDevice");
    ok &= loadInstanceFunction(instance, pfn_vkDestroySurfaceKHR, "vkDestroySurfaceKHR");
    if (!ok) {
        throw std::runtime_error("The Vulkan runtime is missing required instance entry points");
    }
}

void loadVulkanDeviceFunctions(VkDevice device) {
    bool ok = true;
    ok &= loadDeviceFunction(device, pfn_vkDestroyDevice, "vkDestroyDevice");
    ok &= loadDeviceFunction(device, pfn_vkGetDeviceQueue, "vkGetDeviceQueue");
    ok &= loadDeviceFunction(device, pfn_vkDeviceWaitIdle, "vkDeviceWaitIdle");
    ok &= loadDeviceFunction(device, pfn_vkCreateSwapchainKHR, "vkCreateSwapchainKHR");
    ok &= loadDeviceFunction(device, pfn_vkDestroySwapchainKHR, "vkDestroySwapchainKHR");
    ok &= loadDeviceFunction(device, pfn_vkGetSwapchainImagesKHR, "vkGetSwapchainImagesKHR");
    ok &= loadDeviceFunction(device, pfn_vkAcquireNextImageKHR, "vkAcquireNextImageKHR");
    ok &= loadDeviceFunction(device, pfn_vkQueuePresentKHR, "vkQueuePresentKHR");
    ok &= loadDeviceFunction(device, pfn_vkCreateImage, "vkCreateImage");
    ok &= loadDeviceFunction(device, pfn_vkDestroyImage, "vkDestroyImage");
    ok &= loadDeviceFunction(device, pfn_vkGetImageMemoryRequirements, "vkGetImageMemoryRequirements");
    ok &= loadDeviceFunction(device, pfn_vkBindImageMemory, "vkBindImageMemory");
    ok &= loadDeviceFunction(device, pfn_vkCreateImageView, "vkCreateImageView");
    ok &= loadDeviceFunction(device, pfn_vkDestroyImageView, "vkDestroyImageView");
    ok &= loadDeviceFunction(device, pfn_vkAllocateMemory, "vkAllocateMemory");
    ok &= loadDeviceFunction(device, pfn_vkFreeMemory, "vkFreeMemory");
    ok &= loadDeviceFunction(device, pfn_vkCreateRenderPass, "vkCreateRenderPass");
    ok &= loadDeviceFunction(device, pfn_vkDestroyRenderPass, "vkDestroyRenderPass");
    ok &= loadDeviceFunction(device, pfn_vkCreateFramebuffer, "vkCreateFramebuffer");
    ok &= loadDeviceFunction(device, pfn_vkDestroyFramebuffer, "vkDestroyFramebuffer");
    ok &= loadDeviceFunction(device, pfn_vkCreateCommandPool, "vkCreateCommandPool");
    ok &= loadDeviceFunction(device, pfn_vkDestroyCommandPool, "vkDestroyCommandPool");
    ok &= loadDeviceFunction(device, pfn_vkAllocateCommandBuffers, "vkAllocateCommandBuffers");
    ok &= loadDeviceFunction(device, pfn_vkFreeCommandBuffers, "vkFreeCommandBuffers");
    ok &= loadDeviceFunction(device, pfn_vkBeginCommandBuffer, "vkBeginCommandBuffer");
    ok &= loadDeviceFunction(device, pfn_vkEndCommandBuffer, "vkEndCommandBuffer");
    ok &= loadDeviceFunction(device, pfn_vkResetCommandBuffer, "vkResetCommandBuffer");
    ok &= loadDeviceFunction(device, pfn_vkCreateSemaphore, "vkCreateSemaphore");
    ok &= loadDeviceFunction(device, pfn_vkDestroySemaphore, "vkDestroySemaphore");
    ok &= loadDeviceFunction(device, pfn_vkCreateFence, "vkCreateFence");
    ok &= loadDeviceFunction(device, pfn_vkDestroyFence, "vkDestroyFence");
    ok &= loadDeviceFunction(device, pfn_vkWaitForFences, "vkWaitForFences");
    ok &= loadDeviceFunction(device, pfn_vkResetFences, "vkResetFences");
    ok &= loadDeviceFunction(device, pfn_vkCreateDescriptorPool, "vkCreateDescriptorPool");
    ok &= loadDeviceFunction(device, pfn_vkDestroyDescriptorPool, "vkDestroyDescriptorPool");
    ok &= loadDeviceFunction(device, pfn_vkResetDescriptorPool, "vkResetDescriptorPool");
    ok &= loadDeviceFunction(device, pfn_vkAllocateDescriptorSets, "vkAllocateDescriptorSets");
    ok &= loadDeviceFunction(device, pfn_vkUpdateDescriptorSets, "vkUpdateDescriptorSets");
    ok &= loadDeviceFunction(device, pfn_vkCreateDescriptorSetLayout, "vkCreateDescriptorSetLayout");
    ok &= loadDeviceFunction(device, pfn_vkDestroyDescriptorSetLayout, "vkDestroyDescriptorSetLayout");
    ok &= loadDeviceFunction(device, pfn_vkCreateBuffer, "vkCreateBuffer");
    ok &= loadDeviceFunction(device, pfn_vkDestroyBuffer, "vkDestroyBuffer");
    ok &= loadDeviceFunction(device, pfn_vkGetBufferMemoryRequirements, "vkGetBufferMemoryRequirements");
    ok &= loadDeviceFunction(device, pfn_vkBindBufferMemory, "vkBindBufferMemory");
    ok &= loadDeviceFunction(device, pfn_vkMapMemory, "vkMapMemory");
    ok &= loadDeviceFunction(device, pfn_vkUnmapMemory, "vkUnmapMemory");
    ok &= loadDeviceFunction(device, pfn_vkQueueSubmit, "vkQueueSubmit");
    ok &= loadDeviceFunction(device, pfn_vkQueueWaitIdle, "vkQueueWaitIdle");
    ok &= loadDeviceFunction(device, pfn_vkCreateShaderModule, "vkCreateShaderModule");
    ok &= loadDeviceFunction(device, pfn_vkDestroyShaderModule, "vkDestroyShaderModule");
    ok &= loadDeviceFunction(device, pfn_vkCreateSampler, "vkCreateSampler");
    ok &= loadDeviceFunction(device, pfn_vkDestroySampler, "vkDestroySampler");
    ok &= loadDeviceFunction(device, pfn_vkCreatePipelineLayout, "vkCreatePipelineLayout");
    ok &= loadDeviceFunction(device, pfn_vkDestroyPipelineLayout, "vkDestroyPipelineLayout");
    ok &= loadDeviceFunction(device, pfn_vkCreateGraphicsPipelines, "vkCreateGraphicsPipelines");
    ok &= loadDeviceFunction(device, pfn_vkCreateComputePipelines, "vkCreateComputePipelines");
    ok &= loadDeviceFunction(device, pfn_vkCmdDispatch, "vkCmdDispatch");
    ok &= loadDeviceFunction(device, pfn_vkCmdCopyBuffer, "vkCmdCopyBuffer");
    ok &= loadDeviceFunction(device, pfn_vkDestroyPipeline, "vkDestroyPipeline");
    ok &= loadDeviceFunction(device, pfn_vkCmdBeginRenderPass, "vkCmdBeginRenderPass");
    ok &= loadDeviceFunction(device, pfn_vkCmdEndRenderPass, "vkCmdEndRenderPass");
    ok &= loadDeviceFunction(device, pfn_vkCmdSetViewport, "vkCmdSetViewport");
    ok &= loadDeviceFunction(device, pfn_vkCmdSetScissor, "vkCmdSetScissor");
    ok &= loadDeviceFunction(device, pfn_vkCmdBindPipeline, "vkCmdBindPipeline");
    ok &= loadDeviceFunction(device, pfn_vkCmdBindVertexBuffers, "vkCmdBindVertexBuffers");
    ok &= loadDeviceFunction(device, pfn_vkCmdBindIndexBuffer, "vkCmdBindIndexBuffer");
    ok &= loadDeviceFunction(device, pfn_vkCmdBindDescriptorSets, "vkCmdBindDescriptorSets");
    ok &= loadDeviceFunction(device, pfn_vkCmdDraw, "vkCmdDraw");
    ok &= loadDeviceFunction(device, pfn_vkCmdDrawIndexed, "vkCmdDrawIndexed");
    ok &= loadDeviceFunction(device, pfn_vkCmdPipelineBarrier, "vkCmdPipelineBarrier");
    ok &= loadDeviceFunction(device, pfn_vkCmdCopyImageToBuffer, "vkCmdCopyImageToBuffer");
    ok &= loadDeviceFunction(device, pfn_vkCmdCopyBufferToImage, "vkCmdCopyBufferToImage");
    if (!ok) {
        throw std::runtime_error("The Vulkan runtime is missing required device entry points");
    }
}

struct QueueFamilies {
    uint32_t graphicsFamily = UINT32_MAX;
    uint32_t presentFamily = UINT32_MAX;

    bool complete() const {
        return graphicsFamily != UINT32_MAX && presentFamily != UINT32_MAX;
    }
};

struct TransientBuffer {
    VkBuffer buffer = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
};

struct RetiredBuffer {
    VkBuffer buffer = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    void* mapped = nullptr;
    VkDeviceSize size = 0;
    int usage = 0;
};

struct RetiredTexture {
    VkImage image = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    VkImageView imageView = VK_NULL_HANDLE;
    VkSampler sampler = VK_NULL_HANDLE;
    std::vector<VkImageView> mipViews;
};

struct RetiredPipeline {
    VkPipeline pipeline = VK_NULL_HANDLE;
    VkPipelineLayout layout = VK_NULL_HANDLE;
    VkDescriptorSetLayout textureDescriptorSetLayout = VK_NULL_HANDLE;
    VkDescriptorSetLayout uniformDescriptorSetLayout = VK_NULL_HANDLE;
};

struct FrameDescriptorPool {
    VkDescriptorPool handle = VK_NULL_HANDLE;
    uint32_t used[5] = {}; // Sets, sampled images, uniform buffers, storage buffers, storage images.
};

struct UniformArena {
    TransientBuffer allocation;
    void* mapped = nullptr;
    VkDeviceSize capacity = 0;
    VkDeviceSize cursor = 0;
};

struct FrameSync {
    VkSemaphore imageAvailable = VK_NULL_HANDLE;
    VkFence inFlight = VK_NULL_HANDLE;
    VkCommandBuffer commandBuffer = VK_NULL_HANDLE;
    std::vector<FrameDescriptorPool> descriptorPools;
    size_t descriptorPoolIndex = 0;
    std::vector<UniformArena> uniformArenas;
    size_t uniformArenaIndex = 0;
    std::vector<RetiredBuffer> retiredBuffers;
    std::vector<RetiredBuffer> reusableBuffers;
    VkDeviceSize reusableBufferBytes = 0;
    std::vector<RetiredTexture> retiredTextures;
    std::vector<RetiredPipeline> retiredPipelines;
    std::vector<VkFramebuffer> retiredFramebuffers;
};

struct Context;

struct ShaderModule {
    std::string vertexEntry = "vertexMain";
    std::string fragmentEntry = "fragmentMain";
    Context* context = nullptr;
    VkShaderModule vertex = VK_NULL_HANDLE;
    VkShaderModule fragment = VK_NULL_HANDLE;
};

struct Pipeline {
    Context* context = nullptr;
    VkPipeline pipeline = VK_NULL_HANDLE;
    VkPipelineLayout layout = VK_NULL_HANDLE;
    VkDescriptorSetLayout textureDescriptorSetLayout = VK_NULL_HANDLE;
    VkDescriptorSetLayout uniformDescriptorSetLayout = VK_NULL_HANDLE;
    int sampledTextureCount = 0;
    bool uniformBufferEnabled = false;
    int uniformDescriptorSetIndex = 0;
    int computeBindingCount = 0;
    int computeGroupCount = 0;
    int computeBindings[64][3] = {}; // Physical group, binding and descriptor type.
};

struct Buffer {
    Context* context = nullptr;
    VkBuffer buffer = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    void* mapped = nullptr;
    VkDeviceSize size = 0;
    int usage = 0;
};

struct Texture {
    Context* context = nullptr;
    VkImage image = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    VkImageView imageView = VK_NULL_HANDLE;
    VkSampler sampler = VK_NULL_HANDLE;
    VkFormat format = VK_FORMAT_R8G8B8A8_UNORM;
    VkImageLayout layout = VK_IMAGE_LAYOUT_UNDEFINED;
    uint32_t width = 1;
    uint32_t height = 1;
    int wrapS = 0;
    int wrapT = 0;
    int filter = 0;
    int magFilter = 0;
    int mipFilter = 0;
    int mipLevels = 1;
    int samples = 1;
    int usage = 1;
    std::vector<VkImageView> mipViews;
    std::vector<std::vector<uint8_t>> uploadedLevels;
    uint64_t recordedSerial = 0;
};

struct DepthAttachment {
    VkImage image = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    VkImageView imageView = VK_NULL_HANDLE;
};

struct TargetPass {
    std::vector<int32_t> key;
    VkRenderPass pass = VK_NULL_HANDLE;
};

struct TargetFramebuffer {
    VkRenderPass pass = VK_NULL_HANDLE;
    std::vector<VkImageView> views;
    VkFramebuffer framebuffer = VK_NULL_HANDLE;
    uint32_t width = 0, height = 0;
};

struct Context {
    std::atomic<int> references{1};
    GLFWwindow* window = nullptr;
    VkInstance instance = VK_NULL_HANDLE;
    VkSurfaceKHR surface = VK_NULL_HANDLE;
    VkPhysicalDevice physicalDevice = VK_NULL_HANDLE;
    VkDevice device = VK_NULL_HANDLE;
    VkQueue graphicsQueue = VK_NULL_HANDLE;
    VkQueue presentQueue = VK_NULL_HANDLE;
    uint32_t graphicsQueueFamily = UINT32_MAX;
    uint32_t presentQueueFamily = UINT32_MAX;
    VkDeviceSize maxUniformBufferRange = 0;
    VkFormat surfaceFormat = VK_FORMAT_R8G8B8A8_UNORM;
    VkColorSpaceKHR colorSpace = VK_COLOR_SPACE_SRGB_NONLINEAR_KHR;
    VkExtent2D extent = {1, 1};
    VkSwapchainKHR swapchain = VK_NULL_HANDLE;
    std::vector<VkImage> swapchainImages;
    // A graphics fence does not complete the presentation engine's semaphore
    // wait. Reacquiring the same image makes its presentation semaphore reusable.
    std::vector<VkSemaphore> presentSemaphores;
    std::vector<VkImageView> imageViews;
    std::vector<DepthAttachment> depthAttachments;
    std::vector<VkFramebuffer> framebuffers;
    VkRenderPass renderPasses[2][2][2] = {};
    VkCommandPool commandPool = VK_NULL_HANDLE;
    std::vector<FrameSync> frames;
    uint32_t frameIndex = 0;
    uint32_t imageIndex = 0;
    int requestedWidth = 1;
    int requestedHeight = 1;
    bool vSync = true;
    bool preferMailboxPresentMode = true;
    bool swapchainTransferSrcSupported = false;
    bool frameStarted = false;
    bool renderPassStarted = false;
    bool pendingResize = false;
    std::vector<TargetPass> targetPasses;
    std::vector<TargetFramebuffer> targetFramebuffers;
    std::vector<int32_t> targetKey;
    std::vector<VkImageView> targetViews;
    VkExtent2D targetExtent = {1, 1};
    uint64_t recordingSerial = 0;
};

template <typename T>
T* ptr(int64_t handle) {
    return reinterpret_cast<T*>(static_cast<intptr_t>(handle));
}

int64_t handle(void* pointer) {
    return static_cast<int64_t>(reinterpret_cast<intptr_t>(pointer));
}

constexpr uint32_t DESCRIPTOR_POOL_CAPACITIES[5] = {1024, 4096, 1024, 1024, 1024};
constexpr VkDeviceSize UNIFORM_ARENA_BYTES = 1024 * 1024;
// Vulkan limits minUniformBufferOffsetAlignment to a power of two no larger than 256.
constexpr VkDeviceSize UNIFORM_ALIGNMENT = 256;
constexpr int MAX_TEXTURE_DESCRIPTOR_SLOTS = 16;
constexpr VkFormat DEPTH_FORMAT = VK_FORMAT_D32_SFLOAT;
constexpr uint64_t FRAME_FENCE_TIMEOUT_NS = 33000000ULL;
constexpr uint64_t FRAME_ACQUIRE_TIMEOUT_NS = 33000000ULL;
// Synchronous transfers own their temporary resources until the submission
// finishes. A pacing timeout must never release memory that the GPU still uses.
constexpr uint64_t TRANSFER_FENCE_TIMEOUT_NS = UINT64_MAX;

uint32_t findMemoryType(Context* context, uint32_t typeFilter, VkMemoryPropertyFlags properties);
void destroyRetiredResources(Context* context, FrameSync& frame, bool recycleBuffers = false);
void invalidateTargetFramebuffers(Context* context);
void destroyTargetPasses(Context* context);

VkDeviceSize physicalDeviceMaxUniformBufferRange(const VkPhysicalDeviceProperties& properties) {
#if defined(LIBFDX_USE_SYSTEM_VULKAN_SDK)
    return properties.limits.maxUniformBufferRange;
#else
    // The minimal ABI header stores VkPhysicalDeviceLimits and
    // VkPhysicalDeviceSparseProperties in one opaque byte array. Vulkan fixes
    // maxUniformBufferRange as the seventh uint32_t in VkPhysicalDeviceLimits.
    static_assert(offsetof(VkPhysicalDeviceProperties, limitsAndSparseProperties)
            % alignof(VkDeviceSize) == 0);
    constexpr size_t byteOffset = 6 * sizeof(uint32_t);
    static_assert(byteOffset + sizeof(uint32_t)
            <= sizeof(properties.limitsAndSparseProperties));
    uint32_t maxUniformBufferRange = 0;
    std::memcpy(&maxUniformBufferRange,
            properties.limitsAndSparseProperties + byteOffset,
            sizeof(maxUniformBufferRange));
    return static_cast<VkDeviceSize>(maxUniformBufferRange);
#endif
}

void check(VkResult result, const char* message) {
    if (result != VK_SUCCESS) {
        throw std::runtime_error(std::string(message) + ": " + std::to_string(result));
    }
}

bool waitForFenceOrTimeout(Context* context, VkFence fence, uint64_t timeoutNs, const char* reason) {
    VkResult waitResult = vkWaitForFences(context->device, 1, &fence, VK_TRUE, timeoutNs);
    if (waitResult == VK_TIMEOUT) {
        LOGW("desktop C++ Vulkan timed out waiting for %s", reason);
        return false;
    }
    check(waitResult, "Could not wait for desktop C++ Vulkan in-flight fence");
    return true;
}

bool waitForActiveFramesOrTimeout(Context* context, uint64_t timeoutNs, const char* reason) {
    if (context == nullptr || context->device == VK_NULL_HANDLE || context->frames.empty()) {
        return true;
    }
    for (FrameSync& frame : context->frames) {
        if (frame.inFlight == VK_NULL_HANDLE) {
            continue;
        }
        if (!waitForFenceOrTimeout(context, frame.inFlight, timeoutNs, reason)) {
            return false;
        }
    }
    return true;
}

void ensureNoActiveFramesOrThrow(Context* context, uint64_t timeoutNs, const char* reason) {
    if (!waitForActiveFramesOrTimeout(context, timeoutNs, reason)) {
        throw std::runtime_error(std::string("Timed out while waiting for desktop C++ Vulkan ")
                + reason);
    }
}

void waitDeviceIdleBeforeDestroy(Context* context, const char* resourceName) {
    if (context == nullptr || context->device == VK_NULL_HANDLE) {
        return;
    }
    // Disposal outside a recording frame must wait for ownership to return from
    // the GPU. A frame acquisition timeout is never permission to free live work.
    VkResult result = vkDeviceWaitIdle(context->device);
    if (result != VK_ERROR_DEVICE_LOST) check(result, resourceName);
}

void recreateSignaledFrameFence(Context* context, FrameSync& frame) {
    VkFenceCreateInfo fenceInfo{};
    fenceInfo.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;

    VkFence replacement = VK_NULL_HANDLE;
    check(vkCreateFence(context->device, &fenceInfo, nullptr, &replacement),
            "Could not recreate desktop C++ Vulkan in-flight fence");
    if (frame.inFlight != VK_NULL_HANDLE) {
        vkDestroyFence(context->device, frame.inFlight, nullptr);
    }
    frame.inFlight = replacement;
}

VkApplicationInfo desktopCppVulkanApplicationInfo() {
    VkApplicationInfo appInfo{};
    appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    appInfo.pApplicationName = "libfdx Desktop C++";
    appInfo.applicationVersion = VK_MAKE_VERSION(1, 0, 0);
    appInfo.pEngineName = "libfdx";
    appInfo.engineVersion = VK_MAKE_VERSION(1, 0, 0);
    appInfo.apiVersion = VK_API_VERSION_1_0;
    return appInfo;
}

const char* vkResultName(VkResult result) {
    switch (result) {
        case VK_SUCCESS:
            return "VK_SUCCESS";
        case VK_NOT_READY:
            return "VK_NOT_READY";
        case VK_TIMEOUT:
            return "VK_TIMEOUT";
        case VK_EVENT_SET:
            return "VK_EVENT_SET";
        case VK_EVENT_RESET:
            return "VK_EVENT_RESET";
        case VK_INCOMPLETE:
            return "VK_INCOMPLETE";
        case VK_ERROR_OUT_OF_HOST_MEMORY:
            return "VK_ERROR_OUT_OF_HOST_MEMORY";
        case VK_ERROR_OUT_OF_DEVICE_MEMORY:
            return "VK_ERROR_OUT_OF_DEVICE_MEMORY";
        case VK_ERROR_INITIALIZATION_FAILED:
            return "VK_ERROR_INITIALIZATION_FAILED";
        case VK_ERROR_DEVICE_LOST:
            return "VK_ERROR_DEVICE_LOST";
        case VK_ERROR_MEMORY_MAP_FAILED:
            return "VK_ERROR_MEMORY_MAP_FAILED";
        case VK_ERROR_LAYER_NOT_PRESENT:
            return "VK_ERROR_LAYER_NOT_PRESENT";
        case VK_ERROR_EXTENSION_NOT_PRESENT:
            return "VK_ERROR_EXTENSION_NOT_PRESENT";
        case VK_ERROR_FEATURE_NOT_PRESENT:
            return "VK_ERROR_FEATURE_NOT_PRESENT";
        case VK_ERROR_INCOMPATIBLE_DRIVER:
            return "VK_ERROR_INCOMPATIBLE_DRIVER";
        case VK_ERROR_TOO_MANY_OBJECTS:
            return "VK_ERROR_TOO_MANY_OBJECTS";
        case VK_ERROR_FORMAT_NOT_SUPPORTED:
            return "VK_ERROR_FORMAT_NOT_SUPPORTED";
        case VK_ERROR_SURFACE_LOST_KHR:
            return "VK_ERROR_SURFACE_LOST_KHR";
        case VK_ERROR_NATIVE_WINDOW_IN_USE_KHR:
            return "VK_ERROR_NATIVE_WINDOW_IN_USE_KHR";
        case VK_SUBOPTIMAL_KHR:
            return "VK_SUBOPTIMAL_KHR";
        case VK_ERROR_OUT_OF_DATE_KHR:
            return "VK_ERROR_OUT_OF_DATE_KHR";
        case VK_ERROR_INCOMPATIBLE_DISPLAY_KHR:
            return "VK_ERROR_INCOMPATIBLE_DISPLAY_KHR";
        default:
            return "VK_UNKNOWN_RESULT";
    }
}

std::vector<const char*> requiredInstanceExtensions() {
    ensureVulkanLoader();
    uint32_t count = 0;
    const char** extensions = glfwGetRequiredInstanceExtensions(&count);
    if (extensions == nullptr || count == 0) {
        throw std::runtime_error("GLFW did not provide desktop C++ Vulkan instance extensions");
    }
    std::vector<const char*> required;
    required.reserve(count);
    for (uint32_t i = 0; i < count; i++) {
        required.push_back(extensions[i]);
    }
    return required;
}

bool containsExtension(const std::vector<VkExtensionProperties>& extensions, const char* name) {
    for (const VkExtensionProperties& extension : extensions) {
        if (std::string(extension.extensionName) == name) {
            return true;
        }
    }
    return false;
}

std::vector<VkExtensionProperties> enumerateInstanceExtensions() {
    ensureVulkanLoader();
    uint32_t count = 0;
    VkResult result = vkEnumerateInstanceExtensionProperties(nullptr, &count, nullptr);
    if (result != VK_SUCCESS) {
        throw std::runtime_error(std::string("Could not enumerate desktop C++ Vulkan instance extension count: ")
                + vkResultName(result) + " (" + std::to_string(result) + ")");
    }
    std::vector<VkExtensionProperties> extensions(count);
    if (count > 0) {
        result = vkEnumerateInstanceExtensionProperties(nullptr, &count, extensions.data());
        if (result != VK_SUCCESS) {
            throw std::runtime_error(std::string("Could not enumerate desktop C++ Vulkan instance extensions: ")
                    + vkResultName(result) + " (" + std::to_string(result) + ")");
        }
    }
    return extensions;
}

std::string extensionNames(const std::vector<VkExtensionProperties>& extensions) {
    std::string names;
    for (const VkExtensionProperties& extension : extensions) {
        if (!names.empty()) {
            names += ", ";
        }
        names += extension.extensionName;
    }
    return names.empty() ? std::string("<none>") : names;
}

std::string requestedExtensionNames(const std::vector<const char*>& extensions) {
    std::string names;
    for (const char* extension : extensions) {
        if (!names.empty()) {
            names += ", ";
        }
        names += extension;
    }
    return names.empty() ? std::string("<none>") : names;
}

VkResult tryCreateDiagnosticInstance(const VkApplicationInfo& appInfo,
        const std::vector<const char*>& extensions) {
    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;
    createInfo.enabledExtensionCount = static_cast<uint32_t>(extensions.size());
    createInfo.ppEnabledExtensionNames = extensions.empty() ? nullptr : extensions.data();

    VkInstance instance = VK_NULL_HANDLE;
    VkResult result = vkCreateInstance(&createInfo, nullptr, &instance);
    if (result == VK_SUCCESS && instance != VK_NULL_HANDLE) {
        loadVulkanInstanceFunctions(instance);
        vkDestroyInstance(instance, nullptr);
    }
    return result;
}

void logInstanceCreateDiagnostics(const VkApplicationInfo& appInfo) {
    const std::vector<std::vector<const char*>> attempts = {{}, requiredInstanceExtensions()};
    for (const std::vector<const char*>& attempt : attempts) {
        VkResult result = tryCreateDiagnosticInstance(appInfo, attempt);
        LOGI("desktop C++ Vulkan diagnostic vkCreateInstance extensions=[%s] result=%s (%d)",
                requestedExtensionNames(attempt).c_str(), vkResultName(result), result);
    }
}

std::string probeInstanceFailure() {
    VkApplicationInfo appInfo = desktopCppVulkanApplicationInfo();
    std::vector<const char*> requiredExtensions = requiredInstanceExtensions();
    std::vector<VkExtensionProperties> availableExtensions = enumerateInstanceExtensions();
    for (const char* extension : requiredExtensions) {
        if (!containsExtension(availableExtensions, extension)) {
            return std::string("desktop C++ Vulkan is not usable because required instance extension ")
                    + extension + " is missing. Available instance extensions: "
                    + extensionNames(availableExtensions);
        }
    }

    VkResult result = tryCreateDiagnosticInstance(appInfo, requiredExtensions);
    if (result == VK_SUCCESS) {
        return "";
    }

    VkResult noExtensionResult = tryCreateDiagnosticInstance(appInfo, {});
    return std::string("desktop C++ Vulkan is not usable on this device: vkCreateInstance failed with ")
            + "required extensions [" + requestedExtensionNames(requiredExtensions) + "]: "
            + vkResultName(result) + " (" + std::to_string(result) + "); zero-extension probe result: "
            + vkResultName(noExtensionResult) + " (" + std::to_string(noExtensionResult)
            + "). Available instance extensions: " + extensionNames(availableExtensions);
}

std::vector<VkExtensionProperties> enumerateDeviceExtensions(VkPhysicalDevice device) {
    uint32_t count = 0;
    check(vkEnumerateDeviceExtensionProperties(device, nullptr, &count, nullptr),
            "Could not enumerate Vulkan device extension count");
    std::vector<VkExtensionProperties> extensions(count);
    if (count > 0) {
        check(vkEnumerateDeviceExtensionProperties(device, nullptr, &count, extensions.data()),
                "Could not enumerate Vulkan device extensions");
    }
    return extensions;
}

bool supportsNegativeViewport(VkPhysicalDevice device) {
    VkPhysicalDeviceProperties properties;
    vkGetPhysicalDeviceProperties(device, &properties);
    if (VK_VERSION_MAJOR(properties.apiVersion) > 1
            || (VK_VERSION_MAJOR(properties.apiVersion) == 1 && VK_VERSION_MINOR(properties.apiVersion) >= 1)) {
        return true;
    }
    return containsExtension(enumerateDeviceExtensions(device), VK_KHR_MAINTENANCE1_EXTENSION_NAME);
}

QueueFamilies findQueueFamilies(VkPhysicalDevice device, VkSurfaceKHR surface) {
    QueueFamilies families;
    uint32_t count = 0;
    vkGetPhysicalDeviceQueueFamilyProperties(device, &count, nullptr);
    std::vector<VkQueueFamilyProperties> properties(count);
    vkGetPhysicalDeviceQueueFamilyProperties(device, &count, properties.data());

    for (uint32_t i = 0; i < count; i++) {
        // A single queue orders rendering, compute and transfer commands.
        if ((properties[i].queueFlags & (VK_QUEUE_GRAPHICS_BIT | 0x2u)) == (VK_QUEUE_GRAPHICS_BIT | 0x2u)) {
            families.graphicsFamily = i;
        }
        VkBool32 presentSupport = VK_FALSE;
        vkGetPhysicalDeviceSurfaceSupportKHR(device, i, surface, &presentSupport);
        if (presentSupport == VK_TRUE) {
            families.presentFamily = i;
        }
        if (families.complete()) {
            break;
        }
    }
    return families;
}

VkSurfaceFormatKHR chooseSurfaceFormat(const std::vector<VkSurfaceFormatKHR>& formats) {
    if (formats.empty()) {
        throw std::runtime_error("desktop C++ Vulkan surface did not report any supported formats");
    }
    if (formats.size() == 1 && formats[0].format == VK_FORMAT_UNDEFINED) {
        return {VK_FORMAT_R8G8B8A8_UNORM, VK_COLOR_SPACE_SRGB_NONLINEAR_KHR};
    }

    const VkFormat preferredFormats[] = {
            VK_FORMAT_R8G8B8A8_UNORM,
            VK_FORMAT_B8G8R8A8_UNORM,
            VK_FORMAT_R8G8B8A8_SRGB,
            VK_FORMAT_B8G8R8A8_SRGB
    };
    for (VkFormat preferred : preferredFormats) {
        for (const VkSurfaceFormatKHR& format : formats) {
            if (format.format == preferred && format.colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                return format;
            }
        }
    }
    return formats[0];
}

VkPresentModeKHR choosePresentMode(VkPhysicalDevice device, VkSurfaceKHR surface, bool vSync,
        bool preferMailboxPresentMode) {
    uint32_t count = 0;
    check(vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, &count, nullptr),
            "Could not get desktop C++ Vulkan present mode count");
    std::vector<VkPresentModeKHR> modes(count);
    if (count > 0) {
        check(vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, &count, modes.data()),
                "Could not get desktop C++ Vulkan present modes");
    }

    if (vSync) {
        return VK_PRESENT_MODE_FIFO_KHR;
    }
    if (preferMailboxPresentMode
            && std::find(modes.begin(), modes.end(), VK_PRESENT_MODE_MAILBOX_KHR) != modes.end()) {
        return VK_PRESENT_MODE_MAILBOX_KHR;
    }
    if (std::find(modes.begin(), modes.end(), VK_PRESENT_MODE_IMMEDIATE_KHR) != modes.end()) {
        return VK_PRESENT_MODE_IMMEDIATE_KHR;
    }
    return VK_PRESENT_MODE_FIFO_KHR;
}

VkExtent2D chooseExtent(const VkSurfaceCapabilitiesKHR& capabilities, int requestedWidth, int requestedHeight) {
    if (capabilities.currentExtent.width != UINT32_MAX) {
        return capabilities.currentExtent;
    }
    VkExtent2D extent = {
            static_cast<uint32_t>(std::max(1, requestedWidth)),
            static_cast<uint32_t>(std::max(1, requestedHeight))
    };
    extent.width = std::max(capabilities.minImageExtent.width,
            std::min(capabilities.maxImageExtent.width, extent.width));
    extent.height = std::max(capabilities.minImageExtent.height,
            std::min(capabilities.maxImageExtent.height, extent.height));
    return extent;
}

VkCompositeAlphaFlagBitsKHR chooseCompositeAlpha(VkSurfaceCapabilitiesKHR capabilities) {
    const VkCompositeAlphaFlagBitsKHR options[] = {
            VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,
            VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
            VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
            VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR
    };
    for (VkCompositeAlphaFlagBitsKHR option : options) {
        if ((capabilities.supportedCompositeAlpha & option) != 0) {
            return option;
        }
    }
    return VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
}

VkRenderPass createRenderPass(Context* context, VkAttachmentLoadOp colorLoadOp,
        VkAttachmentStoreOp colorStoreOp, VkAttachmentLoadOp depthLoadOp) {
    VkAttachmentDescription attachments[2]{};
    attachments[0].format = context->surfaceFormat;
    attachments[0].samples = VK_SAMPLE_COUNT_1_BIT;
    attachments[0].loadOp = colorLoadOp;
    attachments[0].storeOp = colorStoreOp;
    attachments[0].stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    attachments[0].stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachments[0].initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    attachments[0].finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

    attachments[1].format = DEPTH_FORMAT;
    attachments[1].samples = VK_SAMPLE_COUNT_1_BIT;
    attachments[1].loadOp = depthLoadOp;
    attachments[1].storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    attachments[1].stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    attachments[1].stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    attachments[1].initialLayout = depthLoadOp == VK_ATTACHMENT_LOAD_OP_LOAD
            ? VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL
            : VK_IMAGE_LAYOUT_UNDEFINED;
    attachments[1].finalLayout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;

    VkAttachmentReference colorAttachmentRef{};
    colorAttachmentRef.attachment = 0;
    colorAttachmentRef.layout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;

    VkAttachmentReference depthAttachmentRef{};
    depthAttachmentRef.attachment = 1;
    depthAttachmentRef.layout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;

    VkSubpassDescription subpass{};
    subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
    subpass.colorAttachmentCount = 1;
    subpass.pColorAttachments = &colorAttachmentRef;
    subpass.pDepthStencilAttachment = &depthAttachmentRef;

    VkSubpassDependency dependencies[2]{};
    dependencies[0].srcSubpass = VK_SUBPASS_EXTERNAL;
    dependencies[0].dstSubpass = 0;
    dependencies[0].srcStageMask = VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
            | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT;
    dependencies[0].dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
    dependencies[0].srcAccessMask = VK_ACCESS_SHADER_READ_BIT
            | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
    dependencies[0].dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_READ_BIT
            | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
    dependencies[0].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;
    dependencies[1].srcSubpass = 0;
    dependencies[1].dstSubpass = VK_SUBPASS_EXTERNAL;
    dependencies[1].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT;
    dependencies[1].dstStageMask = VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
            | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
            | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
    dependencies[1].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
    dependencies[1].dstAccessMask = VK_ACCESS_SHADER_READ_BIT
            | VK_ACCESS_COLOR_ATTACHMENT_READ_BIT
            | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT
            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
    dependencies[1].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;

    VkRenderPassCreateInfo renderPassInfo{};
    renderPassInfo.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    renderPassInfo.attachmentCount = 2;
    renderPassInfo.pAttachments = attachments;
    renderPassInfo.subpassCount = 1;
    renderPassInfo.pSubpasses = &subpass;
    renderPassInfo.dependencyCount = 2;
    renderPassInfo.pDependencies = dependencies;

    VkRenderPass renderPass = VK_NULL_HANDLE;
    check(vkCreateRenderPass(context->device, &renderPassInfo, nullptr, &renderPass),
            "Could not create desktop C++ Vulkan render pass");
    return renderPass;
}

DepthAttachment createDepthAttachment(Context* context) {
    DepthAttachment depth{};

    VkImageCreateInfo imageInfo{};
    imageInfo.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    imageInfo.imageType = VK_IMAGE_TYPE_2D;
    imageInfo.extent = {context->extent.width, context->extent.height, 1};
    imageInfo.mipLevels = 1;
    imageInfo.arrayLayers = 1;
    imageInfo.format = DEPTH_FORMAT;
    imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
    imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    imageInfo.usage = VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
    imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
    imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    check(vkCreateImage(context->device, &imageInfo, nullptr, &depth.image),
            "Could not create desktop C++ Vulkan depth image");

    VkMemoryRequirements memoryRequirements;
    vkGetImageMemoryRequirements(context->device, depth.image, &memoryRequirements);

    VkMemoryAllocateInfo allocationInfo{};
    allocationInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocationInfo.allocationSize = memoryRequirements.size;
    allocationInfo.memoryTypeIndex = findMemoryType(context, memoryRequirements.memoryTypeBits,
            VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);

    try {
        check(vkAllocateMemory(context->device, &allocationInfo, nullptr, &depth.memory),
                "Could not allocate desktop C++ Vulkan depth memory");
        check(vkBindImageMemory(context->device, depth.image, depth.memory, 0),
                "Could not bind desktop C++ Vulkan depth memory");

        VkImageViewCreateInfo viewInfo{};
        viewInfo.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        viewInfo.image = depth.image;
        viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
        viewInfo.format = DEPTH_FORMAT;
        viewInfo.subresourceRange.aspectMask = VK_IMAGE_ASPECT_DEPTH_BIT;
        viewInfo.subresourceRange.baseMipLevel = 0;
        viewInfo.subresourceRange.levelCount = 1;
        viewInfo.subresourceRange.baseArrayLayer = 0;
        viewInfo.subresourceRange.layerCount = 1;
        check(vkCreateImageView(context->device, &viewInfo, nullptr, &depth.imageView),
                "Could not create desktop C++ Vulkan depth image view");
        return depth;
    } catch (...) {
        if (depth.imageView != VK_NULL_HANDLE) {
            vkDestroyImageView(context->device, depth.imageView, nullptr);
        }
        if (depth.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, depth.memory, nullptr);
        }
        if (depth.image != VK_NULL_HANDLE) {
            vkDestroyImage(context->device, depth.image, nullptr);
        }
        throw;
    }
}

void destroySwapchainResources(Context* context) {
    invalidateTargetFramebuffers(context);
    if (context->device == VK_NULL_HANDLE) {
        return;
    }
    for (VkFramebuffer framebuffer : context->framebuffers) {
        vkDestroyFramebuffer(context->device, framebuffer, nullptr);
    }
    context->framebuffers.clear();

    for (VkImageView imageView : context->imageViews) {
        vkDestroyImageView(context->device, imageView, nullptr);
    }
    context->imageViews.clear();

    for (DepthAttachment& depth : context->depthAttachments) {
        if (depth.imageView != VK_NULL_HANDLE) {
            vkDestroyImageView(context->device, depth.imageView, nullptr);
        }
        if (depth.image != VK_NULL_HANDLE) {
            vkDestroyImage(context->device, depth.image, nullptr);
        }
        if (depth.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, depth.memory, nullptr);
        }
    }
    context->depthAttachments.clear();
    for (VkSemaphore semaphore : context->presentSemaphores) {
        if (semaphore != VK_NULL_HANDLE) {
            vkDestroySemaphore(context->device, semaphore, nullptr);
        }
    }
    context->presentSemaphores.clear();
    context->swapchainImages.clear();

    for (int clear = 0; clear < 2; clear++) {
        for (int store = 0; store < 2; store++) {
            for (int depthClear = 0; depthClear < 2; depthClear++) {
                if (context->renderPasses[clear][store][depthClear] != VK_NULL_HANDLE) {
                    vkDestroyRenderPass(context->device, context->renderPasses[clear][store][depthClear],
                            nullptr);
                    context->renderPasses[clear][store][depthClear] = VK_NULL_HANDLE;
                }
            }
        }
    }
    if (context->swapchain != VK_NULL_HANDLE) {
        vkDestroySwapchainKHR(context->device, context->swapchain, nullptr);
        context->swapchain = VK_NULL_HANDLE;
    }
}

void createSwapchain(Context* context) {
    if (context->swapchain != VK_NULL_HANDLE) {
        // Recreation also retires presentation semaphores. Waiting only for
        // graphics fences is insufficient when presentation uses another queue.
        check(vkDeviceWaitIdle(context->device),
                "Could not idle desktop C++ Vulkan device before swapchain recreation");
    }
    destroySwapchainResources(context);

    VkSurfaceCapabilitiesKHR capabilities{};
    check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(context->physicalDevice, context->surface, &capabilities),
            "Could not get desktop C++ Vulkan surface capabilities");

    uint32_t formatCount = 0;
    check(vkGetPhysicalDeviceSurfaceFormatsKHR(context->physicalDevice, context->surface, &formatCount, nullptr),
            "Could not get desktop C++ Vulkan surface format count");
    std::vector<VkSurfaceFormatKHR> formats(formatCount);
    if (formatCount > 0) {
        check(vkGetPhysicalDeviceSurfaceFormatsKHR(context->physicalDevice, context->surface, &formatCount,
                formats.data()), "Could not get desktop C++ Vulkan surface formats");
    }

    VkSurfaceFormatKHR format = chooseSurfaceFormat(formats);
    context->surfaceFormat = format.format;
    context->colorSpace = format.colorSpace;
    context->extent = chooseExtent(capabilities, context->requestedWidth, context->requestedHeight);
    VkPresentModeKHR presentMode = choosePresentMode(context->physicalDevice, context->surface, context->vSync,
            context->preferMailboxPresentMode);
    LOGI("desktop C++ Vulkan swapchain selection: format=%d colorSpace=%d extent=%ux%u presentMode=%d minImages=%u maxImages=%u",
            context->surfaceFormat, context->colorSpace, context->extent.width, context->extent.height,
            presentMode, capabilities.minImageCount, capabilities.maxImageCount);

    uint32_t imageCount = capabilities.minImageCount + 1;
    if (capabilities.maxImageCount > 0 && imageCount > capabilities.maxImageCount) {
        imageCount = capabilities.maxImageCount;
    }

    context->swapchainTransferSrcSupported =
            (capabilities.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_SRC_BIT) != 0;
    VkImageUsageFlags imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    if (context->swapchainTransferSrcSupported) {
        imageUsage |= VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
    }

    VkSwapchainCreateInfoKHR createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
    createInfo.surface = context->surface;
    createInfo.minImageCount = imageCount;
    createInfo.imageFormat = context->surfaceFormat;
    createInfo.imageColorSpace = context->colorSpace;
    createInfo.imageExtent = context->extent;
    createInfo.imageArrayLayers = 1;
    createInfo.imageUsage = imageUsage;

    uint32_t queueFamilyIndices[] = {context->graphicsQueueFamily, context->presentQueueFamily};
    if (context->graphicsQueueFamily != context->presentQueueFamily) {
        createInfo.imageSharingMode = VK_SHARING_MODE_CONCURRENT;
        createInfo.queueFamilyIndexCount = 2;
        createInfo.pQueueFamilyIndices = queueFamilyIndices;
    } else {
        createInfo.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
    }

    createInfo.preTransform = capabilities.currentTransform;
    createInfo.compositeAlpha = chooseCompositeAlpha(capabilities);
    createInfo.presentMode = presentMode;
    createInfo.clipped = VK_TRUE;
    createInfo.oldSwapchain = VK_NULL_HANDLE;

    check(vkCreateSwapchainKHR(context->device, &createInfo, nullptr, &context->swapchain),
            "Could not create desktop C++ Vulkan swapchain");

    uint32_t swapchainImageCount = 0;
    check(vkGetSwapchainImagesKHR(context->device, context->swapchain, &swapchainImageCount, nullptr),
            "Could not get desktop C++ Vulkan swapchain image count");
    LOGI("desktop C++ Vulkan swapchain created with %u images", swapchainImageCount);
    context->swapchainImages.resize(swapchainImageCount);
    check(vkGetSwapchainImagesKHR(context->device, context->swapchain, &swapchainImageCount,
            context->swapchainImages.data()), "Could not get desktop C++ Vulkan swapchain images");

    context->presentSemaphores.resize(context->swapchainImages.size(), VK_NULL_HANDLE);
    VkSemaphoreCreateInfo semaphoreInfo{};
    semaphoreInfo.sType = VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
    for (VkSemaphore& semaphore : context->presentSemaphores) {
        check(vkCreateSemaphore(context->device, &semaphoreInfo, nullptr, &semaphore),
                "Could not create desktop C++ Vulkan presentation semaphore");
    }

    context->imageViews.resize(context->swapchainImages.size());
    for (size_t i = 0; i < context->swapchainImages.size(); i++) {
        VkImageViewCreateInfo imageViewInfo{};
        imageViewInfo.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        imageViewInfo.image = context->swapchainImages[i];
        imageViewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
        imageViewInfo.format = context->surfaceFormat;
        imageViewInfo.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        imageViewInfo.subresourceRange.baseMipLevel = 0;
        imageViewInfo.subresourceRange.levelCount = 1;
        imageViewInfo.subresourceRange.baseArrayLayer = 0;
        imageViewInfo.subresourceRange.layerCount = 1;
        check(vkCreateImageView(context->device, &imageViewInfo, nullptr, &context->imageViews[i]),
                "Could not create desktop C++ Vulkan swapchain image view");
    }

    for (int clear = 0; clear < 2; clear++) {
        for (int store = 0; store < 2; store++) {
            for (int depthClear = 0; depthClear < 2; depthClear++) {
                context->renderPasses[clear][store][depthClear] = createRenderPass(context,
                        clear != 0 ? VK_ATTACHMENT_LOAD_OP_CLEAR : VK_ATTACHMENT_LOAD_OP_LOAD,
                        store != 0 ? VK_ATTACHMENT_STORE_OP_STORE : VK_ATTACHMENT_STORE_OP_DONT_CARE,
                        depthClear != 0 ? VK_ATTACHMENT_LOAD_OP_CLEAR : VK_ATTACHMENT_LOAD_OP_LOAD);
            }
        }
    }

    context->depthAttachments.resize(context->imageViews.size());
    for (size_t i = 0; i < context->depthAttachments.size(); i++) {
        context->depthAttachments[i] = createDepthAttachment(context);
    }

    context->framebuffers.resize(context->imageViews.size());
    for (size_t i = 0; i < context->imageViews.size(); i++) {
        VkImageView attachments[] = {context->imageViews[i], context->depthAttachments[i].imageView};
        VkFramebufferCreateInfo framebufferInfo{};
        framebufferInfo.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
        framebufferInfo.renderPass = context->renderPasses[1][1][1];
        framebufferInfo.attachmentCount = 2;
        framebufferInfo.pAttachments = attachments;
        framebufferInfo.width = context->extent.width;
        framebufferInfo.height = context->extent.height;
        framebufferInfo.layers = 1;
        check(vkCreateFramebuffer(context->device, &framebufferInfo, nullptr, &context->framebuffers[i]),
                "Could not create desktop C++ Vulkan framebuffer");
    }
    context->pendingResize = false;
}

void recoverFailedFrame(Context* context, const char* operation) {
    if (context == nullptr) {
        return;
    }
    context->frameStarted = false;
    context->renderPassStarted = false;
    if (context->device == VK_NULL_HANDLE || context->swapchain == VK_NULL_HANDLE) {
        return;
    }
    try {
        ensureNoActiveFramesOrThrow(context, FRAME_FENCE_TIMEOUT_NS, "desktop C++ Vulkan frame recovery");
    } catch (const std::exception& error) {
        LOGW("Could not confirm desktop C++ Vulkan frame work completion after failed %s: %s",
                operation, error.what());
        return;
    }
    for (FrameSync& frame : context->frames) {
        destroyRetiredResources(context, frame);
    }
    if (!context->frames.empty()) {
        FrameSync& frame = context->frames[context->frameIndex % context->frames.size()];
        VkResult resetResult = vkResetCommandBuffer(frame.commandBuffer, 0);
        if (resetResult != VK_SUCCESS) {
            LOGW("Could not reset desktop C++ Vulkan command buffer after failed %s: %d",
                    operation, resetResult);
        }
    }
    try {
        createSwapchain(context);
    } catch (const std::exception& error) {
        LOGW("Could not recreate desktop C++ Vulkan swapchain after failed %s: %s",
                operation, error.what());
    }
}

void createInstance(Context* context) {
    ensureVulkanLoader();
    VkApplicationInfo appInfo = desktopCppVulkanApplicationInfo();

    std::vector<const char*> extensions = requiredInstanceExtensions();
    std::vector<VkExtensionProperties> availableExtensions = enumerateInstanceExtensions();
    LOGI("desktop C++ Vulkan available instance extension count: %zu", availableExtensions.size());
    LOGI("desktop C++ Vulkan requested instance extensions: %s",
            requestedExtensionNames(extensions).c_str());
    for (const char* extension : extensions) {
        if (!containsExtension(availableExtensions, extension)) {
            throw std::runtime_error(std::string("Required desktop C++ Vulkan instance extension is missing: ")
                    + extension + ". Available extensions: " + extensionNames(availableExtensions));
        }
    }

    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;
    createInfo.enabledExtensionCount = static_cast<uint32_t>(extensions.size());
    createInfo.ppEnabledExtensionNames = extensions.data();

    VkResult result = vkCreateInstance(&createInfo, nullptr, &context->instance);
    if (result != VK_SUCCESS) {
        logInstanceCreateDiagnostics(appInfo);
        throw std::runtime_error(std::string("Could not create desktop C++ Vulkan instance with extensions [")
                + requestedExtensionNames(extensions) + "]: " + vkResultName(result) + " ("
                + std::to_string(result) + ")");
    }
    loadVulkanInstanceFunctions(context->instance);
    LOGI("desktop C++ Vulkan instance created");
}

void createSurface(Context* context) {
    check(glfwCreateWindowSurface(context->instance, context->window, nullptr, &context->surface),
            "Could not create GLFW desktop C++ Vulkan surface");
    LOGI("desktop C++ Vulkan surface created");
}

void pickPhysicalDevice(Context* context) {
    uint32_t count = 0;
    check(vkEnumeratePhysicalDevices(context->instance, &count, nullptr),
            "Could not enumerate desktop C++ Vulkan physical device count");
    if (count == 0) {
        throw std::runtime_error("No desktop C++ Vulkan physical devices are available");
    }
    LOGI("desktop C++ Vulkan physical devices available: %u", count);
    std::vector<VkPhysicalDevice> devices(count);
    check(vkEnumeratePhysicalDevices(context->instance, &count, devices.data()),
            "Could not enumerate desktop C++ Vulkan physical devices");

    for (VkPhysicalDevice device : devices) {
        VkPhysicalDeviceProperties properties;
        vkGetPhysicalDeviceProperties(device, &properties);
        LOGI("desktop C++ Vulkan device candidate: %s api=%u.%u.%u driver=%u",
                properties.deviceName,
                VK_VERSION_MAJOR(properties.apiVersion),
                VK_VERSION_MINOR(properties.apiVersion),
                VK_VERSION_PATCH(properties.apiVersion),
                properties.driverVersion);
        QueueFamilies families = findQueueFamilies(device, context->surface);
        if (!families.complete()) {
            LOGW("Skipping desktop C++ Vulkan device %s: missing graphics/present queue family",
                    properties.deviceName);
            continue;
        }
        LOGI("desktop C++ Vulkan device %s queue families: graphics=%u present=%u",
                properties.deviceName, families.graphicsFamily, families.presentFamily);
        std::vector<VkExtensionProperties> extensions = enumerateDeviceExtensions(device);
        LOGI("desktop C++ Vulkan device extension count for %s: %zu",
                properties.deviceName, extensions.size());
        if (!containsExtension(extensions, VK_KHR_SWAPCHAIN_EXTENSION_NAME)) {
            LOGW("Skipping desktop C++ Vulkan device %s: missing %s",
                    properties.deviceName, VK_KHR_SWAPCHAIN_EXTENSION_NAME);
            continue;
        }
        if (!supportsNegativeViewport(device)) {
            LOGW("Skipping desktop C++ Vulkan device %s: Vulkan 1.1 or %s required for negative viewport",
                    properties.deviceName, VK_KHR_MAINTENANCE1_EXTENSION_NAME);
            continue;
        }
        context->physicalDevice = device;
        context->graphicsQueueFamily = families.graphicsFamily;
        context->presentQueueFamily = families.presentFamily;
        LOGI("desktop C++ Vulkan selected physical device: %s", properties.deviceName);
        return;
    }
    throw std::runtime_error("No desktop C++ Vulkan device supports graphics, presentation, swapchain, and negative viewport");
}

void createDevice(Context* context) {
    float queuePriority = 1.0f;
    std::vector<VkDeviceQueueCreateInfo> queueCreateInfos;
    VkDeviceQueueCreateInfo graphicsQueueInfo{};
    graphicsQueueInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    graphicsQueueInfo.queueFamilyIndex = context->graphicsQueueFamily;
    graphicsQueueInfo.queueCount = 1;
    graphicsQueueInfo.pQueuePriorities = &queuePriority;
    queueCreateInfos.push_back(graphicsQueueInfo);

    if (context->presentQueueFamily != context->graphicsQueueFamily) {
        VkDeviceQueueCreateInfo presentQueueInfo{};
        presentQueueInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        presentQueueInfo.queueFamilyIndex = context->presentQueueFamily;
        presentQueueInfo.queueCount = 1;
        presentQueueInfo.pQueuePriorities = &queuePriority;
        queueCreateInfos.push_back(presentQueueInfo);
    }

    std::vector<const char*> extensions = {VK_KHR_SWAPCHAIN_EXTENSION_NAME};
    VkPhysicalDeviceProperties properties;
    vkGetPhysicalDeviceProperties(context->physicalDevice, &properties);
    context->maxUniformBufferRange = physicalDeviceMaxUniformBufferRange(properties);
    bool deviceIsVulkan11 = VK_VERSION_MAJOR(properties.apiVersion) > 1
            || (VK_VERSION_MAJOR(properties.apiVersion) == 1 && VK_VERSION_MINOR(properties.apiVersion) >= 1);
    if (!deviceIsVulkan11) {
        extensions.push_back(VK_KHR_MAINTENANCE1_EXTENSION_NAME);
    }
    LOGI("desktop C++ Vulkan requested device extensions: %s", requestedExtensionNames(extensions).c_str());

    VkPhysicalDeviceFeatures features{};
    typedef void (VKAPI_PTR *GetFeatures)(VkPhysicalDevice, VkPhysicalDeviceFeatures*);
    GetFeatures getFeatures = reinterpret_cast<GetFeatures>(pfn_vkGetInstanceProcAddr(context->instance, "vkGetPhysicalDeviceFeatures"));
    if (getFeatures != nullptr) getFeatures(context->physicalDevice, &features);
    VkDeviceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    createInfo.queueCreateInfoCount = static_cast<uint32_t>(queueCreateInfos.size());
    createInfo.pQueueCreateInfos = queueCreateInfos.data();
    createInfo.pEnabledFeatures = &features;
    createInfo.enabledExtensionCount = static_cast<uint32_t>(extensions.size());
    createInfo.ppEnabledExtensionNames = extensions.data();

    VkResult result = vkCreateDevice(context->physicalDevice, &createInfo, nullptr, &context->device);
    if (result != VK_SUCCESS) {
        throw std::runtime_error(std::string("Could not create desktop C++ Vulkan logical device with extensions [")
                + requestedExtensionNames(extensions) + "]: " + vkResultName(result) + " ("
                + std::to_string(result) + ")");
    }
    loadVulkanDeviceFunctions(context->device);
    vkGetDeviceQueue(context->device, context->graphicsQueueFamily, 0, &context->graphicsQueue);
    vkGetDeviceQueue(context->device, context->presentQueueFamily, 0, &context->presentQueue);
    LOGI("desktop C++ Vulkan logical device created");
}

VkDescriptorPool createFrameDescriptorPool(Context* context) {
    VkDescriptorPoolSize poolSizes[4]{};
    poolSizes[0].type = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
    poolSizes[0].descriptorCount = DESCRIPTOR_POOL_CAPACITIES[1];
    poolSizes[1].type = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
    poolSizes[1].descriptorCount = DESCRIPTOR_POOL_CAPACITIES[2];
    poolSizes[2].type = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
    poolSizes[2].descriptorCount = DESCRIPTOR_POOL_CAPACITIES[3];
    poolSizes[3].type = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
    poolSizes[3].descriptorCount = DESCRIPTOR_POOL_CAPACITIES[4];

    VkDescriptorPoolCreateInfo poolInfo{};
    poolInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
    poolInfo.maxSets = DESCRIPTOR_POOL_CAPACITIES[0];
    poolInfo.poolSizeCount = 4;
    poolInfo.pPoolSizes = poolSizes;

    VkDescriptorPool descriptorPool = VK_NULL_HANDLE;
    check(vkCreateDescriptorPool(context->device, &poolInfo, nullptr, &descriptorPool),
            "Could not create desktop C++ Vulkan frame descriptor pool");
    return descriptorPool;
}

void destroyUniformArenas(Context* context, FrameSync& frame) {
    for (UniformArena& arena : frame.uniformArenas) {
        TransientBuffer& allocation = arena.allocation;
        if (arena.mapped != nullptr) {
            vkUnmapMemory(context->device, allocation.memory);
        }
        if (allocation.buffer != VK_NULL_HANDLE) {
            vkDestroyBuffer(context->device, allocation.buffer, nullptr);
        }
        if (allocation.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, allocation.memory, nullptr);
        }
    }
    frame.uniformArenas.clear();
}

void destroyBufferAllocation(Context* context, const RetiredBuffer& allocation) {
    if (allocation.mapped != nullptr && allocation.memory != VK_NULL_HANDLE)
        vkUnmapMemory(context->device, allocation.memory);
    if (allocation.buffer != VK_NULL_HANDLE)
        vkDestroyBuffer(context->device, allocation.buffer, nullptr);
    if (allocation.memory != VK_NULL_HANDLE)
        vkFreeMemory(context->device, allocation.memory, nullptr);
}

void destroyRetiredResources(Context* context, FrameSync& frame, bool recycleBuffers) {
    for (VkFramebuffer framebuffer : frame.retiredFramebuffers)
        vkDestroyFramebuffer(context->device, framebuffer, nullptr);
    frame.retiredFramebuffers.clear();
    for (RetiredBuffer& allocation : frame.retiredBuffers) {
        // Only allocations retired by a rewrite enter the cache. This function
        // runs after the owning frame's fence, so recorded commands are finished.
        if (recycleBuffers && allocation.size != 0 && frame.reusableBuffers.size() < 256
                && allocation.size <= 64 * 1024 * 1024 - frame.reusableBufferBytes) {
            try {
                frame.reusableBuffers.push_back(allocation);
                frame.reusableBufferBytes += allocation.size;
                continue;
            } catch (const std::bad_alloc&) {
                // Caching is optional; release normally if host memory is exhausted.
            }
        }
        destroyBufferAllocation(context, allocation);
    }
    frame.retiredBuffers.clear();
    if (!recycleBuffers) {
        for (const RetiredBuffer& allocation : frame.reusableBuffers)
            destroyBufferAllocation(context, allocation);
        frame.reusableBuffers.clear();
        frame.reusableBufferBytes = 0;
    }
    for (RetiredTexture& allocation : frame.retiredTextures) {
        for (VkImageView view : allocation.mipViews)
            vkDestroyImageView(context->device, view, nullptr);
        if (allocation.sampler != VK_NULL_HANDLE) {
            vkDestroySampler(context->device, allocation.sampler, nullptr);
        }
        if (allocation.imageView != VK_NULL_HANDLE) {
            vkDestroyImageView(context->device, allocation.imageView, nullptr);
        }
        if (allocation.image != VK_NULL_HANDLE) {
            vkDestroyImage(context->device, allocation.image, nullptr);
        }
        if (allocation.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, allocation.memory, nullptr);
        }
    }
    frame.retiredTextures.clear();
    for (RetiredPipeline& allocation : frame.retiredPipelines) {
        if (allocation.pipeline != VK_NULL_HANDLE) {
            vkDestroyPipeline(context->device, allocation.pipeline, nullptr);
        }
        if (allocation.layout != VK_NULL_HANDLE) {
            vkDestroyPipelineLayout(context->device, allocation.layout, nullptr);
        }
        if (allocation.uniformDescriptorSetLayout != VK_NULL_HANDLE) {
            vkDestroyDescriptorSetLayout(context->device, allocation.uniformDescriptorSetLayout, nullptr);
        }
        if (allocation.textureDescriptorSetLayout != VK_NULL_HANDLE) {
            vkDestroyDescriptorSetLayout(context->device, allocation.textureDescriptorSetLayout, nullptr);
        }
    }
    frame.retiredPipelines.clear();
}

void createCommandResources(Context* context, int framesInFlight) {
    VkCommandPoolCreateInfo poolInfo{};
    poolInfo.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    poolInfo.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    poolInfo.queueFamilyIndex = context->graphicsQueueFamily;
    check(vkCreateCommandPool(context->device, &poolInfo, nullptr, &context->commandPool),
            "Could not create desktop C++ Vulkan command pool");

    int actualFramesInFlight = std::max(1, std::min(3, framesInFlight));
    context->frames.resize(static_cast<size_t>(actualFramesInFlight));

    std::vector<VkCommandBuffer> commandBuffers(context->frames.size());
    VkCommandBufferAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    allocateInfo.commandPool = context->commandPool;
    allocateInfo.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    allocateInfo.commandBufferCount = static_cast<uint32_t>(commandBuffers.size());
    check(vkAllocateCommandBuffers(context->device, &allocateInfo, commandBuffers.data()),
            "Could not allocate desktop C++ Vulkan command buffers");

    VkSemaphoreCreateInfo semaphoreInfo{};
    semaphoreInfo.sType = VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
    VkFenceCreateInfo fenceInfo{};
    fenceInfo.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;

    for (size_t i = 0; i < context->frames.size(); i++) {
        context->frames[i].commandBuffer = commandBuffers[i];
        check(vkCreateSemaphore(context->device, &semaphoreInfo, nullptr, &context->frames[i].imageAvailable),
                "Could not create desktop C++ Vulkan image-available semaphore");
        check(vkCreateFence(context->device, &fenceInfo, nullptr, &context->frames[i].inFlight),
                "Could not create desktop C++ Vulkan in-flight fence");
    }
}

void destroyContext(Context* context) {
    if (context == nullptr) {
        return;
    }
    if (context->device != VK_NULL_HANDLE) {
        waitDeviceIdleBeforeDestroy(context, "Vulkan context shutdown");
        destroySwapchainResources(context);
        destroyTargetPasses(context);
        for (FrameSync& frame : context->frames) {
            destroyUniformArenas(context, frame);
            destroyRetiredResources(context, frame);
            for (FrameDescriptorPool& pool : frame.descriptorPools) {
                vkDestroyDescriptorPool(context->device, pool.handle, nullptr);
            }
            if (frame.imageAvailable != VK_NULL_HANDLE) {
                vkDestroySemaphore(context->device, frame.imageAvailable, nullptr);
            }
            if (frame.inFlight != VK_NULL_HANDLE) {
                vkDestroyFence(context->device, frame.inFlight, nullptr);
            }
        }
        if (context->commandPool != VK_NULL_HANDLE) {
            vkDestroyCommandPool(context->device, context->commandPool, nullptr);
        }
        vkDestroyDevice(context->device, nullptr);
    }
    if (context->surface != VK_NULL_HANDLE && context->instance != VK_NULL_HANDLE) {
        vkDestroySurfaceKHR(context->instance, context->surface, nullptr);
    }
    if (context->instance != VK_NULL_HANDLE) {
        vkDestroyInstance(context->instance, nullptr);
    }
    delete context;
}

VkRenderPass selectRenderPass(Context* context, bool clear, bool store, bool depthClear) {
    return context->renderPasses[clear ? 1 : 0][store ? 1 : 0][depthClear ? 1 : 0];
}

FrameSync& currentFrame(Context* context) {
    return context->frames[context->frameIndex % context->frames.size()];
}

uint32_t findMemoryType(Context* context, uint32_t typeFilter, VkMemoryPropertyFlags properties) {
    VkPhysicalDeviceMemoryProperties memoryProperties;
    vkGetPhysicalDeviceMemoryProperties(context->physicalDevice, &memoryProperties);
    for (uint32_t i = 0; i < memoryProperties.memoryTypeCount; i++) {
        if ((typeFilter & (1u << i)) != 0
                && (memoryProperties.memoryTypes[i].propertyFlags & properties) == properties) {
            return i;
        }
    }
    throw std::runtime_error("Could not find suitable desktop C++ Vulkan memory type");
}

struct ReadbackBuffer {
    VkBuffer buffer = VK_NULL_HANDLE;
    VkDeviceMemory memory = VK_NULL_HANDLE;
    VkDeviceSize size = 0;
};

ReadbackBuffer createReadbackBuffer(Context* context, VkDeviceSize size) {
    ReadbackBuffer readback{};
    readback.size = size;

    VkBufferCreateInfo bufferInfo{};
    bufferInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bufferInfo.size = size;
    bufferInfo.usage = VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    bufferInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    check(vkCreateBuffer(context->device, &bufferInfo, nullptr, &readback.buffer),
            "Could not create desktop C++ Vulkan readback buffer");

    VkMemoryRequirements memoryRequirements;
    vkGetBufferMemoryRequirements(context->device, readback.buffer, &memoryRequirements);

    VkMemoryAllocateInfo allocationInfo{};
    allocationInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocationInfo.allocationSize = memoryRequirements.size;
    allocationInfo.memoryTypeIndex = findMemoryType(context, memoryRequirements.memoryTypeBits,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
    try {
        check(vkAllocateMemory(context->device, &allocationInfo, nullptr, &readback.memory),
                "Could not allocate desktop C++ Vulkan readback memory");
        check(vkBindBufferMemory(context->device, readback.buffer, readback.memory, 0),
                "Could not bind desktop C++ Vulkan readback memory");
        return readback;
    } catch (...) {
        if (readback.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, readback.memory, nullptr);
        }
        if (readback.buffer != VK_NULL_HANDLE) {
            vkDestroyBuffer(context->device, readback.buffer, nullptr);
        }
        throw;
    }
}

void destroyReadbackBuffer(Context* context, ReadbackBuffer* readback) {
    if (readback->buffer != VK_NULL_HANDLE) {
        vkDestroyBuffer(context->device, readback->buffer, nullptr);
        readback->buffer = VK_NULL_HANDLE;
    }
    if (readback->memory != VK_NULL_HANDLE) {
        vkFreeMemory(context->device, readback->memory, nullptr);
        readback->memory = VK_NULL_HANDLE;
    }
}

void transitionSwapchainImageLayout(VkCommandBuffer commandBuffer, VkImage image,
        VkImageLayout oldLayout, VkImageLayout newLayout) {
    VkImageMemoryBarrier barrier{};
    barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    barrier.oldLayout = oldLayout;
    barrier.newLayout = newLayout;
    barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.image = image;
    barrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    barrier.subresourceRange.baseMipLevel = 0;
    barrier.subresourceRange.levelCount = 1;
    barrier.subresourceRange.baseArrayLayer = 0;
    barrier.subresourceRange.layerCount = 1;

    VkPipelineStageFlags sourceStage;
    VkPipelineStageFlags destinationStage;
    if (oldLayout == VK_IMAGE_LAYOUT_PRESENT_SRC_KHR && newLayout == VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL) {
        barrier.srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        sourceStage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        destinationStage = VK_PIPELINE_STAGE_TRANSFER_BIT;
    } else if (oldLayout == VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL && newLayout == VK_IMAGE_LAYOUT_PRESENT_SRC_KHR) {
        barrier.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        barrier.dstAccessMask = 0;
        sourceStage = VK_PIPELINE_STAGE_TRANSFER_BIT;
        destinationStage = VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
    } else {
        throw std::runtime_error("Unsupported desktop C++ Vulkan swapchain layout transition");
    }

    vkCmdPipelineBarrier(commandBuffer, sourceStage, destinationStage, 0,
            0, nullptr, 0, nullptr, 1, &barrier);
}

void recordReadbackCopy(Context* context, ReadbackBuffer* readback) {
    VkCommandBuffer commandBuffer = currentFrame(context).commandBuffer;
    VkImage image = context->swapchainImages[context->imageIndex];
    transitionSwapchainImageLayout(commandBuffer, image, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR,
            VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);

    VkBufferImageCopy region{};
    region.bufferOffset = 0;
    region.bufferRowLength = 0;
    region.bufferImageHeight = 0;
    region.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    region.imageSubresource.mipLevel = 0;
    region.imageSubresource.baseArrayLayer = 0;
    region.imageSubresource.layerCount = 1;
    region.imageOffset = {0, 0, 0};
    region.imageExtent = {context->extent.width, context->extent.height, 1};
    vkCmdCopyImageToBuffer(commandBuffer, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
            readback->buffer, 1, &region);

    transitionSwapchainImageLayout(commandBuffer, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
            VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
}

void submitAndPresentFrame(Context* context, bool waitForCompletion) {
    if (context->renderPassStarted) {
        vkCmdEndRenderPass(currentFrame(context).commandBuffer);
        context->renderPassStarted = false;
    }
    FrameSync& frame = currentFrame(context);
    check(vkEndCommandBuffer(frame.commandBuffer), "Could not end desktop C++ Vulkan command buffer");

    VkSemaphore waitSemaphores[] = {frame.imageAvailable};
    VkPipelineStageFlags waitStages[] = {VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT};
    VkSemaphore signalSemaphores[] = {context->presentSemaphores[context->imageIndex]};

    VkSubmitInfo submitInfo{};
    submitInfo.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    submitInfo.waitSemaphoreCount = 1;
    submitInfo.pWaitSemaphores = waitSemaphores;
    submitInfo.pWaitDstStageMask = waitStages;
    submitInfo.commandBufferCount = 1;
    submitInfo.pCommandBuffers = &frame.commandBuffer;
    submitInfo.signalSemaphoreCount = 1;
    submitInfo.pSignalSemaphores = signalSemaphores;

    check(vkResetFences(context->device, 1, &frame.inFlight),
            "Could not reset desktop C++ Vulkan in-flight fence before submit");
    VkResult submitResult = vkQueueSubmit(context->graphicsQueue, 1, &submitInfo, frame.inFlight);
    if (submitResult != VK_SUCCESS) {
        recreateSignaledFrameFence(context, frame);
        throw std::runtime_error("Could not submit desktop C++ Vulkan command buffer: "
                + std::to_string(submitResult));
    }
    if (waitForCompletion) {
        if (!waitForFenceOrTimeout(context, frame.inFlight, TRANSFER_FENCE_TIMEOUT_NS,
                "desktop C++ Vulkan readback fence")) {
            throw std::runtime_error("Could not wait for desktop C++ Vulkan readback fence");
        }
    }

    VkSwapchainKHR swapchains[] = {context->swapchain};
    VkPresentInfoKHR presentInfo{};
    presentInfo.sType = VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
    presentInfo.waitSemaphoreCount = 1;
    presentInfo.pWaitSemaphores = signalSemaphores;
    presentInfo.swapchainCount = 1;
    presentInfo.pSwapchains = swapchains;
    presentInfo.pImageIndices = &context->imageIndex;

    VkResult presentResult = vkQueuePresentKHR(context->presentQueue, &presentInfo);
    context->frameStarted = false;
    context->frameIndex = (context->frameIndex + 1) % static_cast<uint32_t>(context->frames.size());

    if (presentResult != VK_SUCCESS && presentResult != VK_ERROR_OUT_OF_DATE_KHR
            && presentResult != VK_SUBOPTIMAL_KHR) {
        throw std::runtime_error("Could not present desktop C++ Vulkan frame: " + std::to_string(presentResult));
    }
    if (presentResult == VK_ERROR_OUT_OF_DATE_KHR || presentResult == VK_SUBOPTIMAL_KHR
            || context->pendingResize) {
        createSwapchain(context);
    }
}

void copyReadbackToJava(Context* context, ReadbackBuffer* readback, void* target, int targetSize) {
    int width = static_cast<int>(context->extent.width);
    int height = static_cast<int>(context->extent.height);
    int byteCount = width * height * 4;
    if (targetSize < byteCount) {
        throw std::runtime_error("desktop C++ Vulkan readback target buffer is too small");
    }
    void* mapped = nullptr;
    check(vkMapMemory(context->device, readback->memory, 0, readback->size, 0, &mapped),
            "Could not map desktop C++ Vulkan readback memory");
    try {
        const uint8_t* source = static_cast<const uint8_t*>(mapped);
        uint8_t* destination = static_cast<uint8_t*>(target);
        bool bgra = context->surfaceFormat == VK_FORMAT_B8G8R8A8_UNORM
                || context->surfaceFormat == VK_FORMAT_B8G8R8A8_SRGB;
        size_t out = 0;
        for (int y = height - 1; y >= 0; y--) {
            size_t rowOffset = static_cast<size_t>(y) * static_cast<size_t>(width) * 4u;
            for (int x = 0; x < width; x++) {
                size_t pixelOffset = rowOffset + static_cast<size_t>(x) * 4u;
                uint8_t first = source[pixelOffset];
                uint8_t second = source[pixelOffset + 1];
                uint8_t third = source[pixelOffset + 2];
                uint8_t alpha = source[pixelOffset + 3];
                if (bgra) {
                    destination[out++] = third;
                    destination[out++] = second;
                    destination[out++] = first;
                    destination[out++] = alpha;
                } else {
                    destination[out++] = first;
                    destination[out++] = second;
                    destination[out++] = third;
                    destination[out++] = alpha;
                }
            }
        }
        vkUnmapMemory(context->device, readback->memory);
    } catch (...) {
        vkUnmapMemory(context->device, readback->memory);
        throw;
    }
}

std::vector<int> intsFromPointer(const int32_t* array, int length, const char* name, bool allowEmpty) {
    if (length <= 0) {
        if (allowEmpty) {
            return {};
        }
        throw std::runtime_error(std::string(name) + " cannot be empty");
    }
    if (array == nullptr) {
        throw std::runtime_error(std::string(name) + " cannot be null");
    }
    std::vector<int> values(static_cast<size_t>(length));
    for (int i = 0; i < length; i++) {
        values[static_cast<size_t>(i)] = static_cast<int>(array[i]);
    }
    return values;
}

std::vector<uint32_t> wordsFromPointer(const int32_t* array, int length, const char* name) {
    if (array == nullptr) {
        throw std::runtime_error(std::string(name) + " cannot be null");
    }
    if (length <= 0) {
        throw std::runtime_error(std::string(name) + " cannot be empty");
    }
    std::vector<uint32_t> words(static_cast<size_t>(length));
    for (int i = 0; i < length; i++) {
        words[static_cast<size_t>(i)] = static_cast<uint32_t>(array[i]);
    }
    return words;
}

VkShaderModule createShaderModule(Context* context, const std::vector<uint32_t>& words) {
    VkShaderModuleCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
    createInfo.codeSize = words.size() * sizeof(uint32_t);
    createInfo.pCode = words.data();

    VkShaderModule shaderModule = VK_NULL_HANDLE;
    check(vkCreateShaderModule(context->device, &createInfo, nullptr, &shaderModule),
            "Could not create desktop C++ Vulkan shader module");
    return shaderModule;
}

Buffer* createBuffer(Context* context, int size, int usage) {
    if (size <= 0) {
        throw std::runtime_error("desktop C++ Vulkan buffer size must be greater than zero");
    }

    Buffer* buffer = new Buffer();
    buffer->context = context;
    buffer->size = static_cast<VkDeviceSize>(size);
    buffer->usage = usage;

    VkBufferCreateInfo bufferInfo{};
    bufferInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bufferInfo.size = buffer->size;
    bufferInfo.usage = VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    if (usage == 0) bufferInfo.usage |= VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
    else if (usage == 1) bufferInfo.usage |= VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
    else if (usage == 2) bufferInfo.usage |= VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
    else if (usage == 3) bufferInfo.usage |= VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
    bufferInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    check(vkCreateBuffer(context->device, &bufferInfo, nullptr, &buffer->buffer),
            usage == 1 ? "Could not create desktop C++ Vulkan index buffer"
                    : "Could not create desktop C++ Vulkan vertex buffer");

    VkMemoryRequirements memoryRequirements;
    vkGetBufferMemoryRequirements(context->device, buffer->buffer, &memoryRequirements);

    VkMemoryAllocateInfo allocationInfo{};
    allocationInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocationInfo.allocationSize = memoryRequirements.size;
    allocationInfo.memoryTypeIndex = findMemoryType(context, memoryRequirements.memoryTypeBits,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);

    try {
        check(vkAllocateMemory(context->device, &allocationInfo, nullptr, &buffer->memory),
                "Could not allocate desktop C++ Vulkan vertex buffer memory");
        check(vkBindBufferMemory(context->device, buffer->buffer, buffer->memory, 0),
                "Could not bind desktop C++ Vulkan vertex buffer memory");
        check(vkMapMemory(context->device, buffer->memory, 0, buffer->size, 0, &buffer->mapped),
                "Could not map desktop C++ Vulkan vertex buffer memory");
        return buffer;
    } catch (const std::exception&) {
        if (buffer->mapped != nullptr && buffer->memory != VK_NULL_HANDLE) {
            vkUnmapMemory(context->device, buffer->memory);
            buffer->mapped = nullptr;
        }
        if (buffer->memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, buffer->memory, nullptr);
        }
        if (buffer->buffer != VK_NULL_HANDLE) {
            vkDestroyBuffer(context->device, buffer->buffer, nullptr);
        }
        delete buffer;
        throw;
    }
}

void replaceBufferForRecordedWrite(Buffer* buffer, int overwrittenBytes) {
    Context* context = buffer->context;
    FrameSync& frame = currentFrame(context);
    RetiredBuffer replacement{};
    for (size_t i = 0; i < frame.reusableBuffers.size(); ++i) {
        const RetiredBuffer& candidate = frame.reusableBuffers[i];
        if (candidate.size != buffer->size || candidate.usage != buffer->usage) continue;
        replacement = candidate;
        frame.reusableBufferBytes -= candidate.size;
        frame.reusableBuffers[i] = frame.reusableBuffers.back();
        frame.reusableBuffers.pop_back();
        break;
    }
    if (replacement.buffer == VK_NULL_HANDLE) {
        Buffer* created = createBuffer(context, static_cast<int>(buffer->size), buffer->usage);
        replacement.buffer = created->buffer;
        replacement.memory = created->memory;
        replacement.mapped = created->mapped;
        delete created;
    }
    RetiredBuffer previous{};
    previous.buffer = buffer->buffer;
    previous.memory = buffer->memory;
    previous.mapped = buffer->mapped;
    previous.size = buffer->size;
    previous.usage = buffer->usage;
    try {
        frame.retiredBuffers.push_back(previous);
    } catch (...) {
        destroyBufferAllocation(context, replacement);
        throw;
    }
    if (static_cast<VkDeviceSize>(overwrittenBytes) < buffer->size)
        std::memcpy(static_cast<char*>(replacement.mapped) + overwrittenBytes,
                static_cast<const char*>(buffer->mapped) + overwrittenBytes,
                static_cast<size_t>(buffer->size - overwrittenBytes));
    buffer->buffer = replacement.buffer;
    buffer->memory = replacement.memory;
    buffer->mapped = replacement.mapped;
}

TransientBuffer createHostVisibleBuffer(Context* context, VkDeviceSize size, VkBufferUsageFlags usage,
        const char* label) {
    TransientBuffer allocation{};

    VkBufferCreateInfo bufferInfo{};
    bufferInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bufferInfo.size = size;
    bufferInfo.usage = usage;
    bufferInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    check(vkCreateBuffer(context->device, &bufferInfo, nullptr, &allocation.buffer), label);

    VkMemoryRequirements memoryRequirements;
    vkGetBufferMemoryRequirements(context->device, allocation.buffer, &memoryRequirements);

    VkMemoryAllocateInfo allocationInfo{};
    allocationInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocationInfo.allocationSize = memoryRequirements.size;
    allocationInfo.memoryTypeIndex = findMemoryType(context, memoryRequirements.memoryTypeBits,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);

    try {
        check(vkAllocateMemory(context->device, &allocationInfo, nullptr, &allocation.memory),
                "Could not allocate desktop C++ Vulkan host-visible buffer memory");
        check(vkBindBufferMemory(context->device, allocation.buffer, allocation.memory, 0),
                "Could not bind desktop C++ Vulkan host-visible buffer memory");
        return allocation;
    } catch (...) {
        if (allocation.memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, allocation.memory, nullptr);
        }
        if (allocation.buffer != VK_NULL_HANDLE) {
            vkDestroyBuffer(context->device, allocation.buffer, nullptr);
        }
        throw;
    }
}

void destroyHostVisibleBuffer(Context* context, TransientBuffer* allocation) {
    if (allocation->buffer != VK_NULL_HANDLE) {
        vkDestroyBuffer(context->device, allocation->buffer, nullptr);
        allocation->buffer = VK_NULL_HANDLE;
    }
    if (allocation->memory != VK_NULL_HANDLE) {
        vkFreeMemory(context->device, allocation->memory, nullptr);
        allocation->memory = VK_NULL_HANDLE;
    }
}

void copyToHostVisibleBuffer(Context* context, TransientBuffer* allocation, const void* source,
        VkDeviceSize size) {
    void* mapped = nullptr;
    check(vkMapMemory(context->device, allocation->memory, 0, size, 0, &mapped),
            "Could not map desktop C++ Vulkan host-visible buffer memory");
    std::memcpy(mapped, source, static_cast<size_t>(size));
    vkUnmapMemory(context->device, allocation->memory);
}

VkCommandBuffer beginSingleTimeCommands(Context* context) {
    VkCommandBufferAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    allocateInfo.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    allocateInfo.commandPool = context->commandPool;
    allocateInfo.commandBufferCount = 1;

    VkCommandBuffer commandBuffer = VK_NULL_HANDLE;
    check(vkAllocateCommandBuffers(context->device, &allocateInfo, &commandBuffer),
            "Could not allocate desktop C++ Vulkan one-time command buffer");

    VkCommandBufferBeginInfo beginInfo{};
    beginInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    beginInfo.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    VkResult beginResult = vkBeginCommandBuffer(commandBuffer, &beginInfo);
    if (beginResult != VK_SUCCESS) {
        vkFreeCommandBuffers(context->device, context->commandPool, 1, &commandBuffer);
        check(beginResult, "Could not begin desktop C++ Vulkan one-time command buffer");
    }
    return commandBuffer;
}

void endSingleTimeCommands(Context* context, VkCommandBuffer commandBuffer) {
    VkSubmitInfo submitInfo{};
    submitInfo.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    submitInfo.commandBufferCount = 1;
    submitInfo.pCommandBuffers = &commandBuffer;

    VkFence fence = VK_NULL_HANDLE;
    VkFenceCreateInfo fenceInfo{};
    fenceInfo.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    bool submitted = false;
    try {
        check(vkEndCommandBuffer(commandBuffer), "Could not end desktop C++ Vulkan one-time command buffer");
        check(vkCreateFence(context->device, &fenceInfo, nullptr, &fence),
                "Could not create desktop C++ Vulkan one-time command fence");
        check(vkQueueSubmit(context->graphicsQueue, 1, &submitInfo, fence),
                "Could not submit desktop C++ Vulkan one-time command buffer");
        submitted = true;
        if (!waitForFenceOrTimeout(context, fence, TRANSFER_FENCE_TIMEOUT_NS,
                "desktop C++ Vulkan one-time command fence")) {
            throw std::runtime_error("Could not wait for desktop C++ Vulkan one-time command fence");
        }
    } catch (...) {
        // A failed wait does not cancel the submission. If the device cannot
        // confirm completion, keep these handles alive until device teardown.
        if (submitted) waitDeviceIdleBeforeDestroy(context, "one-time command cleanup");
        vkDestroyFence(context->device, fence, nullptr);
        vkFreeCommandBuffers(context->device, context->commandPool, 1, &commandBuffer);
        throw;
    }
    vkDestroyFence(context->device, fence, nullptr);
    vkFreeCommandBuffers(context->device, context->commandPool, 1, &commandBuffer);
}

VkImageView createTextureImageView(Context* context, VkImage image, VkFormat format,
        int baseMip = 0, int mipCount = 1, bool attachment = false) {
    VkImageViewCreateInfo viewInfo{};
    viewInfo.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    viewInfo.image = image;
    viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
    viewInfo.format = format;
    viewInfo.subresourceRange.aspectMask = format == 126 || format == 129
            ? VK_IMAGE_ASPECT_DEPTH_BIT | (attachment && format == 129 ? 4u : 0u)
            : VK_IMAGE_ASPECT_COLOR_BIT;
    viewInfo.subresourceRange.baseMipLevel = baseMip;
    viewInfo.subresourceRange.levelCount = mipCount;
    viewInfo.subresourceRange.baseArrayLayer = 0;
    viewInfo.subresourceRange.layerCount = 1;

    VkImageView imageView = VK_NULL_HANDLE;
    check(vkCreateImageView(context->device, &viewInfo, nullptr, &imageView),
            "Could not create desktop C++ Vulkan texture image view");
    return imageView;
}

VkSamplerAddressMode toAddressMode(int wrap) {
    if (wrap == 1) {
        return VK_SAMPLER_ADDRESS_MODE_REPEAT;
    }
    if (wrap == 2) {
        return VK_SAMPLER_ADDRESS_MODE_MIRRORED_REPEAT;
    }
    return VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
}

uint32_t toFilter(int filter) {
    return filter == 0 ? VK_FILTER_NEAREST : VK_FILTER_LINEAR;
}

uint32_t toMipmapFilter(int filter) {
    return filter == 0 ? VK_SAMPLER_MIPMAP_MODE_NEAREST : VK_SAMPLER_MIPMAP_MODE_LINEAR;
}

VkSampler createTextureSampler(Context* context, int wrapS, int wrapT, int filter,
        int magFilter = -1, int mipFilter = 0, int mipLevels = 1) {
    uint32_t nativeFilter = toFilter(filter);
    VkSamplerCreateInfo samplerInfo{};
    samplerInfo.sType = VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
    samplerInfo.magFilter = toFilter(magFilter < 0 ? filter : magFilter);
    samplerInfo.minFilter = nativeFilter;
    samplerInfo.addressModeU = toAddressMode(wrapS);
    samplerInfo.addressModeV = toAddressMode(wrapT);
    samplerInfo.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
    samplerInfo.anisotropyEnable = VK_FALSE;
    samplerInfo.maxAnisotropy = 1.0f;
    samplerInfo.borderColor = VK_BORDER_COLOR_FLOAT_OPAQUE_BLACK;
    samplerInfo.unnormalizedCoordinates = VK_FALSE;
    samplerInfo.compareEnable = VK_FALSE;
    samplerInfo.mipmapMode = mipFilter == 2 ? VK_SAMPLER_MIPMAP_MODE_LINEAR : VK_SAMPLER_MIPMAP_MODE_NEAREST;
    samplerInfo.mipLodBias = 0.0f;
    samplerInfo.minLod = 0.0f;
    samplerInfo.maxLod = mipFilter == 0 ? 0.0f : static_cast<float>(mipLevels - 1);

    VkSampler sampler = VK_NULL_HANDLE;
    check(vkCreateSampler(context->device, &samplerInfo, nullptr, &sampler),
            "Could not create desktop C++ Vulkan texture sampler");
    return sampler;
}

Texture* createTextureResource(Context* context, int width, int height, VkFormat format, int wrapS, int wrapT,
        int filter, int magFilter = -1, int mipFilter = 0, int mipLevels = 1,
        int samples = 1, int usage = 1) {
    if (width <= 0 || height <= 0) {
        throw std::runtime_error("desktop C++ Vulkan texture size must be greater than zero");
    }

    Texture* texture = new Texture();
    texture->context = context;
    texture->width = static_cast<uint32_t>(width);
    texture->height = static_cast<uint32_t>(height);
    texture->format = format;
    texture->wrapS = wrapS;
    texture->wrapT = wrapT;
    texture->filter = filter;
    texture->magFilter = magFilter;
    texture->mipFilter = mipFilter;
    texture->mipLevels = mipLevels;
    texture->samples = samples;
    texture->usage = usage;
    texture->uploadedLevels.resize(mipLevels);

    try {
        VkImageCreateInfo imageInfo{};
        imageInfo.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
        imageInfo.imageType = VK_IMAGE_TYPE_2D;
        imageInfo.extent = {texture->width, texture->height, 1};
        imageInfo.mipLevels = mipLevels;
        imageInfo.arrayLayers = 1;
        imageInfo.format = format;
        imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
        imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        imageInfo.usage = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
        if (usage & 1) imageInfo.usage |= VK_IMAGE_USAGE_SAMPLED_BIT;
        if (usage & 2) imageInfo.usage |= format == 126 || format == 129
                ? VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT : VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
        if (usage & 4) imageInfo.usage |= 0x8u; // VK_IMAGE_USAGE_STORAGE_BIT
        imageInfo.samples = static_cast<decltype(imageInfo.samples)>(samples);
        imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        check(vkCreateImage(context->device, &imageInfo, nullptr, &texture->image),
                "Could not create desktop C++ Vulkan texture image");

        VkMemoryRequirements memoryRequirements;
        vkGetImageMemoryRequirements(context->device, texture->image, &memoryRequirements);

        VkMemoryAllocateInfo allocationInfo{};
        allocationInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
        allocationInfo.allocationSize = memoryRequirements.size;
        allocationInfo.memoryTypeIndex = findMemoryType(context, memoryRequirements.memoryTypeBits,
                VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        check(vkAllocateMemory(context->device, &allocationInfo, nullptr, &texture->memory),
                "Could not allocate desktop C++ Vulkan texture memory");
        check(vkBindImageMemory(context->device, texture->image, texture->memory, 0),
                "Could not bind desktop C++ Vulkan texture memory");

        texture->imageView = createTextureImageView(context, texture->image, format, 0, mipLevels);
        for (int level = 0; level < mipLevels; ++level)
            texture->mipViews.push_back(createTextureImageView(context, texture->image, format, level, 1, true));
        texture->sampler = createTextureSampler(context, wrapS, wrapT, filter, magFilter, mipFilter, mipLevels);
        return texture;
    } catch (...) {
        for (VkImageView view : texture->mipViews) vkDestroyImageView(context->device, view, nullptr);
        if (texture->sampler != VK_NULL_HANDLE) {
            vkDestroySampler(context->device, texture->sampler, nullptr);
        }
        if (texture->imageView != VK_NULL_HANDLE) {
            vkDestroyImageView(context->device, texture->imageView, nullptr);
        }
        if (texture->image != VK_NULL_HANDLE) {
            vkDestroyImage(context->device, texture->image, nullptr);
        }
        if (texture->memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, texture->memory, nullptr);
        }
        delete texture;
        throw;
    }
}

void replaceTextureForRecordedWrite(Texture* texture) {
    Context* context = texture->context;
    Texture* replacement = createTextureResource(context, static_cast<int>(texture->width),
            static_cast<int>(texture->height), texture->format, texture->wrapS, texture->wrapT, texture->filter,
            texture->magFilter, texture->mipFilter, texture->mipLevels, texture->samples, texture->usage);
    invalidateTargetFramebuffers(context);
    RetiredTexture previous{};
    previous.image = texture->image;
    previous.memory = texture->memory;
    previous.imageView = texture->imageView;
    previous.sampler = texture->sampler;
    previous.mipViews = texture->mipViews;
    try {
        currentFrame(context).retiredTextures.push_back(previous);
    } catch (...) {
        for (VkImageView view : replacement->mipViews) vkDestroyImageView(context->device, view, nullptr);
        if (replacement->sampler != VK_NULL_HANDLE) {
            vkDestroySampler(context->device, replacement->sampler, nullptr);
        }
        if (replacement->imageView != VK_NULL_HANDLE) {
            vkDestroyImageView(context->device, replacement->imageView, nullptr);
        }
        if (replacement->image != VK_NULL_HANDLE) {
            vkDestroyImage(context->device, replacement->image, nullptr);
        }
        if (replacement->memory != VK_NULL_HANDLE) {
            vkFreeMemory(context->device, replacement->memory, nullptr);
        }
        delete replacement;
        throw;
    }
    texture->image = replacement->image;
    texture->memory = replacement->memory;
    texture->imageView = replacement->imageView;
    texture->sampler = replacement->sampler;
    texture->layout = replacement->layout;
    texture->recordedSerial = 0;
    texture->mipViews.swap(replacement->mipViews);
    replacement->image = VK_NULL_HANDLE;
    replacement->memory = VK_NULL_HANDLE;
    replacement->imageView = VK_NULL_HANDLE;
    replacement->sampler = VK_NULL_HANDLE;
    delete replacement;
}

void transitionTextureLayout(VkCommandBuffer commandBuffer, Texture* texture,
        VkImageLayout oldLayout, VkImageLayout newLayout) {
    VkImageMemoryBarrier barrier{};
    barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    barrier.oldLayout = oldLayout;
    barrier.newLayout = newLayout;
    barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    barrier.image = texture->image;
    barrier.subresourceRange.aspectMask = texture->format == 126 || texture->format == 129
            ? VK_IMAGE_ASPECT_DEPTH_BIT | (texture->format == 129 ? 4u : 0u) : VK_IMAGE_ASPECT_COLOR_BIT;
    barrier.subresourceRange.baseMipLevel = 0;
    barrier.subresourceRange.levelCount = texture->mipLevels;
    barrier.subresourceRange.baseArrayLayer = 0;
    barrier.subresourceRange.layerCount = 1;

    VkPipelineStageFlags sourceStage;
    VkPipelineStageFlags destinationStage;
    if (oldLayout == VK_IMAGE_LAYOUT_UNDEFINED
            && newLayout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL) {
        barrier.srcAccessMask = 0;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        sourceStage = VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
        destinationStage = VK_PIPELINE_STAGE_TRANSFER_BIT;
    } else if (oldLayout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
            && newLayout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL) {
        barrier.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        sourceStage = VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
        destinationStage = VK_PIPELINE_STAGE_TRANSFER_BIT;
    } else if (oldLayout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL
            && newLayout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) {
        barrier.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        sourceStage = VK_PIPELINE_STAGE_TRANSFER_BIT;
        destinationStage = VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
    } else {
        barrier.srcAccessMask = oldLayout == VK_IMAGE_LAYOUT_UNDEFINED ? 0 : 0x18000u;
        barrier.dstAccessMask = 0x18000u; // MEMORY_READ | MEMORY_WRITE
        sourceStage = oldLayout == VK_IMAGE_LAYOUT_UNDEFINED ? VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT : 0x10000u;
        destinationStage = 0x10000u; // ALL_COMMANDS
    }

    vkCmdPipelineBarrier(commandBuffer, sourceStage, destinationStage, 0,
            0, nullptr, 0, nullptr, 1, &barrier);
    texture->layout = newLayout;
}

void copyBufferToTexture(VkCommandBuffer commandBuffer, VkBuffer source, Texture* texture) {
    VkBufferImageCopy region{};
    region.bufferOffset = 0;
    region.bufferRowLength = 0;
    region.bufferImageHeight = 0;
    region.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    region.imageSubresource.mipLevel = 0;
    region.imageSubresource.baseArrayLayer = 0;
    region.imageSubresource.layerCount = 1;
    region.imageOffset = {0, 0, 0};
    region.imageExtent = {texture->width, texture->height, 1};
    vkCmdCopyBufferToImage(commandBuffer, source, texture->image,
            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &region);
}

void writeTextureData(Texture* texture, const void* source, int size) {
    if (texture == nullptr || texture->context == nullptr) {
        throw std::runtime_error("desktop C++ Vulkan texture is not valid");
    }
    Context* context = texture->context;
    int byteCount = static_cast<int>(texture->width * texture->height * 4u);
    if (size != byteCount) {
        throw std::runtime_error("desktop C++ Vulkan texture upload expects "
                + std::to_string(byteCount) + " RGBA bytes");
    }
    if (context->frameStarted) {
        replaceTextureForRecordedWrite(texture);
    }

    TransientBuffer staging = createHostVisibleBuffer(context, static_cast<VkDeviceSize>(byteCount),
            VK_BUFFER_USAGE_TRANSFER_SRC_BIT, "Could not create desktop C++ Vulkan texture staging buffer");
    try {
        copyToHostVisibleBuffer(context, &staging, source, static_cast<VkDeviceSize>(byteCount));
        VkCommandBuffer commandBuffer = beginSingleTimeCommands(context);
        transitionTextureLayout(commandBuffer, texture, texture->layout, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        copyBufferToTexture(commandBuffer, staging.buffer, texture);
        transitionTextureLayout(commandBuffer, texture, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        endSingleTimeCommands(context, commandBuffer);
        destroyHostVisibleBuffer(context, &staging);
    } catch (...) {
        waitDeviceIdleBeforeDestroy(context, "texture upload cleanup");
        destroyHostVisibleBuffer(context, &staging);
        throw;
    }
}

void allocateDescriptorSets(Context* context, uint32_t setCount, const VkDescriptorSetLayout* layouts,
        VkDescriptorSet* sets, uint32_t sampledImages, uint32_t uniformBuffers,
        uint32_t storageBuffers = 0, uint32_t storageImages = 0) {
    FrameSync& frame = currentFrame(context);
    const uint32_t requested[5] = {setCount, sampledImages, uniformBuffers, storageBuffers, storageImages};
    for (int i = 0; i < 5; ++i) {
        if (requested[i] > DESCRIPTOR_POOL_CAPACITIES[i]) {
            throw std::runtime_error("Vulkan descriptor allocation exceeds a pool chunk's capacity");
        }
    }
    // Each chunk is reused only after this frame's fence signals. Sets stay immutable until then.
    while (frame.descriptorPoolIndex < frame.descriptorPools.size()) {
        const FrameDescriptorPool& pool = frame.descriptorPools[frame.descriptorPoolIndex];
        bool fits = true;
        for (int i = 0; i < 5; ++i) {
            fits &= requested[i] <= DESCRIPTOR_POOL_CAPACITIES[i] - pool.used[i];
        }
        if (fits) break;
        ++frame.descriptorPoolIndex;
    }
    if (frame.descriptorPoolIndex == frame.descriptorPools.size()) {
        frame.descriptorPools.emplace_back();
    }
    FrameDescriptorPool& pool = frame.descriptorPools[frame.descriptorPoolIndex];
    if (pool.handle == VK_NULL_HANDLE) {
        pool.handle = createFrameDescriptorPool(context);
    }
    VkDescriptorSetAllocateInfo allocateInfo{};
    allocateInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
    allocateInfo.descriptorPool = pool.handle;
    allocateInfo.descriptorSetCount = setCount;
    allocateInfo.pSetLayouts = layouts;

    check(vkAllocateDescriptorSets(context->device, &allocateInfo, sets),
            "Could not allocate desktop C++ Vulkan descriptor set");
    for (int i = 0; i < 5; ++i) pool.used[i] += requested[i];
}

VkDescriptorBufferInfo uploadUniforms(Context* context, const void* source, VkDeviceSize size) {
    FrameSync& frame = currentFrame(context);
    VkDeviceSize alignedSize = (size + UNIFORM_ALIGNMENT - 1) & ~(UNIFORM_ALIGNMENT - 1);
    while (frame.uniformArenaIndex < frame.uniformArenas.size()) {
        const UniformArena& arena = frame.uniformArenas[frame.uniformArenaIndex];
        if (alignedSize <= arena.capacity - arena.cursor) break;
        ++frame.uniformArenaIndex;
    }
    if (frame.uniformArenaIndex == frame.uniformArenas.size()) {
        frame.uniformArenas.emplace_back();
    }
    UniformArena& arena = frame.uniformArenas[frame.uniformArenaIndex];
    if (arena.mapped == nullptr) {
        VkDeviceSize capacity = std::max(UNIFORM_ARENA_BYTES, alignedSize);
        arena.allocation = createHostVisibleBuffer(context, capacity, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                "Could not create Vulkan uniform upload arena");
        try {
            check(vkMapMemory(context->device, arena.allocation.memory, 0, capacity, 0, &arena.mapped),
                    "Could not map Vulkan uniform upload arena");
            arena.capacity = capacity;
        } catch (...) {
            destroyHostVisibleBuffer(context, &arena.allocation);
            throw;
        }
    }
    VkDescriptorBufferInfo info{};
    info.buffer = arena.allocation.buffer;
    info.offset = arena.cursor;
    info.range = size;
    std::memcpy(static_cast<uint8_t*>(arena.mapped) + arena.cursor, source, static_cast<size_t>(size));
    arena.cursor += alignedSize;
    return info;
}

VkDescriptorSetLayout createTextureDescriptorSetLayout(Context* context, int sampledTextureCount) {
    std::vector<VkDescriptorSetLayoutBinding> bindings(static_cast<size_t>(sampledTextureCount));
    for (int i = 0; i < sampledTextureCount; i++) {
        bindings[static_cast<size_t>(i)].binding = static_cast<uint32_t>(i);
        bindings[static_cast<size_t>(i)].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        bindings[static_cast<size_t>(i)].descriptorCount = 1;
        bindings[static_cast<size_t>(i)].stageFlags = VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT;
    }

    VkDescriptorSetLayoutCreateInfo layoutInfo{};
    layoutInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    layoutInfo.bindingCount = static_cast<uint32_t>(bindings.size());
    layoutInfo.pBindings = bindings.data();

    VkDescriptorSetLayout layout = VK_NULL_HANDLE;
    check(vkCreateDescriptorSetLayout(context->device, &layoutInfo, nullptr, &layout),
            "Could not create desktop C++ Vulkan texture descriptor set layout");
    return layout;
}

VkDescriptorSetLayout createUniformDescriptorSetLayout(Context* context) {
    VkDescriptorSetLayoutBinding binding{};
    binding.binding = 0;
    binding.descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
    binding.descriptorCount = 1;
    binding.stageFlags = VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT;

    VkDescriptorSetLayoutCreateInfo layoutInfo{};
    layoutInfo.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    layoutInfo.bindingCount = 1;
    layoutInfo.pBindings = &binding;

    VkDescriptorSetLayout layout = VK_NULL_HANDLE;
    check(vkCreateDescriptorSetLayout(context->device, &layoutInfo, nullptr, &layout),
            "Could not create desktop C++ Vulkan uniform descriptor set layout");
    return layout;
}

void bindTextureDescriptors(Context* context, Pipeline* pipeline, Texture** textures, int count) {
    if (pipeline->sampledTextureCount <= 0) {
        return;
    }
    if (count != pipeline->sampledTextureCount || count > 16) {
        throw std::runtime_error("desktop C++ Vulkan texture count does not match the active pipeline");
    }
    VkDescriptorSet descriptorSet = VK_NULL_HANDLE;
    allocateDescriptorSets(context, 1, &pipeline->textureDescriptorSetLayout, &descriptorSet, count, 0);
    VkDescriptorImageInfo imageInfos[16]{};
    VkWriteDescriptorSet descriptorWrites[16]{};
    for (int i = 0; i < count; i++) {
        Texture* texture = textures[i];
        if (texture == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan texture slot is not valid");
        }
        imageInfos[static_cast<size_t>(i)].sampler = texture->sampler;
        imageInfos[static_cast<size_t>(i)].imageView = texture->imageView;
        imageInfos[static_cast<size_t>(i)].imageLayout = textures[i]->layout;
        textures[i]->recordedSerial = context->recordingSerial;

        VkWriteDescriptorSet& write = descriptorWrites[static_cast<size_t>(i)];
        write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        write.dstSet = descriptorSet;
        write.dstBinding = static_cast<uint32_t>(i);
        write.dstArrayElement = 0;
        write.descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        write.descriptorCount = 1;
        write.pImageInfo = &imageInfos[static_cast<size_t>(i)];
    }
    vkUpdateDescriptorSets(context->device, static_cast<uint32_t>(count), descriptorWrites, 0, nullptr);
    vkCmdBindDescriptorSets(currentFrame(context).commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
            pipeline->layout, 0, 1, &descriptorSet, 0, nullptr);
}

void bindUniformDescriptor(Context* context, Pipeline* pipeline, const void* source, int size) {
    if (!pipeline->uniformBufferEnabled) {
        return;
    }
    if (size <= 0) {
        throw std::runtime_error("desktop C++ Vulkan uniform uploads require a positive size");
    }
    if (context->maxUniformBufferRange > 0
            && static_cast<uint64_t>(size) > context->maxUniformBufferRange) {
        throw std::runtime_error("desktop C++ Vulkan uniform upload exceeds maxUniformBufferRange");
    }
    VkDescriptorBufferInfo bufferInfo = uploadUniforms(context, source, static_cast<VkDeviceSize>(size));
    VkDescriptorSet descriptorSet = VK_NULL_HANDLE;
    allocateDescriptorSets(context, 1, &pipeline->uniformDescriptorSetLayout, &descriptorSet, 0, 1);

    VkWriteDescriptorSet descriptorWrite{};
    descriptorWrite.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
    descriptorWrite.dstSet = descriptorSet;
    descriptorWrite.dstBinding = 0;
    descriptorWrite.dstArrayElement = 0;
    descriptorWrite.descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
    descriptorWrite.descriptorCount = 1;
    descriptorWrite.pBufferInfo = &bufferInfo;
    vkUpdateDescriptorSets(context->device, 1, &descriptorWrite, 0, nullptr);

    vkCmdBindDescriptorSets(currentFrame(context).commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
            pipeline->layout, static_cast<uint32_t>(pipeline->uniformDescriptorSetIndex),
            1, &descriptorSet, 0, nullptr);
}

} // namespace

static void logNativeError(const char* operation, const std::exception& error) {
    LOGE("%s: %s", operation, error.what());
}

#include "libfdx_vulkan_targets.inc"
#include "libfdx_vulkan_compute.inc"

extern "C" int32_t fdx_desktop_vulkan_probe_instance() {
    try {
        std::string failure = probeInstanceFailure();
        if (!failure.empty()) {
            LOGE("%s", failure.c_str());
            return 0;
        }
        return 1;
    } catch (const std::exception& error) {
        logNativeError("desktop C++ Vulkan instance probe failed", error);
        return 0;
    }
}

extern "C" int64_t fdx_desktop_vulkan_create(int64_t windowHandle, int32_t width, int32_t height,
        int32_t vSync, int32_t preferMailboxPresentMode, int32_t framesInFlight) {
    Context* context = new Context();
    try {
        context->window = reinterpret_cast<GLFWwindow*>(static_cast<intptr_t>(windowHandle));
        if (context->window == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan requires a GLFW window handle");
        }
        context->requestedWidth = std::max(1, static_cast<int>(width));
        context->requestedHeight = std::max(1, static_cast<int>(height));
        context->vSync = vSync != 0;
        context->preferMailboxPresentMode = preferMailboxPresentMode != 0;

        createInstance(context);
        createSurface(context);
        pickPhysicalDevice(context);
        createDevice(context);
        createCommandResources(context, framesInFlight);
        createSwapchain(context);
        return handle(context);
    } catch (const std::exception& error) {
        destroyContext(context);
        logNativeError("Could not create desktop C++ Vulkan context", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_resize(int64_t contextHandle, int32_t width, int32_t height) {
    Context* context = ptr<Context>(contextHandle);
    try {
        context->requestedWidth = std::max(1, static_cast<int>(width));
        context->requestedHeight = std::max(1, static_cast<int>(height));
        if (context->frameStarted) {
            context->pendingResize = true;
        } else {
            createSwapchain(context);
        }
    } catch (const std::exception& error) {
        logNativeError("Could not resize desktop C++ Vulkan context", error);
    }
}

extern "C" int32_t fdx_desktop_vulkan_begin_frame(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    bool imageAcquired = false;
    try {
        if (context->frames.empty()) {
            return 0;
        }
        if (context->pendingResize) {
            createSwapchain(context);
        }
        FrameSync& frame = currentFrame(context);
        if (!waitForFenceOrTimeout(context, frame.inFlight, FRAME_FENCE_TIMEOUT_NS, "desktop C++ Vulkan in-flight fence")) {
            return 0;
        }
        destroyRetiredResources(context, frame, true);
        for (FrameDescriptorPool& pool : frame.descriptorPools) {
            check(vkResetDescriptorPool(context->device, pool.handle, 0),
                    "Could not reset desktop C++ Vulkan frame descriptor pool");
            std::fill(std::begin(pool.used), std::end(pool.used), 0);
        }
        frame.descriptorPoolIndex = 0;
        for (UniformArena& arena : frame.uniformArenas) arena.cursor = 0;
        frame.uniformArenaIndex = 0;

        VkResult acquireResult = vkAcquireNextImageKHR(context->device, context->swapchain, FRAME_ACQUIRE_TIMEOUT_NS,
                frame.imageAvailable, VK_NULL_HANDLE, &context->imageIndex);
        if (acquireResult == VK_TIMEOUT || acquireResult == VK_NOT_READY) {
            LOGW("desktop C++ Vulkan frame begin timed out waiting for swapchain image");
            return 0;
        }
        if (acquireResult == VK_ERROR_OUT_OF_DATE_KHR) {
            createSwapchain(context);
            return 0;
        }
        if (acquireResult != VK_SUCCESS && acquireResult != VK_SUBOPTIMAL_KHR) {
            throw std::runtime_error("Could not acquire desktop C++ Vulkan swapchain image: "
                    + std::to_string(acquireResult));
        }
        imageAcquired = true;

        check(vkResetCommandBuffer(frame.commandBuffer, 0), "Could not reset desktop C++ Vulkan command buffer");

        VkCommandBufferBeginInfo beginInfo{};
        beginInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
        check(vkBeginCommandBuffer(frame.commandBuffer, &beginInfo),
                "Could not begin desktop C++ Vulkan command buffer");

        context->frameStarted = true;
        context->renderPassStarted = false;
        context->recordingSerial++;
        return 1;
    } catch (const std::exception& error) {
        if (imageAcquired) {
            recoverFailedFrame(context, "beginFrame");
        }
        logNativeError("Could not begin desktop C++ Vulkan frame", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_end_frame(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->frameStarted) {
            return;
        }
        submitAndPresentFrame(context, false);
    } catch (const std::exception& error) {
        recoverFailedFrame(context, "endFrame");
        logNativeError("Could not end desktop C++ Vulkan frame", error);
    }
}

extern "C" void fdx_desktop_vulkan_read_pixels_rgba8(int64_t contextHandle, void* target, int32_t size) {
    Context* context = ptr<Context>(contextHandle);
    ReadbackBuffer readback{};
    try {
        if (!context->frameStarted) {
            throw std::runtime_error("Cannot read desktop C++ Vulkan pixels before beginFrame()");
        }
        if (!context->swapchainTransferSrcSupported) {
            throw std::runtime_error("desktop C++ Vulkan swapchain does not support transfer-source readback");
        }
        if (target == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan readback requires a direct ByteBuffer");
        }
        int byteCount = static_cast<int>(context->extent.width * context->extent.height * 4u);
        if (size < byteCount) {
            throw std::runtime_error("desktop C++ Vulkan readback target buffer is too small");
        }
        if (context->renderPassStarted) {
            vkCmdEndRenderPass(currentFrame(context).commandBuffer);
            context->renderPassStarted = false;
        }

        readback = createReadbackBuffer(context, static_cast<VkDeviceSize>(byteCount));
        recordReadbackCopy(context, &readback);
        submitAndPresentFrame(context, true);
        copyReadbackToJava(context, &readback, target, size);
        destroyReadbackBuffer(context, &readback);
    } catch (const std::exception& error) {
        if (readback.buffer != VK_NULL_HANDLE || readback.memory != VK_NULL_HANDLE) {
            try {
                waitDeviceIdleBeforeDestroy(context, "readback cleanup");
                destroyReadbackBuffer(context, &readback);
            } catch (const std::exception& cleanupError) {
                logNativeError("Could not confirm completion before Vulkan readback cleanup", cleanupError);
            }
        }
        if (context != nullptr) {
            recoverFailedFrame(context, "readPixelsRgba8");
        }
        logNativeError("Could not read desktop C++ Vulkan pixels", error);
    }
}

extern "C" void fdx_desktop_vulkan_clear(int64_t contextHandle, float red, float green, float blue, float alpha) {
    Context* context = ptr<Context>(contextHandle);
    try {
        VkClearValue clearValues[2]{};
        clearValues[0].color.float32[0] = red;
        clearValues[0].color.float32[1] = green;
        clearValues[0].color.float32[2] = blue;
        clearValues[0].color.float32[3] = alpha;
        clearValues[1].depthStencil.depth = 1.0f;
        clearValues[1].depthStencil.stencil = 0;

        VkRenderPassBeginInfo renderPassInfo{};
        renderPassInfo.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
        renderPassInfo.renderPass = context->renderPasses[1][1][1];
        renderPassInfo.framebuffer = context->framebuffers[context->imageIndex];
        renderPassInfo.renderArea.offset = {0, 0};
        renderPassInfo.renderArea.extent = context->extent;
        renderPassInfo.clearValueCount = 2;
        renderPassInfo.pClearValues = clearValues;

        vkCmdBeginRenderPass(currentFrame(context).commandBuffer, &renderPassInfo, VK_SUBPASS_CONTENTS_INLINE);
        vkCmdEndRenderPass(currentFrame(context).commandBuffer);
    } catch (const std::exception& error) {
        logNativeError("Could not clear desktop C++ Vulkan frame", error);
    }
}

extern "C" int64_t fdx_desktop_vulkan_create_buffer(int64_t contextHandle, int32_t size, int32_t usage) {
    Context* context = ptr<Context>(contextHandle);
    try {
        return handle(createBuffer(context, static_cast<int>(size), static_cast<int>(usage)));
    } catch (const std::exception& error) {
        logNativeError("Could not create desktop C++ Vulkan buffer", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_write_buffer(int64_t bufferHandle, void* data, int32_t size) {
    Buffer* buffer = ptr<Buffer>(bufferHandle);
    try {
        if (buffer == nullptr || buffer->context == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan buffer is not valid");
        }
        if (size < 0 || static_cast<VkDeviceSize>(size) > buffer->size) {
            throw std::runtime_error("desktop C++ Vulkan buffer data is larger than the destination buffer");
        }
        if (data == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan buffer writes require a direct ByteBuffer");
        }
        if (buffer->mapped == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan buffer is not mapped");
        }
        if (buffer->context->frameStarted) {
            replaceBufferForRecordedWrite(buffer, size);
        } else {
            ensureNoActiveFramesOrThrow(buffer->context, FRAME_FENCE_TIMEOUT_NS,
                    "desktop C++ Vulkan buffer write");
        }
        std::memcpy(buffer->mapped, data, static_cast<size_t>(size));
    } catch (const std::exception& error) {
        logNativeError("Could not write desktop C++ Vulkan buffer", error);
    }
}

extern "C" int64_t fdx_desktop_vulkan_create_texture(int64_t contextHandle, int32_t width, int32_t height,
        int32_t format, int32_t wrapS, int32_t wrapT, int32_t filter) {
    Context* context = ptr<Context>(contextHandle);
    try {
        return handle(createTextureResource(context, static_cast<int>(width), static_cast<int>(height),
                static_cast<VkFormat>(format), static_cast<int>(wrapS), static_cast<int>(wrapT),
                static_cast<int>(filter)));
    } catch (const std::exception& error) {
        logNativeError("Could not create desktop C++ Vulkan texture", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_write_texture(int64_t textureHandle, void* data, int32_t size) {
    Texture* texture = ptr<Texture>(textureHandle);
    try {
        if (data == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan texture writes require a direct ByteBuffer");
        }
        writeTextureData(texture, data, static_cast<int>(size));
    } catch (const std::exception& error) {
        logNativeError("Could not write desktop C++ Vulkan texture", error);
    }
}

extern "C" int64_t fdx_desktop_vulkan_create_shader_module(int64_t contextHandle,
        const int32_t* vertexWords, int32_t vertexWordCount,
        const int32_t* fragmentWords, int32_t fragmentWordCount) {
    return fdx_desktop_vulkan_create_shader_module_with_entries(contextHandle,
            vertexWords, vertexWordCount, fragmentWords, fragmentWordCount,
            "vertexMain", "fragmentMain");
}

extern "C" int64_t fdx_desktop_vulkan_create_shader_module_with_entries(int64_t contextHandle,
        const int32_t* vertexWords, int32_t vertexWordCount,
        const int32_t* fragmentWords, int32_t fragmentWordCount,
        const char* vertexEntry, const char* fragmentEntry) {
    Context* context = ptr<Context>(contextHandle);
    ShaderModule* module = new ShaderModule();
    module->context = context;
    try {
        if (!vertexEntry || !*vertexEntry || !fragmentEntry || !*fragmentEntry) {
            throw std::runtime_error("Shader entry points cannot be empty");
        }
        module->vertexEntry = vertexEntry;
        module->fragmentEntry = fragmentEntry;
        module->vertex = createShaderModule(context,
                wordsFromPointer(vertexWords, vertexWordCount, "Vertex SPIR-V words"));
        module->fragment = createShaderModule(context,
                wordsFromPointer(fragmentWords, fragmentWordCount, "Fragment SPIR-V words"));
        return handle(module);
    } catch (const std::exception& error) {
        if (module->vertex != VK_NULL_HANDLE) {
            vkDestroyShaderModule(context->device, module->vertex, nullptr);
        }
        if (module->fragment != VK_NULL_HANDLE) {
            vkDestroyShaderModule(context->device, module->fragment, nullptr);
        }
        delete module;
        logNativeError("Could not create desktop C++ Vulkan shader module", error);
        return 0;
    }
}

extern "C" int64_t fdx_desktop_vulkan_create_render_pipeline(int64_t contextHandle, int64_t shaderModuleHandle,
        int32_t primitiveTopology, const int32_t* vertexStridesData, const int32_t* vertexStepModesData,
        int32_t vertexLayoutCount, const int32_t* attributeBindingsData,
        const int32_t* attributeLocationsData, const int32_t* attributeFormatsData,
        const int32_t* attributeOffsetsData, int32_t attributeCount, int32_t sampledTextureCountValue,
        int32_t uniformBufferEnabled, int32_t depthTestEnabled, int32_t depthWriteEnabled) {
    FdxVulkanPipelineState state{};
    state.targets.colorCount = 1;
    state.targets.colors[0] = ptr<Context>(contextHandle)->surfaceFormat;
    state.targets.depth = DEPTH_FORMAT;
    state.targets.samples = 1;
    state.sampleMask = -1;
    state.depthTest = depthTestEnabled;
    state.depthWrite = depthWriteEnabled;
    state.depthCompare = VK_COMPARE_OP_LESS_OR_EQUAL;
    const int32_t blend[] = {1, 15, 6, 7, 0, 1, 7, 0};
    std::copy(blend, blend + 8, state.colors[0]);
    return fdx_desktop_vulkan_create_pipeline_full(contextHandle, shaderModuleHandle, primitiveTopology,
            vertexStridesData, vertexStepModesData, vertexLayoutCount, attributeBindingsData,
            attributeLocationsData, attributeFormatsData, attributeOffsetsData, attributeCount,
            sampledTextureCountValue, uniformBufferEnabled, &state);
}

extern "C" int64_t fdx_desktop_vulkan_create_pipeline_full(int64_t contextHandle, int64_t shaderModuleHandle,
        int32_t primitiveTopology, const int32_t* vertexStridesData, const int32_t* vertexStepModesData,
        int32_t vertexLayoutCount, const int32_t* attributeBindingsData,
        const int32_t* attributeLocationsData, const int32_t* attributeFormatsData,
        const int32_t* attributeOffsetsData, int32_t attributeCount, int32_t sampledTextureCountValue,
        int32_t uniformBufferEnabled, const FdxVulkanPipelineState* state) {
    Context* context = ptr<Context>(contextHandle);
    ShaderModule* shaderModule = ptr<ShaderModule>(shaderModuleHandle);
    Pipeline* pipeline = new Pipeline();
    pipeline->context = context;
    pipeline->sampledTextureCount = static_cast<int>(sampledTextureCountValue);
    pipeline->uniformBufferEnabled = uniformBufferEnabled != 0;
    pipeline->uniformDescriptorSetIndex = pipeline->sampledTextureCount > 0 ? 1 : 0;
    VkRenderPass compatiblePass = VK_NULL_HANDLE;

    try {
        if (pipeline->sampledTextureCount < 0 || pipeline->sampledTextureCount > MAX_TEXTURE_DESCRIPTOR_SLOTS) {
            throw std::runtime_error("desktop C++ Vulkan sampled texture count exceeds the descriptor slot limit");
        }
        VkPipelineShaderStageCreateInfo shaderStages[2]{};
        shaderStages[0].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        shaderStages[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
        shaderStages[0].module = shaderModule->vertex;
        shaderStages[0].pName = shaderModule->vertexEntry.c_str();
        shaderStages[1].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        shaderStages[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
        shaderStages[1].module = shaderModule->fragment;
        shaderStages[1].pName = shaderModule->fragmentEntry.c_str();

        std::vector<int> vertexStrides = intsFromPointer(vertexStridesData, vertexLayoutCount,
                "Vertex layout strides", true);
        std::vector<int> vertexStepModes = intsFromPointer(vertexStepModesData, vertexLayoutCount,
                "Vertex layout step modes", true);
        std::vector<int> attributeBindings = intsFromPointer(attributeBindingsData, attributeCount,
                "Vertex attribute bindings", true);
        std::vector<int> attributeLocations = intsFromPointer(attributeLocationsData, attributeCount,
                "Vertex attribute locations", true);
        std::vector<int> attributeFormats = intsFromPointer(attributeFormatsData, attributeCount,
                "Vertex attribute formats", true);
        std::vector<int> attributeOffsets = intsFromPointer(attributeOffsetsData, attributeCount,
                "Vertex attribute offsets", true);
        if (vertexStrides.size() != vertexStepModes.size()) {
            throw std::runtime_error("desktop C++ Vulkan vertex layout arrays must have the same length");
        }
        if (attributeBindings.size() != attributeLocations.size()
                || attributeLocations.size() != attributeFormats.size()
                || attributeLocations.size() != attributeOffsets.size()) {
            throw std::runtime_error("desktop C++ Vulkan vertex attribute arrays must have the same length");
        }

        std::vector<VkVertexInputBindingDescription> bindingDescriptions(vertexStrides.size());
        std::vector<VkVertexInputAttributeDescription> attributeDescriptions(attributeLocations.size());
        for (size_t i = 0; i < vertexStrides.size(); i++) {
            if (vertexStrides[i] <= 0) {
                throw std::runtime_error("desktop C++ Vulkan vertex layout stride must be greater than zero");
            }
            bindingDescriptions[i].binding = static_cast<uint32_t>(i);
            bindingDescriptions[i].stride = static_cast<uint32_t>(vertexStrides[i]);
            bindingDescriptions[i].inputRate = vertexStepModes[i] == 1
                    ? VK_VERTEX_INPUT_RATE_INSTANCE : VK_VERTEX_INPUT_RATE_VERTEX;
        }
        for (size_t i = 0; i < attributeLocations.size(); i++) {
            int binding = attributeBindings[i];
            if (binding < 0 || binding >= static_cast<int>(vertexStrides.size())) {
                throw std::runtime_error("desktop C++ Vulkan vertex attribute binding is out of range");
            }
            attributeDescriptions[i].binding = static_cast<uint32_t>(binding);
            attributeDescriptions[i].location = static_cast<uint32_t>(attributeLocations[i]);
            attributeDescriptions[i].format = static_cast<VkFormat>(attributeFormats[i]);
            attributeDescriptions[i].offset = static_cast<uint32_t>(attributeOffsets[i]);
        }

        VkPipelineVertexInputStateCreateInfo vertexInput{};
        vertexInput.sType = VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
        if (!bindingDescriptions.empty()) {
            vertexInput.vertexBindingDescriptionCount = static_cast<uint32_t>(bindingDescriptions.size());
            vertexInput.pVertexBindingDescriptions = bindingDescriptions.data();
        }
        if (!attributeDescriptions.empty()) {
            vertexInput.vertexAttributeDescriptionCount =
                    static_cast<uint32_t>(attributeDescriptions.size());
            vertexInput.pVertexAttributeDescriptions = attributeDescriptions.data();
        }

        VkPipelineInputAssemblyStateCreateInfo inputAssembly{};
        inputAssembly.sType = VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
        if (primitiveTopology == 2) {
            inputAssembly.topology = VK_PRIMITIVE_TOPOLOGY_LINE_LIST;
        } else if (primitiveTopology == 1) {
            inputAssembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
        } else {
            inputAssembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        }

        VkPipelineViewportStateCreateInfo viewportState{};
        viewportState.sType = VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
        viewportState.viewportCount = 1;
        viewportState.scissorCount = 1;

        VkPipelineRasterizationStateCreateInfo rasterizer{};
        rasterizer.sType = VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
        rasterizer.polygonMode = VK_POLYGON_MODE_FILL;
        rasterizer.lineWidth = 1.0f;
        rasterizer.cullMode = state->cullMode;
        rasterizer.frontFace = static_cast<decltype(rasterizer.frontFace)>(state->frontFace);
        rasterizer.depthBiasEnable = state->depthBias != 0 || state->depthBiasSlope != 0;
        rasterizer.depthBiasConstantFactor = static_cast<float>(state->depthBias);
        rasterizer.depthBiasSlopeFactor = state->depthBiasSlope;
        rasterizer.depthBiasClamp = state->depthBiasClamp;

        VkPipelineMultisampleStateCreateInfo multisampling{};
        multisampling.sType = VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
        multisampling.rasterizationSamples = static_cast<decltype(multisampling.rasterizationSamples)>(state->targets.samples);
        uint32_t sampleMask = static_cast<uint32_t>(state->sampleMask);
        multisampling.pSampleMask = &sampleMask;
        multisampling.alphaToCoverageEnable = state->alphaToCoverage;

        VkPipelineColorBlendAttachmentState colorBlendAttachment{};
        colorBlendAttachment.colorWriteMask = VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT
                | VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
        colorBlendAttachment.blendEnable = VK_TRUE;
        colorBlendAttachment.srcColorBlendFactor = VK_BLEND_FACTOR_SRC_ALPHA;
        colorBlendAttachment.dstColorBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
        colorBlendAttachment.colorBlendOp = VK_BLEND_OP_ADD;
        colorBlendAttachment.srcAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
        colorBlendAttachment.dstAlphaBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
        colorBlendAttachment.alphaBlendOp = VK_BLEND_OP_ADD;

        VkPipelineColorBlendAttachmentState blendAttachments[8]{};
        for (int i = 0; i < state->targets.colorCount; ++i) {
            VkPipelineColorBlendAttachmentState& blend = blendAttachments[i];
            const int32_t* values = state->colors[i];
            blend.blendEnable = values[0];
            blend.colorWriteMask = values[1];
            blend.srcColorBlendFactor = static_cast<decltype(blend.srcColorBlendFactor)>(values[2]);
            blend.dstColorBlendFactor = static_cast<decltype(blend.dstColorBlendFactor)>(values[3]);
            blend.colorBlendOp = static_cast<decltype(blend.colorBlendOp)>(values[4]);
            blend.srcAlphaBlendFactor = static_cast<decltype(blend.srcAlphaBlendFactor)>(values[5]);
            blend.dstAlphaBlendFactor = static_cast<decltype(blend.dstAlphaBlendFactor)>(values[6]);
            blend.alphaBlendOp = static_cast<decltype(blend.alphaBlendOp)>(values[7]);
        }
        VkPipelineColorBlendStateCreateInfo colorBlending{};
        colorBlending.sType = VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
        colorBlending.attachmentCount = state->targets.colorCount;
        colorBlending.pAttachments = blendAttachments;

        VkDynamicState dynamicStates[] = {VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR};
        VkPipelineDynamicStateCreateInfo dynamicState{};
        dynamicState.sType = VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO;
        dynamicState.dynamicStateCount = 2;
        dynamicState.pDynamicStates = dynamicStates;

        VkPipelineDepthStencilStateCreateInfo depthStencil{};
        depthStencil.sType = VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO;
        depthStencil.depthTestEnable = state->depthTest;
        depthStencil.depthWriteEnable = state->depthWrite;
        depthStencil.depthCompareOp = static_cast<decltype(depthStencil.depthCompareOp)>(state->depthCompare);
        depthStencil.depthBoundsTestEnable = VK_FALSE;
        depthStencil.stencilTestEnable = state->targets.depth == 129;
        VkStencilOpState* faces[] = {&depthStencil.front, &depthStencil.back};
        for (int i = 0; i < 2; ++i) {
            faces[i]->compareOp = static_cast<decltype(faces[i]->compareOp)>(state->stencil[i * 4]);
            faces[i]->failOp = static_cast<decltype(faces[i]->failOp)>(state->stencil[i * 4 + 1]);
            faces[i]->depthFailOp = static_cast<decltype(faces[i]->depthFailOp)>(state->stencil[i * 4 + 2]);
            faces[i]->passOp = static_cast<decltype(faces[i]->passOp)>(state->stencil[i * 4 + 3]);
            faces[i]->compareMask = static_cast<uint32_t>(state->stencil[8]);
            faces[i]->writeMask = static_cast<uint32_t>(state->stencil[9]);
        }
        depthStencil.minDepthBounds = 0.0f;
        depthStencil.maxDepthBounds = 1.0f;

        std::vector<VkDescriptorSetLayout> setLayouts;
        if (pipeline->sampledTextureCount > 0) {
            pipeline->textureDescriptorSetLayout = createTextureDescriptorSetLayout(context,
                    pipeline->sampledTextureCount);
            setLayouts.push_back(pipeline->textureDescriptorSetLayout);
        }
        if (pipeline->uniformBufferEnabled) {
            pipeline->uniformDescriptorSetLayout = createUniformDescriptorSetLayout(context);
            setLayouts.push_back(pipeline->uniformDescriptorSetLayout);
        }

        VkPipelineLayoutCreateInfo layoutInfo{};
        layoutInfo.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
        layoutInfo.setLayoutCount = static_cast<uint32_t>(setLayouts.size());
        layoutInfo.pSetLayouts = setLayouts.empty() ? nullptr : setLayouts.data();
        check(vkCreatePipelineLayout(context->device, &layoutInfo, nullptr, &pipeline->layout),
                "Could not create desktop C++ Vulkan pipeline layout");

        VkGraphicsPipelineCreateInfo pipelineInfo{};
        pipelineInfo.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
        pipelineInfo.stageCount = 2;
        pipelineInfo.pStages = shaderStages;
        pipelineInfo.pVertexInputState = &vertexInput;
        pipelineInfo.pInputAssemblyState = &inputAssembly;
        pipelineInfo.pViewportState = &viewportState;
        pipelineInfo.pRasterizationState = &rasterizer;
        pipelineInfo.pMultisampleState = &multisampling;
        pipelineInfo.pColorBlendState = &colorBlending;
        pipelineInfo.pDynamicState = &dynamicState;
        pipelineInfo.pDepthStencilState = &depthStencil;
        pipelineInfo.layout = pipeline->layout;
        FdxVulkanPass targetPass{};
        targetPass.targets = state->targets;
        compatiblePass = createTargetPass(context, targetPass);
        pipelineInfo.renderPass = compatiblePass;
        pipelineInfo.subpass = 0;

        check(vkCreateGraphicsPipelines(context->device, VK_NULL_HANDLE, 1, &pipelineInfo, nullptr,
                &pipeline->pipeline), "Could not create desktop C++ Vulkan graphics pipeline");
        vkDestroyRenderPass(context->device, compatiblePass, nullptr);
        return handle(pipeline);
    } catch (const std::exception& error) {
        if (compatiblePass != VK_NULL_HANDLE) vkDestroyRenderPass(context->device, compatiblePass, nullptr);
        if (pipeline->pipeline != VK_NULL_HANDLE) {
            vkDestroyPipeline(context->device, pipeline->pipeline, nullptr);
        }
        if (pipeline->layout != VK_NULL_HANDLE) {
            vkDestroyPipelineLayout(context->device, pipeline->layout, nullptr);
        }
        if (pipeline->uniformDescriptorSetLayout != VK_NULL_HANDLE) {
            vkDestroyDescriptorSetLayout(context->device,
                    pipeline->uniformDescriptorSetLayout, nullptr);
        }
        if (pipeline->textureDescriptorSetLayout != VK_NULL_HANDLE) {
            vkDestroyDescriptorSetLayout(context->device,
                    pipeline->textureDescriptorSetLayout, nullptr);
        }
        delete pipeline;
        logNativeError("Could not create desktop C++ Vulkan render pipeline", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_begin_render_pass(int64_t contextHandle, int32_t clear,
        float red, float green, float blue, float alpha, int32_t store, int32_t depthClear,
        float depthClearValue) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->frameStarted) {
            throw std::runtime_error("Cannot begin desktop C++ Vulkan render pass outside a frame");
        }
        if (context->renderPassStarted) {
            throw std::runtime_error("desktop C++ Vulkan render pass is already active");
        }
        VkClearValue clearValues[2]{};
        clearValues[0].color.float32[0] = red;
        clearValues[0].color.float32[1] = green;
        clearValues[0].color.float32[2] = blue;
        clearValues[0].color.float32[3] = alpha;
        clearValues[1].depthStencil.depth = depthClearValue;
        clearValues[1].depthStencil.stencil = 0;

        VkRenderPassBeginInfo renderPassInfo{};
        renderPassInfo.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
        renderPassInfo.renderPass = selectRenderPass(context, clear != 0, store != 0,
                depthClear != 0);
        renderPassInfo.framebuffer = context->framebuffers[context->imageIndex];
        renderPassInfo.renderArea.offset = {0, 0};
        renderPassInfo.renderArea.extent = context->extent;
        renderPassInfo.clearValueCount = 2;
        renderPassInfo.pClearValues = clearValues;

        VkCommandBuffer commandBuffer = currentFrame(context).commandBuffer;
        vkCmdBeginRenderPass(commandBuffer, &renderPassInfo, VK_SUBPASS_CONTENTS_INLINE);

        VkViewport viewport{};
        viewport.x = 0.0f;
        viewport.y = static_cast<float>(context->extent.height);
        viewport.width = static_cast<float>(context->extent.width);
        viewport.height = -static_cast<float>(context->extent.height);
        viewport.minDepth = 0.0f;
        viewport.maxDepth = 1.0f;
        VkRect2D scissor{};
        scissor.offset = {0, 0};
        scissor.extent = context->extent;
        vkCmdSetViewport(commandBuffer, 0, 1, &viewport);
        vkCmdSetScissor(commandBuffer, 0, 1, &scissor);
        context->renderPassStarted = true;
    } catch (const std::exception& error) {
        logNativeError("Could not begin desktop C++ Vulkan render pass", error);
    }
}

extern "C" void fdx_desktop_vulkan_set_pipeline(int64_t contextHandle, int64_t pipelineHandle) {
    Context* context = ptr<Context>(contextHandle);
    Pipeline* pipeline = ptr<Pipeline>(pipelineHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot bind desktop C++ Vulkan pipeline outside a render pass");
        }
        vkCmdBindPipeline(currentFrame(context).commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
                pipeline->pipeline);
    } catch (const std::exception& error) {
        logNativeError("Could not bind desktop C++ Vulkan pipeline", error);
    }
}

extern "C" void fdx_desktop_vulkan_set_vertex_buffer(int64_t contextHandle, int32_t slot, int64_t bufferHandle) {
    Context* context = ptr<Context>(contextHandle);
    Buffer* buffer = ptr<Buffer>(bufferHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot bind desktop C++ Vulkan vertex buffer outside a render pass");
        }
        if (slot < 0) {
            throw std::runtime_error("desktop C++ Vulkan vertex buffer slot cannot be negative");
        }
        VkDeviceSize offset = 0;
        uint32_t binding = static_cast<uint32_t>(slot);
        vkCmdBindVertexBuffers(currentFrame(context).commandBuffer, binding, 1, &buffer->buffer, &offset);
    } catch (const std::exception& error) {
        logNativeError("Could not bind desktop C++ Vulkan vertex buffer", error);
    }
}

extern "C" void fdx_desktop_vulkan_set_index_buffer(int64_t contextHandle, int64_t bufferHandle) {
    Context* context = ptr<Context>(contextHandle);
    Buffer* buffer = ptr<Buffer>(bufferHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot bind desktop C++ Vulkan index buffer outside a render pass");
        }
        vkCmdBindIndexBuffer(currentFrame(context).commandBuffer, buffer->buffer, 0, VK_INDEX_TYPE_UINT16);
    } catch (const std::exception& error) {
        logNativeError("Could not bind desktop C++ Vulkan index buffer", error);
    }
}

extern "C" void fdx_desktop_vulkan_set_scissor(int64_t contextHandle, int32_t x, int32_t y,
        int32_t width, int32_t height) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot set desktop C++ Vulkan scissor outside a render pass");
        }
        if (width <= 0 || height <= 0) {
            throw std::runtime_error("desktop C++ Vulkan scissor size must be greater than zero");
        }
        VkRect2D scissor{};
        scissor.offset = {static_cast<int32_t>(x), static_cast<int32_t>(y)};
        scissor.extent = {static_cast<uint32_t>(width), static_cast<uint32_t>(height)};
        vkCmdSetScissor(currentFrame(context).commandBuffer, 0, 1, &scissor);
    } catch (const std::exception& error) {
        logNativeError("Could not set desktop C++ Vulkan scissor", error);
    }
}

extern "C" void fdx_desktop_vulkan_set_viewport(int64_t contextHandle, int32_t x, int32_t y,
        int32_t width, int32_t height) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot set desktop C++ Vulkan viewport outside a render pass");
        }
        if (width <= 0 || height <= 0) {
            throw std::runtime_error("desktop C++ Vulkan viewport size must be greater than zero");
        }
        VkViewport viewport{};
        viewport.x = static_cast<float>(x);
        viewport.y = static_cast<float>(y + height);
        viewport.width = static_cast<float>(width);
        viewport.height = -static_cast<float>(height);
        viewport.minDepth = 0.0f;
        viewport.maxDepth = 1.0f;
        vkCmdSetViewport(currentFrame(context).commandBuffer, 0, 1, &viewport);
    } catch (const std::exception& error) {
        logNativeError("Could not set desktop C++ Vulkan viewport", error);
    }
}

extern "C" void fdx_desktop_vulkan_bind_textures(int64_t contextHandle, int64_t pipelineHandle,
        const int64_t* textureHandles, int32_t count) {
    Context* context = ptr<Context>(contextHandle);
    Pipeline* pipeline = ptr<Pipeline>(pipelineHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot bind desktop C++ Vulkan textures outside a render pass");
        }
        if (textureHandles == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan texture handles cannot be null");
        }
        if (count < 0 || count > 16) {
            throw std::runtime_error("desktop C++ Vulkan supports at most 16 texture bindings");
        }
        Texture* textures[16]{};
        for (int i = 0; i < count; i++) {
            textures[static_cast<size_t>(i)] = ptr<Texture>(textureHandles[static_cast<size_t>(i)]);
        }
        bindTextureDescriptors(context, pipeline, textures, static_cast<int>(count));
    } catch (const std::exception& error) {
        logNativeError("Could not bind desktop C++ Vulkan textures", error);
    }
}

extern "C" int32_t fdx_desktop_vulkan_bind_uniforms(int64_t contextHandle, int64_t pipelineHandle,
        void* data, int32_t size) {
    Context* context = ptr<Context>(contextHandle);
    Pipeline* pipeline = ptr<Pipeline>(pipelineHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot bind desktop C++ Vulkan uniforms outside a render pass");
        }
        if (data == nullptr) {
            throw std::runtime_error("desktop C++ Vulkan uniform uploads require a direct ByteBuffer");
        }
        bindUniformDescriptor(context, pipeline, data, static_cast<int>(size));
        return 1;
    } catch (const std::exception& error) {
        logNativeError("Could not bind desktop C++ Vulkan uniforms", error);
        return 0;
    }
}

extern "C" void fdx_desktop_vulkan_draw(int64_t contextHandle, int32_t vertexCount,
        int32_t instanceCount, int32_t firstVertex, int32_t firstInstance) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot draw desktop C++ Vulkan geometry outside a render pass");
        }
        vkCmdDraw(currentFrame(context).commandBuffer, static_cast<uint32_t>(vertexCount),
                static_cast<uint32_t>(instanceCount), static_cast<uint32_t>(firstVertex),
                static_cast<uint32_t>(firstInstance));
    } catch (const std::exception& error) {
        logNativeError("Could not draw desktop C++ Vulkan geometry", error);
    }
}

extern "C" void fdx_desktop_vulkan_draw_indexed(int64_t contextHandle, int32_t indexCount,
        int32_t instanceCount, int32_t firstIndex, int32_t baseVertex, int32_t firstInstance) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->renderPassStarted) {
            throw std::runtime_error("Cannot draw indexed desktop C++ Vulkan geometry outside a render pass");
        }
        vkCmdDrawIndexed(currentFrame(context).commandBuffer, static_cast<uint32_t>(indexCount),
                static_cast<uint32_t>(instanceCount), static_cast<uint32_t>(firstIndex),
                static_cast<int32_t>(baseVertex), static_cast<uint32_t>(firstInstance));
    } catch (const std::exception& error) {
        logNativeError("Could not draw indexed desktop C++ Vulkan geometry", error);
    }
}

extern "C" void fdx_desktop_vulkan_end_render_pass(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    try {
        if (!context->renderPassStarted) {
            return;
        }
        vkCmdEndRenderPass(currentFrame(context).commandBuffer);
        context->renderPassStarted = false;
    } catch (const std::exception& error) {
        logNativeError("Could not end desktop C++ Vulkan render pass", error);
    }
}

extern "C" int32_t fdx_desktop_vulkan_supports_read_pixels_rgba8(int64_t contextHandle) {
    return ptr<Context>(contextHandle)->swapchainTransferSrcSupported ? 1 : 0;
}

extern "C" int32_t fdx_desktop_vulkan_surface_format(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    return static_cast<int32_t>(context->surfaceFormat);
}

extern "C" void fdx_desktop_vulkan_destroy_shader_module(int64_t shaderModuleHandle) {
    ShaderModule* module = ptr<ShaderModule>(shaderModuleHandle);
    if (module == nullptr) {
        return;
    }
    if (module->context != nullptr && module->context->device != VK_NULL_HANDLE) {
        // Pipeline creation has consumed these modules; GPU execution does not retain them.
        if (module->fragment != VK_NULL_HANDLE) {
            vkDestroyShaderModule(module->context->device, module->fragment, nullptr);
        }
        if (module->vertex != VK_NULL_HANDLE) {
            vkDestroyShaderModule(module->context->device, module->vertex, nullptr);
        }
    }
    delete module;
}

extern "C" void fdx_desktop_vulkan_destroy_render_pipeline(int64_t pipelineHandle, int32_t published) {
    Pipeline* pipeline = ptr<Pipeline>(pipelineHandle);
    if (pipeline == nullptr) {
        return;
    }
    if (pipeline->context != nullptr && pipeline->context->device != VK_NULL_HANDLE) {
        if (published && pipeline->context->frameStarted) {
            RetiredPipeline retired{};
            retired.pipeline = pipeline->pipeline;
            retired.layout = pipeline->layout;
            retired.uniformDescriptorSetLayout = pipeline->uniformDescriptorSetLayout;
            retired.textureDescriptorSetLayout = pipeline->textureDescriptorSetLayout;
            currentFrame(pipeline->context).retiredPipelines.push_back(retired);
        } else {
            // An unpublished preparation result has never been recorded or submitted.
            if (published) waitDeviceIdleBeforeDestroy(pipeline->context, "render pipeline");
            if (pipeline->pipeline != VK_NULL_HANDLE) {
                vkDestroyPipeline(pipeline->context->device, pipeline->pipeline, nullptr);
            }
            if (pipeline->layout != VK_NULL_HANDLE) {
                vkDestroyPipelineLayout(pipeline->context->device, pipeline->layout, nullptr);
            }
            if (pipeline->uniformDescriptorSetLayout != VK_NULL_HANDLE) {
                vkDestroyDescriptorSetLayout(pipeline->context->device,
                        pipeline->uniformDescriptorSetLayout, nullptr);
            }
            if (pipeline->textureDescriptorSetLayout != VK_NULL_HANDLE) {
                vkDestroyDescriptorSetLayout(pipeline->context->device,
                        pipeline->textureDescriptorSetLayout, nullptr);
            }
        }
    }
    delete pipeline;
}

extern "C" void fdx_desktop_vulkan_destroy_buffer(int64_t bufferHandle) {
    Buffer* buffer = ptr<Buffer>(bufferHandle);
    if (buffer == nullptr) {
        return;
    }
    if (buffer->context != nullptr && buffer->context->device != VK_NULL_HANDLE) {
        if (buffer->context->frameStarted) {
            RetiredBuffer retired{};
            retired.buffer = buffer->buffer;
            retired.memory = buffer->memory;
            retired.mapped = buffer->mapped;
            currentFrame(buffer->context).retiredBuffers.push_back(retired);
        } else {
            waitDeviceIdleBeforeDestroy(buffer->context, "buffer");
            if (buffer->mapped != nullptr && buffer->memory != VK_NULL_HANDLE) {
                vkUnmapMemory(buffer->context->device, buffer->memory);
            }
            if (buffer->buffer != VK_NULL_HANDLE) {
                vkDestroyBuffer(buffer->context->device, buffer->buffer, nullptr);
            }
            if (buffer->memory != VK_NULL_HANDLE) {
                vkFreeMemory(buffer->context->device, buffer->memory, nullptr);
            }
        }
    }
    delete buffer;
}

extern "C" void fdx_desktop_vulkan_destroy_texture(int64_t textureHandle) {
    Texture* texture = ptr<Texture>(textureHandle);
    if (texture == nullptr) {
        return;
    }
    if (texture->context != nullptr && texture->context->device != VK_NULL_HANDLE) {
        if (!texture->context->frameStarted) waitDeviceIdleBeforeDestroy(texture->context, "texture views");
        invalidateTargetFramebuffers(texture->context);
        if (texture->context->frameStarted) {
            RetiredTexture retired{};
            retired.image = texture->image;
            retired.memory = texture->memory;
            retired.imageView = texture->imageView;
            retired.sampler = texture->sampler;
            retired.mipViews = texture->mipViews;
            currentFrame(texture->context).retiredTextures.push_back(retired);
        } else {
            waitDeviceIdleBeforeDestroy(texture->context, "texture");
            for (VkImageView view : texture->mipViews)
                vkDestroyImageView(texture->context->device, view, nullptr);
            if (texture->sampler != VK_NULL_HANDLE) {
                vkDestroySampler(texture->context->device, texture->sampler, nullptr);
            }
            if (texture->imageView != VK_NULL_HANDLE) {
                vkDestroyImageView(texture->context->device, texture->imageView, nullptr);
            }
            if (texture->image != VK_NULL_HANDLE) {
                vkDestroyImage(texture->context->device, texture->image, nullptr);
            }
            if (texture->memory != VK_NULL_HANDLE) {
                vkFreeMemory(texture->context->device, texture->memory, nullptr);
            }
        }
    }
    delete texture;
}

extern "C" void fdx_desktop_vulkan_destroy(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    if (context != nullptr && context->references.fetch_sub(1) == 1) destroyContext(context);
}

extern "C" void fdx_desktop_vulkan_retain(int64_t contextHandle) {
    ptr<Context>(contextHandle)->references.fetch_add(1);
}

extern "C" void fdx_desktop_vulkan_wait_preparations(int64_t contextHandle) {
    Context* context = ptr<Context>(contextHandle);
    // The application's reference keeps the context alive throughout this wait.
    while (context->references.load() > 1) {
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }
}
