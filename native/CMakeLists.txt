cmake_minimum_required(VERSION 3.22)
project(droidjump_rdp LANGUAGES C)
if(NOT ANDROID OR NOT DEFINED FREERDP_PREFIX)
  message(FATAL_ERROR "Use scripts/build-native.sh with Android NDK")
endif()
add_library(droidjump_rdp SHARED bridge.c)
option(DROIDJUMP_LAB "Experimental headless network engine" OFF)
if(DROIDJUMP_LAB)
  target_sources(droidjump_rdp PRIVATE session.c)
endif()
target_compile_features(droidjump_rdp PRIVATE c_std_11)
target_include_directories(droidjump_rdp SYSTEM PRIVATE
  "${FREERDP_PREFIX}/include/freerdp3" "${FREERDP_PREFIX}/include/winpr3")
target_link_libraries(droidjump_rdp PRIVATE
  "${FREERDP_PREFIX}/lib/libfreerdp3.so"
  "${FREERDP_PREFIX}/lib/libwinpr3.so" log)
target_compile_options(droidjump_rdp PRIVATE -Wall -Wextra -Werror)
target_link_options(droidjump_rdp PRIVATE -Wl,--no-undefined)
