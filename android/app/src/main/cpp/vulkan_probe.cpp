#include <jni.h>
#include <vulkan/vulkan.h>

#include <sstream>
#include <string>
#include <vector>

static std::string versionString(uint32_t version) {
    std::ostringstream out;
    out << VK_VERSION_MAJOR(version) << "." << VK_VERSION_MINOR(version) << "." << VK_VERSION_PATCH(version);
    return out.str();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_VulkanProbe_query(JNIEnv* env, jobject /* thiz */) {
    VkApplicationInfo appInfo{};
    appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    appInfo.pApplicationName = "PocketWindows hardware probe";
    appInfo.applicationVersion = 1;
    appInfo.pEngineName = "PocketWindows";
    appInfo.engineVersion = 1;
    appInfo.apiVersion = VK_API_VERSION_1_0;

    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;

    VkInstance instance = VK_NULL_HANDLE;
    VkResult createResult = vkCreateInstance(&createInfo, nullptr, &instance);
    if (createResult != VK_SUCCESS) {
        std::string error = "Vulkan instance creation failed (VkResult " + std::to_string(createResult) + ").";
        return env->NewStringUTF(error.c_str());
    }

    uint32_t deviceCount = 0;
    VkResult countResult = vkEnumeratePhysicalDevices(instance, &deviceCount, nullptr);
    if (countResult != VK_SUCCESS || deviceCount == 0) {
        vkDestroyInstance(instance, nullptr);
        std::string error = "No Vulkan physical devices found (VkResult " + std::to_string(countResult) + ").";
        return env->NewStringUTF(error.c_str());
    }

    std::vector<VkPhysicalDevice> devices(deviceCount);
    vkEnumeratePhysicalDevices(instance, &deviceCount, devices.data());

    std::ostringstream report;
    report << "Vulkan instance: created\n";
    report << "Physical devices: " << deviceCount << "\n";

    for (uint32_t i = 0; i < deviceCount; ++i) {
        VkPhysicalDeviceProperties properties{};
        vkGetPhysicalDeviceProperties(devices[i], &properties);

        uint32_t extensionCount = 0;
        vkEnumerateDeviceExtensionProperties(devices[i], nullptr, &extensionCount, nullptr);
        std::vector<VkExtensionProperties> extensions(extensionCount);
        if (extensionCount > 0) {
            vkEnumerateDeviceExtensionProperties(devices[i], nullptr, &extensionCount, extensions.data());
        }

        VkPhysicalDeviceMemoryProperties memory{};
        vkGetPhysicalDeviceMemoryProperties(devices[i], &memory);
        VkDeviceSize largestDeviceLocalHeap = 0;
        for (uint32_t h = 0; h < memory.memoryHeapCount; ++h) {
            if ((memory.memoryHeaps[h].flags & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0 &&
                memory.memoryHeaps[h].size > largestDeviceLocalHeap) {
                largestDeviceLocalHeap = memory.memoryHeaps[h].size;
            }
        }

        report << "\nGPU " << (i + 1) << ": " << properties.deviceName << "\n";
        report << "Vendor ID: 0x" << std::hex << properties.vendorID << std::dec << "\n";
        report << "Device ID: 0x" << std::hex << properties.deviceID << std::dec << "\n";
        report << "Device type: " << static_cast<int>(properties.deviceType) << "\n";
        report << "Vulkan API: " << versionString(properties.apiVersion) << "\n";
        report << "Driver version: " << properties.driverVersion << "\n";
        report << "Device-local heap: " << (largestDeviceLocalHeap / (1024 * 1024)) << " MiB\n";
        report << "Device extensions: " << extensionCount << "\n";

        const char* wanted[] = {
            "VK_KHR_swapchain",
            "VK_KHR_maintenance1",
            "VK_KHR_shader_float16_int8",
            "VK_KHR_16bit_storage",
            "VK_KHR_timeline_semaphore",
            "VK_KHR_buffer_device_address",
            "VK_EXT_descriptor_indexing",
            "VK_KHR_synchronization2",
            "VK_KHR_dynamic_rendering",
            "VK_EXT_robustness2",
            "VK_KHR_shader_float_controls"
        };
        for (const char* name : wanted) {
            for (const auto& extension : extensions) {
                if (std::string(extension.extensionName) == name) {
                    report << "  + " << name << "\n";
                    break;
                }
            }
        }
    }

    vkDestroyInstance(instance, nullptr);
    const std::string result = report.str();
    return env->NewStringUTF(result.c_str());
}
