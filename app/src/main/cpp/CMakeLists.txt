cmake_minimum_required(VERSION 3.22.1)
project(vaanisetu_tinyasr)

# libtinyasr.a CI mein banti hai (Rust, aarch64-linux-android) aur
# prebuilt/arm64-v8a/ mein rakhi jaati hai — repo mein commit nahi hoti.
add_library(tinyasr_static STATIC IMPORTED)
set_target_properties(tinyasr_static PROPERTIES
    IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}/libtinyasr.a)

add_library(vaanisetu_tinyasr SHARED tinyasr_jni.cpp)
target_include_directories(vaanisetu_tinyasr PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(vaanisetu_tinyasr tinyasr_static log dl m)
