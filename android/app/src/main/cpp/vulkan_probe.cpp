#include <jni.h>
#include <vulkan/vulkan.h>
#include <sstream>
#include <string>
#include <vector>
#include <algorithm>
static std::string versionString(uint32_t v){std::ostringstream o;o<<VK_VERSION_MAJOR(v)<<"."<<VK_VERSION_MINOR(v)<<"."<<VK_VERSION_PATCH(v);return o.str();}
static bool hasExt(const std::vector<VkExtensionProperties>& xs,const char*n){return std::any_of(xs.begin(),xs.end(),[n](const VkExtensionProperties&x){return std::string(x.extensionName)==n;});}
static const char* queueFlags(VkQueueFlags f){static thread_local std::string s;s.clear();if(f&VK_QUEUE_GRAPHICS_BIT)s+="GRAPHICS ";if(f&VK_QUEUE_COMPUTE_BIT)s+="COMPUTE ";if(f&VK_QUEUE_TRANSFER_BIT)s+="TRANSFER ";if(f&VK_QUEUE_SPARSE_BINDING_BIT)s+="SPARSE ";return s.empty()?"NONE":s.c_str();}
extern "C" JNIEXPORT jstring JNICALL Java_com_mobilaunch_pocketwindows_VulkanProbe_query(JNIEnv*env,jobject){
 VkApplicationInfo ai{};ai.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;ai.pApplicationName="PocketWindows probe";ai.applicationVersion=1;ai.pEngineName="PocketWindows";ai.engineVersion=1;ai.apiVersion=VK_API_VERSION_1_1;
 VkInstanceCreateInfo ci{};ci.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;ci.pApplicationInfo=&ai;VkInstance instance=VK_NULL_HANDLE;VkResult r=vkCreateInstance(&ci,nullptr,&instance);
 if(r!=VK_SUCCESS){std::string e="Vulkan instance creation failed (VkResult "+std::to_string(r)+").";return env->NewStringUTF(e.c_str());}
 std::ostringstream o;o<<"Vulkan instance: created\\n";uint32_t ic=0;vkEnumerateInstanceExtensionProperties(nullptr,&ic,nullptr);std::vector<VkExtensionProperties> ix(ic);if(ic)vkEnumerateInstanceExtensionProperties(nullptr,&ic,ix.data());
 o<<"Instance extensions: "<<ic<<"\\nAndroid surface extension: "<<(hasExt(ix,VK_KHR_ANDROID_SURFACE_EXTENSION_NAME)?"available":"not advertised")<<"\\n";
 uint32_t dc=0;r=vkEnumeratePhysicalDevices(instance,&dc,nullptr);if(r!=VK_SUCCESS||!dc){vkDestroyInstance(instance,nullptr);std::string e="No Vulkan physical devices found (VkResult "+std::to_string(r)+").";return env->NewStringUTF(e.c_str());}
 std::vector<VkPhysicalDevice> ds(dc);vkEnumeratePhysicalDevices(instance,&dc,ds.data());o<<"Physical devices: "<<dc<<"\\n";
 struct F{VkFormat f;const char*n;};const F fs[]={{VK_FORMAT_R8G8B8A8_UNORM,"R8G8B8A8_UNORM"},{VK_FORMAT_B8G8R8A8_UNORM,"B8G8R8A8_UNORM"},{VK_FORMAT_R16G16B16A16_SFLOAT,"R16G16B16A16_SFLOAT"},{VK_FORMAT_D32_SFLOAT,"D32_SFLOAT"},{VK_FORMAT_BC1_RGBA_UNORM_BLOCK,"BC1_RGBA"},{VK_FORMAT_ETC2_R8G8B8A8_UNORM_BLOCK,"ETC2_RGBA8"},{VK_FORMAT_ASTC_4x4_UNORM_BLOCK,"ASTC_4x4"}};
 for(uint32_t i=0;i<dc;i++){VkPhysicalDevice d=ds[i];VkPhysicalDeviceProperties p{};vkGetPhysicalDeviceProperties(d,&p);VkPhysicalDeviceFeatures ft{};vkGetPhysicalDeviceFeatures(d,&ft);
 uint32_t ec=0;vkEnumerateDeviceExtensionProperties(d,nullptr,&ec,nullptr);std::vector<VkExtensionProperties> ex(ec);if(ec)vkEnumerateDeviceExtensionProperties(d,nullptr,&ec,ex.data());
 VkPhysicalDeviceMemoryProperties mp{};vkGetPhysicalDeviceMemoryProperties(d,&mp);VkDeviceSize heap=0;for(uint32_t h=0;h<mp.memoryHeapCount;h++)if(mp.memoryHeaps[h].flags&VK_MEMORY_HEAP_DEVICE_LOCAL_BIT)heap=std::max(heap,mp.memoryHeaps[h].size);
 o<<"\\nGPU "<<i+1<<": "<<p.deviceName<<"\\nVendor ID: 0x"<<std::hex<<p.vendorID<<"\\nDevice ID: 0x"<<p.deviceID<<std::dec<<"\\nDevice type: "<<(int)p.deviceType<<"\\nVulkan API: "<<versionString(p.apiVersion)<<"\\nDriver version: "<<p.driverVersion<<"\\nDevice-local heap (reported): "<<heap/(1024*1024)<<" MiB\\nMemory heaps: "<<mp.memoryHeapCount<<"\\nMemory types: "<<mp.memoryTypeCount<<"\\nDevice extensions: "<<ec<<"\\n";
 o<<"Core features: geometryShader="<<ft.geometryShader<<", tessellationShader="<<ft.tessellationShader<<", samplerAnisotropy="<<ft.samplerAnisotropy<<", shaderInt64="<<ft.shaderInt64<<", ETC2="<<ft.textureCompressionETC2<<", ASTC_LDR="<<ft.textureCompressionASTC_LDR<<", BC="<<ft.textureCompressionBC<<"\\n";
 uint32_t qc=0;vkGetPhysicalDeviceQueueFamilyProperties(d,&qc,nullptr);std::vector<VkQueueFamilyProperties> qs(qc);if(qc)vkGetPhysicalDeviceQueueFamilyProperties(d,&qc,qs.data());o<<"Queue families: "<<qc<<"\\n";for(uint32_t q=0;q<qc;q++)o<<" queue["<<q<<"]: "<<queueFlags(qs[q].queueFlags)<<"count="<<qs[q].queueCount<<", timestampValidBits="<<qs[q].timestampValidBits<<"\\n";
 o<<"Format support (optimal tiling):\\n";for(const auto&x:fs){VkFormatProperties fp{};vkGetPhysicalDeviceFormatProperties(d,x.f,&fp);VkFormatFeatureFlags b=fp.optimalTilingFeatures;o<<" "<<x.n<<": sampled="<<!!(b&VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT)<<", colorAttachment="<<!!(b&VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT)<<", depthStencil="<<!!(b&VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)<<", blitSrc="<<!!(b&VK_FORMAT_FEATURE_BLIT_SRC_BIT)<<", blitDst="<<!!(b&VK_FORMAT_FEATURE_BLIT_DST_BIT)<<"\\n";}
 const char*w[]={VK_KHR_SWAPCHAIN_EXTENSION_NAME,VK_KHR_TIMELINE_SEMAPHORE_EXTENSION_NAME,VK_KHR_BUFFER_DEVICE_ADDRESS_EXTENSION_NAME,VK_KHR_SYNCHRONIZATION_2_EXTENSION_NAME,VK_KHR_DYNAMIC_RENDERING_EXTENSION_NAME,VK_EXT_DESCRIPTOR_INDEXING_EXTENSION_NAME,VK_EXT_ROBUSTNESS_2_EXTENSION_NAME,VK_KHR_SHADER_FLOAT_CONTROLS_EXTENSION_NAME,VK_KHR_16BIT_STORAGE_EXTENSION_NAME};o<<"Selected extensions:\\n";for(const char*n:w)if(hasExt(ex,n))o<<" + "<<n<<"\\n";
 }
 o<<"\\nPresentation status: NOT TESTED (requires an Android native window surface).\\nMemory budget status: NOT QUERIED (requires enabling VK_EXT_memory_budget on a logical device).\\n";vkDestroyInstance(instance,nullptr);return env->NewStringUTF(o.str().c_str());
}