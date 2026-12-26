cmake_minimum_required(VERSION 3.22.1)
project(pocketwindows_vulkan LANGUAGES CXX)

add_library(pocketwindows_vulkan SHARED vulkan_probe.cpp android_process_probe.cpp)
target_compile_features(pocketwindows_vulkan PRIVATE cxx_std_17)
target_compile_definitions(pocketwindows_vulkan PRIVATE VK_USE_PLATFORM_ANDROID_KHR)
find_library(vulkan-lib vulkan)
find_library(android-lib android)
target_link_libraries(pocketwindows_vulkan ${vulkan-lib} ${android-lib})
