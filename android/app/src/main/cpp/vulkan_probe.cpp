#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <vulkan/vulkan.h>
#include <sstream>
#include <string>
#include <vector>
#include <algorithm>

static std::string versionString(uint32_t v) {
    std::ostringstream o;
    o << VK_VERSION_MAJOR(v) << "." << VK_VERSION_MINOR(v) << "." << VK_VERSION_PATCH(v);
    return o.str();
}
static bool hasExt(const std::vector<VkExtensionProperties>& xs, const char* n) {
    return std::any_of(xs.begin(), xs.end(), [n](const VkExtensionProperties& x) {
        return std::string(x.extensionName) == n;
    });
}
static const char* queueFlags(VkQueueFlags f) {
    static thread_local std::string s;
    s.clear();
    if (f & VK_QUEUE_GRAPHICS_BIT) s += "GRAPHICS ";
    if (f & VK_QUEUE_COMPUTE_BIT) s += "COMPUTE ";
    if (f & VK_QUEUE_TRANSFER_BIT) s += "TRANSFER ";
    if (f & VK_QUEUE_SPARSE_BINDING_BIT) s += "SPARSE ";
    return s.empty() ? "NONE" : s.c_str();
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_VulkanProbe_query(JNIEnv* env, jobject) {
    VkApplicationInfo ai{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    ai.pApplicationName = "PocketWindows probe";
    ai.applicationVersion = 1;
    ai.pEngineName = "PocketWindows";
    ai.engineVersion = 1;
    ai.apiVersion = VK_API_VERSION_1_0;
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = &ai;
    VkInstance instance = VK_NULL_HANDLE;
    VkResult r = vkCreateInstance(&ci, nullptr, &instance);
    if (r != VK_SUCCESS) {
        std::string e = "Vulkan instance creation failed (VkResult " + std::to_string(r) + ").";
        return env->NewStringUTF(e.c_str());
    }
    std::ostringstream o;
    o << "Vulkan instance: created\n";
    uint32_t ic = 0;
    vkEnumerateInstanceExtensionProperties(nullptr, &ic, nullptr);
    std::vector<VkExtensionProperties> ix(ic);
    if (ic) vkEnumerateInstanceExtensionProperties(nullptr, &ic, ix.data());
    o << "Instance extensions: " << ic << "\nAndroid surface extension: "
      << (hasExt(ix, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME) ? "available" : "not advertised") << "\n";
    uint32_t dc = 0;
    r = vkEnumeratePhysicalDevices(instance, &dc, nullptr);
    if (r != VK_SUCCESS || !dc) {
        vkDestroyInstance(instance, nullptr);
        std::string e = "No Vulkan physical devices found (VkResult " + std::to_string(r) + ").";
        return env->NewStringUTF(e.c_str());
    }
    std::vector<VkPhysicalDevice> ds(dc);
    vkEnumeratePhysicalDevices(instance, &dc, ds.data());
    o << "Physical devices: " << dc << "\n";
    struct F { VkFormat f; const char* n; };
    const F fs[] = {
        {VK_FORMAT_R8G8B8A8_UNORM, "R8G8B8A8_UNORM"},
        {VK_FORMAT_B8G8R8A8_UNORM, "B8G8R8A8_UNORM"},
        {VK_FORMAT_R16G16B16A16_SFLOAT, "R16G16B16A16_SFLOAT"},
        {VK_FORMAT_D32_SFLOAT, "D32_SFLOAT"},
        {VK_FORMAT_BC1_RGBA_UNORM_BLOCK, "BC1_RGBA"},
        {VK_FORMAT_ETC2_R8G8B8A8_UNORM_BLOCK, "ETC2_RGBA8"},
        {VK_FORMAT_ASTC_4x4_UNORM_BLOCK, "ASTC_4x4"}
    };
    for (uint32_t i = 0; i < dc; i++) {
        VkPhysicalDevice d = ds[i];
        VkPhysicalDeviceProperties p{};
        vkGetPhysicalDeviceProperties(d, &p);
        VkPhysicalDeviceFeatures ft{};
        vkGetPhysicalDeviceFeatures(d, &ft);
        uint32_t ec = 0;
        vkEnumerateDeviceExtensionProperties(d, nullptr, &ec, nullptr);
        std::vector<VkExtensionProperties> ex(ec);
        if (ec) vkEnumerateDeviceExtensionProperties(d, nullptr, &ec, ex.data());
        VkPhysicalDeviceMemoryProperties mp{};
        vkGetPhysicalDeviceMemoryProperties(d, &mp);
        VkDeviceSize heap = 0;
        for (uint32_t h = 0; h < mp.memoryHeapCount; h++)
            if (mp.memoryHeaps[h].flags & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT)
                heap = std::max(heap, mp.memoryHeaps[h].size);
        o << "\nGPU " << i + 1 << ": " << p.deviceName
          << "\nVendor ID: 0x" << std::hex << p.vendorID
          << "\nDevice ID: 0x" << p.deviceID << std::dec
          << "\nDevice type: " << (int)p.deviceType
          << "\nVulkan API: " << versionString(p.apiVersion)
          << "\nDriver version: " << p.driverVersion
          << "\nDevice-local heap (reported): " << heap / (1024 * 1024) << " MiB"
          << "\nMemory heaps: " << mp.memoryHeapCount
          << "\nMemory types: " << mp.memoryTypeCount
          << "\nDevice extensions: " << ec << "\n";
        o << "Core features: geometryShader=" << ft.geometryShader
          << ", tessellationShader=" << ft.tessellationShader
          << ", samplerAnisotropy=" << ft.samplerAnisotropy
          << ", shaderInt64=" << ft.shaderInt64
          << ", ETC2=" << ft.textureCompressionETC2
          << ", ASTC_LDR=" << ft.textureCompressionASTC_LDR
          << ", BC=" << ft.textureCompressionBC << "\n";
        uint32_t qc = 0;
        vkGetPhysicalDeviceQueueFamilyProperties(d, &qc, nullptr);
        std::vector<VkQueueFamilyProperties> qs(qc);
        if (qc) vkGetPhysicalDeviceQueueFamilyProperties(d, &qc, qs.data());
        o << "Queue families: " << qc << "\n";
        for (uint32_t q = 0; q < qc; q++)
            o << " queue[" << q << "]: " << queueFlags(qs[q].queueFlags)
              << "count=" << qs[q].queueCount << ", timestampValidBits=" << qs[q].timestampValidBits << "\n";
        o << "Format support (optimal tiling):\n";
        for (const auto& x : fs) {
            VkFormatProperties fp{};
            vkGetPhysicalDeviceFormatProperties(d, x.f, &fp);
            VkFormatFeatureFlags b = fp.optimalTilingFeatures;
            o << " " << x.n << ": sampled=" << !!(b & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT)
              << ", colorAttachment=" << !!(b & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT)
              << ", depthStencil=" << !!(b & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)
              << ", blitSrc=" << !!(b & VK_FORMAT_FEATURE_BLIT_SRC_BIT)
              << ", blitDst=" << !!(b & VK_FORMAT_FEATURE_BLIT_DST_BIT) << "\n";
        }
        const char* wanted[] = {
            VK_KHR_SWAPCHAIN_EXTENSION_NAME, VK_KHR_TIMELINE_SEMAPHORE_EXTENSION_NAME,
            VK_KHR_BUFFER_DEVICE_ADDRESS_EXTENSION_NAME, VK_KHR_SYNCHRONIZATION_2_EXTENSION_NAME,
            VK_KHR_DYNAMIC_RENDERING_EXTENSION_NAME, VK_EXT_DESCRIPTOR_INDEXING_EXTENSION_NAME,
            VK_EXT_ROBUSTNESS_2_EXTENSION_NAME, VK_KHR_SHADER_FLOAT_CONTROLS_EXTENSION_NAME,
            VK_KHR_16BIT_STORAGE_EXTENSION_NAME
        };
        o << "Selected extensions:\n";
        for (const char* n : wanted) if (hasExt(ex, n)) o << " + " << n << "\n";
    }
    o << "\nPresentation status: NOT TESTED (requires an Android native window surface).\n"
      << "Memory budget status: NOT QUERIED (requires enabling VK_EXT_memory_budget on a logical device).\n";
    vkDestroyInstance(instance, nullptr);
    return env->NewStringUTF(o.str().c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_VulkanProbe_testSurface(JNIEnv* env, jobject, jobject javaSurface) {
    ANativeWindow* window = ANativeWindow_fromSurface(env, javaSurface);
    if (!window) return env->NewStringUTF("Surface test failed: Android did not provide a native window.");

    VkInstance instance = VK_NULL_HANDLE;
    VkSurfaceKHR surface = VK_NULL_HANDLE;
    VkDevice device = VK_NULL_HANDLE;
    VkSwapchainKHR swapchain = VK_NULL_HANDLE;
    VkCommandPool commandPool = VK_NULL_HANDLE;
    VkSemaphore acquired = VK_NULL_HANDLE, rendered = VK_NULL_HANDLE;
    VkCommandBuffer command = VK_NULL_HANDLE;
    std::string result;
    auto cleanup = [&]() {
        if (device) vkDeviceWaitIdle(device);
        if (commandPool && device) vkDestroyCommandPool(device, commandPool, nullptr);
        if (acquired && device) vkDestroySemaphore(device, acquired, nullptr);
        if (rendered && device) vkDestroySemaphore(device, rendered, nullptr);
        if (swapchain && device) vkDestroySwapchainKHR(device, swapchain, nullptr);
        if (device) vkDestroyDevice(device, nullptr);
        if (surface && instance) vkDestroySurfaceKHR(instance, surface, nullptr);
        if (instance) vkDestroyInstance(instance, nullptr);
        ANativeWindow_release(window);
    };
    auto fail = [&](const char* step, VkResult code) {
        result = std::string("Surface test failed at ") + step + " (VkResult " + std::to_string(code) + ").";
        cleanup();
        return env->NewStringUTF(result.c_str());
    };

    const char* instanceExts[] = {VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
    VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    app.pApplicationName = "PocketWindows surface smoke test";
    app.apiVersion = VK_API_VERSION_1_0;
    VkInstanceCreateInfo ici{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ici.pApplicationInfo = &app;
    ici.enabledExtensionCount = 2;
    ici.ppEnabledExtensionNames = instanceExts;
    VkResult vr = vkCreateInstance(&ici, nullptr, &instance);
    if (vr != VK_SUCCESS) return fail("instance creation", vr);

    VkAndroidSurfaceCreateInfoKHR sci{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
    sci.window = window;
    vr = vkCreateAndroidSurfaceKHR(instance, &sci, nullptr, &surface);
    if (vr != VK_SUCCESS) return fail("Android surface creation", vr);

    uint32_t count = 0;
    vr = vkEnumeratePhysicalDevices(instance, &count, nullptr);
    if (vr != VK_SUCCESS || count == 0) return fail("physical-device enumeration", vr);
    std::vector<VkPhysicalDevice> physicals(count);
    vr = vkEnumeratePhysicalDevices(instance, &count, physicals.data());
    if (vr != VK_SUCCESS) return fail("physical-device enumeration", vr);

    VkPhysicalDevice chosen = VK_NULL_HANDLE;
    uint32_t family = UINT32_MAX;
    for (VkPhysicalDevice candidate : physicals) {
        uint32_t extCount = 0;
        vkEnumerateDeviceExtensionProperties(candidate, nullptr, &extCount, nullptr);
        std::vector<VkExtensionProperties> extensions(extCount);
        if (extCount) vkEnumerateDeviceExtensionProperties(candidate, nullptr, &extCount, extensions.data());
        if (!hasExt(extensions, VK_KHR_SWAPCHAIN_EXTENSION_NAME)) continue;
        uint32_t familyCount = 0;
        vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, nullptr);
        std::vector<VkQueueFamilyProperties> families(familyCount);
        if (familyCount) vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, families.data());
        for (uint32_t q = 0; q < familyCount; q++) {
            VkBool32 present = VK_FALSE;
            VkResult support = vkGetPhysicalDeviceSurfaceSupportKHR(candidate, q, surface, &present);
            if (support == VK_SUCCESS && present && (families[q].queueFlags & VK_QUEUE_GRAPHICS_BIT)) {
                chosen = candidate;
                family = q;
                break;
            }
        }
        if (chosen) break;
    }
    if (!chosen) {
        cleanup();
        return env->NewStringUTF("Surface created, but no graphics queue with VK_KHR_swapchain presentation support was found.");
    }

    VkSurfaceCapabilitiesKHR caps{};
    vr = vkGetPhysicalDeviceSurfaceCapabilitiesKHR(chosen, surface, &caps);
    if (vr != VK_SUCCESS) return fail("surface-capabilities query", vr);
    uint32_t formatCount = 0;
    vr = vkGetPhysicalDeviceSurfaceFormatsKHR(chosen, surface, &formatCount, nullptr);
    if (vr != VK_SUCCESS || formatCount == 0) return fail("surface-format query", vr);
    std::vector<VkSurfaceFormatKHR> formats(formatCount);
    vr = vkGetPhysicalDeviceSurfaceFormatsKHR(chosen, surface, &formatCount, formats.data());
    if (vr != VK_SUCCESS) return fail("surface-format query", vr);

    VkSurfaceFormatKHR chosenFormat = formats[0];
    for (const auto& f : formats) {
        if (f.format == VK_FORMAT_R8G8B8A8_UNORM || f.format == VK_FORMAT_B8G8R8A8_UNORM) {
            chosenFormat = f;
            break;
        }
    }
    VkExtent2D extent = caps.currentExtent;
    if (extent.width == UINT32_MAX) {
        const uint32_t windowWidth = static_cast<uint32_t>(std::max(0, ANativeWindow_getWidth(window)));
        const uint32_t windowHeight = static_cast<uint32_t>(std::max(0, ANativeWindow_getHeight(window)));
        extent.width = std::max(caps.minImageExtent.width, std::min(windowWidth, caps.maxImageExtent.width));
        extent.height = std::max(caps.minImageExtent.height, std::min(windowHeight, caps.maxImageExtent.height));
    }
    if (extent.width == 0 || extent.height == 0) {
        cleanup();
        return env->NewStringUTF("Android surface is valid but has zero-sized dimensions; retry after it is visible.");
    }
    const bool canClear = (caps.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_DST_BIT) != 0;
    const VkImageUsageFlags usage = canClear ? VK_IMAGE_USAGE_TRANSFER_DST_BIT : VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    if (!canClear && !(caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)) {
        cleanup();
        return env->NewStringUTF("Surface supports neither transfer-destination nor color-attachment swapchain images.");
    }

    float priority = 1.0f;
    VkDeviceQueueCreateInfo qci{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
    qci.queueFamilyIndex = family;
    qci.queueCount = 1;
    qci.pQueuePriorities = &priority;
    const char* deviceExts[] = {VK_KHR_SWAPCHAIN_EXTENSION_NAME};
    VkDeviceCreateInfo dci{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
    dci.queueCreateInfoCount = 1;
    dci.pQueueCreateInfos = &qci;
    dci.enabledExtensionCount = 1;
    dci.ppEnabledExtensionNames = deviceExts;
    vr = vkCreateDevice(chosen, &dci, nullptr, &device);
    if (vr != VK_SUCCESS) return fail("logical-device creation", vr);
    VkQueue queue = VK_NULL_HANDLE;
    vkGetDeviceQueue(device, family, 0, &queue);

    uint32_t imageCount = caps.minImageCount + 1;
    if (caps.maxImageCount && imageCount > caps.maxImageCount) imageCount = caps.maxImageCount;
    VkSwapchainCreateInfoKHR sw{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
    sw.surface = surface;
    sw.minImageCount = imageCount;
    sw.imageFormat = chosenFormat.format;
    sw.imageColorSpace = chosenFormat.colorSpace;
    sw.imageExtent = extent;
    sw.imageArrayLayers = 1;
    sw.imageUsage = usage;
    sw.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
    sw.preTransform = caps.currentTransform;
    sw.compositeAlpha = (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
        ? VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR : (VkCompositeAlphaFlagBitsKHR)(caps.supportedCompositeAlpha & (~caps.supportedCompositeAlpha + 1));
    sw.presentMode = VK_PRESENT_MODE_FIFO_KHR;
    sw.clipped = VK_TRUE;
    vr = vkCreateSwapchainKHR(device, &sw, nullptr, &swapchain);
    if (vr != VK_SUCCESS) return fail("swapchain creation", vr);

    uint32_t actualImages = 0;
    vr = vkGetSwapchainImagesKHR(device, swapchain, &actualImages, nullptr);
    if (vr != VK_SUCCESS || actualImages == 0) return fail("swapchain-image query", vr);
    std::vector<VkImage> images(actualImages);
    vr = vkGetSwapchainImagesKHR(device, swapchain, &actualImages, images.data());
    if (vr != VK_SUCCESS) return fail("swapchain-image query", vr);

    VkCommandPoolCreateInfo pci{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
    pci.queueFamilyIndex = family;
    pci.flags = VK_COMMAND_POOL_CREATE_TRANSIENT_BIT;
    vr = vkCreateCommandPool(device, &pci, nullptr, &commandPool);
    if (vr != VK_SUCCESS) return fail("command-pool creation", vr);
    VkCommandBufferAllocateInfo cai{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
    cai.commandPool = commandPool;
    cai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    cai.commandBufferCount = 1;
    vr = vkAllocateCommandBuffers(device, &cai, &command);
    if (vr != VK_SUCCESS) return fail("command-buffer allocation", vr);
    VkSemaphoreCreateInfo sem{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
    vr = vkCreateSemaphore(device, &sem, nullptr, &acquired);
    if (vr != VK_SUCCESS) return fail("acquire-semaphore creation", vr);
    vr = vkCreateSemaphore(device, &sem, nullptr, &rendered);
    if (vr != VK_SUCCESS) return fail("present-semaphore creation", vr);

    uint32_t imageIndex = 0;
    vr = vkAcquireNextImageKHR(device, swapchain, UINT64_MAX, acquired, VK_NULL_HANDLE, &imageIndex);
    if (vr != VK_SUCCESS && vr != VK_SUBOPTIMAL_KHR) return fail("swapchain image acquisition", vr);

    VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    vr = vkBeginCommandBuffer(command, &begin);
    if (vr != VK_SUCCESS) return fail("command-buffer begin", vr);
    if (canClear) {
        VkImageMemoryBarrier toTransfer{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toTransfer.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        toTransfer.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        toTransfer.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toTransfer.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toTransfer.image = images[imageIndex];
        toTransfer.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        toTransfer.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
            0, 0, nullptr, 0, nullptr, 1, &toTransfer);
        VkClearColorValue color{{0.08f, 0.35f, 0.28f, 1.0f}};
        VkImageSubresourceRange range{VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdClearColorImage(command, images[imageIndex], VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &color, 1, &range);
        VkImageMemoryBarrier toPresent{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toPresent.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        toPresent.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        toPresent.newLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        toPresent.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toPresent.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toPresent.image = images[imageIndex];
        toPresent.subresourceRange = range;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0, 0, nullptr, 0, nullptr, 1, &toPresent);
    } else {
        VkImageMemoryBarrier toPresent{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toPresent.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        toPresent.newLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        toPresent.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toPresent.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toPresent.image = images[imageIndex];
        toPresent.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0, 0, nullptr, 0, nullptr, 1, &toPresent);
    }
    vr = vkEndCommandBuffer(command);
    if (vr != VK_SUCCESS) return fail("command-buffer end", vr);
    VkPipelineStageFlags waitStage = VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
    VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
    submit.waitSemaphoreCount = 1;
    submit.pWaitSemaphores = &acquired;
    submit.pWaitDstStageMask = &waitStage;
    submit.commandBufferCount = 1;
    submit.pCommandBuffers = &command;
    submit.signalSemaphoreCount = 1;
    submit.pSignalSemaphores = &rendered;
    vr = vkQueueSubmit(queue, 1, &submit, VK_NULL_HANDLE);
    if (vr != VK_SUCCESS) return fail("queue submission", vr);

    VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
    present.waitSemaphoreCount = 1;
    present.pWaitSemaphores = &rendered;
    present.swapchainCount = 1;
    present.pSwapchains = &swapchain;
    present.pImageIndices = &imageIndex;
    vr = vkQueuePresentKHR(queue, &present);
    if (vr != VK_SUCCESS && vr != VK_SUBOPTIMAL_KHR) return fail("queue presentation", vr);
    vkQueueWaitIdle(queue);

    std::ostringstream success;
    success << "Vulkan Android surface: created\n"
            << "Graphics + presentation queue: supported\n"
            << "Logical device: created\n"
            << "Swapchain: created (" << extent.width << " x " << extent.height
            << ", " << actualImages << " images)\n"
            << "Image acquisition: passed\n"
            << "Queue presentation: passed\n"
            << "Frame clear: " << (canClear ? "passed (transfer clear)" : "not performed (surface lacks transfer-destination usage)") << "\n"
            << "Format: " << (int)chosenFormat.format << "\n";
    result = success.str();
    cleanup();
    return env->NewStringUTF(result.c_str());
}
