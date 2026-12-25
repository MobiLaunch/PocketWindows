cmake_minimum_required(VERSION 3.22.1)
project(pocketwindows_vulkan LANGUAGES CXX)

add_library(pocketwindows_vulkan SHARED vulkan_probe.cpp)
target_compile_features(pocketwindows_vulkan PRIVATE cxx_std_17)
find_library(vulkan-lib vulkan)
target_link_libraries(pocketwindows_vulkan ${vulkan-lib})
