cmake_minimum_required(VERSION 3.22.1)
project(forgellm_jni LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Optimization flags for arm64-v8a mobile CPUs (dotprod/fp16 when available via GGML)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    add_compile_options(-O3 -DNDEBUG -fvisibility=hidden -fvisibility-inlines-hidden)
    # 16KB page-size alignment for Android 15+ compatibility
    add_link_options(-Wl,-z,max-page-size=16384)
endif()

set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp")

if(NOT EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    message(FATAL_ERROR
        "llama.cpp source not found at ${LLAMA_CPP_DIR}. "
        "Clone https://github.com/ggml-org/llama.cpp.git into app/src/main/cpp/llama.cpp "
        "or build via .github/workflows/build-apk.yml.")
endif()

# Enforce mobile-friendly llama.cpp build options
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

# Hybrid CPU + Vulkan GPU offloading
# Android NDK sysroot omits vulkan/vulkan.hpp (Vulkan-Hpp C++ bindings).
# Accept an isolated Vulkan headers directory via ANDROID_VK_HEADERS_DIR or Vulkan_INCLUDE_DIR
# (never add /usr/include directly when cross-compiling for Android).
set(FORGELLM_VK_HEADERS_DIR "")
if(DEFINED ANDROID_VK_HEADERS_DIR AND EXISTS "${ANDROID_VK_HEADERS_DIR}/vulkan/vulkan.hpp")
    set(FORGELLM_VK_HEADERS_DIR "${ANDROID_VK_HEADERS_DIR}")
elseif(DEFINED Vulkan_INCLUDE_DIR AND EXISTS "${Vulkan_INCLUDE_DIR}/vulkan/vulkan.hpp")
    set(FORGELLM_VK_HEADERS_DIR "${Vulkan_INCLUDE_DIR}")
endif()

find_package(Vulkan QUIET)
set(FORGELLM_ENABLE_VULKAN OFF)
if(Vulkan_FOUND AND GGML_VULKAN)
    if(ANDROID AND FORGELLM_VK_HEADERS_DIR STREQUAL "")
        message(WARNING
            "ForgeLLM: Android NDK sysroot is missing vulkan/vulkan.hpp and no isolated "
            "ANDROID_VK_HEADERS_DIR was provided. Falling back to CPU-only ARM64 backend.")
        set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
    else()
        if(NOT FORGELLM_VK_HEADERS_DIR STREQUAL "")
            message(STATUS "ForgeLLM: Using isolated Vulkan-Hpp headers from ${FORGELLM_VK_HEADERS_DIR}")
            include_directories(SYSTEM "${FORGELLM_VK_HEADERS_DIR}")
        endif()
        message(STATUS "ForgeLLM: Enabling Vulkan GPU offload backend")
        set(GGML_VULKAN ON CACHE BOOL "" FORCE)
        set(FORGELLM_ENABLE_VULKAN ON)
    endif()
else()
    message(STATUS "ForgeLLM: Vulkan backend disabled or SDK not found, building CPU-only ARM64 backend")
    set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
endif()

add_subdirectory("${LLAMA_CPP_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/llama-build" EXCLUDE_FROM_ALL)

if(FORGELLM_ENABLE_VULKAN AND NOT FORGELLM_VK_HEADERS_DIR STREQUAL "" AND TARGET ggml-vulkan)
    target_include_directories(ggml-vulkan SYSTEM PRIVATE "${FORGELLM_VK_HEADERS_DIR}")
endif()

add_library(forgellm_jni SHARED
    llama-jni.cpp
)

target_include_directories(forgellm_jni PRIVATE
    "${LLAMA_CPP_DIR}/include"
    "${LLAMA_CPP_DIR}/ggml/include"
    "${LLAMA_CPP_DIR}/common"
)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

target_link_libraries(forgellm_jni PRIVATE
    llama
    common
    ${LOG_LIB}
    ${ANDROID_LIB}
)

if(FORGELLM_ENABLE_VULKAN)
    target_link_libraries(forgellm_jni PRIVATE Vulkan::Vulkan)
    target_compile_definitions(forgellm_jni PRIVATE FORGELLM_HAS_VULKAN=1)
endif()
