cmake_minimum_required(VERSION 3.20)
cmake_policy(SET CMP0091 NEW)

project(honmani_win32 LANGUAGES CXX)

if(NOT WIN32)
    message(FATAL_ERROR "honmani_win32 is a Windows-only native JNI library.")
endif()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Statically link the MSVC runtime (/MT in Release) so end users do not need a
# separate Visual C++ Redistributable and to match WebView2LoaderStatic.lib.
set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")

find_package(JNI REQUIRED)

set(WEBVIEW2_INCLUDE_DIR "" CACHE PATH "Directory containing WebView2.h (from Microsoft.Web.WebView2 NuGet package)")
set(WEBVIEW2_LIB_DIR "" CACHE PATH "Directory containing WebView2LoaderStatic.lib for x64 (from Microsoft.Web.WebView2 NuGet package)")

if(NOT WEBVIEW2_INCLUDE_DIR OR NOT EXISTS "${WEBVIEW2_INCLUDE_DIR}/WebView2.h")
    message(FATAL_ERROR
        "WEBVIEW2_INCLUDE_DIR must point to the directory containing WebView2.h.\n"
        "Pass -DWEBVIEW2_INCLUDE_DIR=<nuget>/build/native/include")
endif()

if(NOT WEBVIEW2_LIB_DIR OR NOT EXISTS "${WEBVIEW2_LIB_DIR}/WebView2LoaderStatic.lib")
    message(FATAL_ERROR
        "WEBVIEW2_LIB_DIR must point to the x64 directory containing WebView2LoaderStatic.lib.\n"
        "Pass -DWEBVIEW2_LIB_DIR=<nuget>/build/native/x64")
endif()

add_library(honmani_win32 SHARED
    honmani_win32.cpp
)

set_target_properties(honmani_win32 PROPERTIES
    PREFIX ""
    OUTPUT_NAME "honmani_win32"
)

target_include_directories(honmani_win32 PRIVATE
    ${JNI_INCLUDE_DIRS}
    "${WEBVIEW2_INCLUDE_DIR}"
)

target_compile_definitions(honmani_win32 PRIVATE
    UNICODE
    _UNICODE
    NOMINMAX
    _WIN32_WINNT=0x0A00
)

if(MSVC)
    target_compile_options(honmani_win32 PRIVATE
        /W4
        /permissive-
        /EHsc
        /utf-8
    )
endif()

target_link_libraries(honmani_win32 PRIVATE
    "${WEBVIEW2_LIB_DIR}/WebView2LoaderStatic.lib"
    ole32
    oleaut32
    sapi
    mfplat
    mf
    mfuuid
    shlwapi
    user32
    gdi32
    winmm
    propsys
    version
)
