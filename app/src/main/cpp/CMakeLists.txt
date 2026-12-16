cmake_minimum_required(VERSION 3.22.1)
project(gitcore C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

add_library(gitcore SHARED
        src/gc_util.c
        src/sha1.c
        src/gc_object.c
        src/gc_index.c
        src/gc_refs.c
        src/gc_diff.c
        src/gc_pack.c
        src/gc_protocol.c
        src/gc_transport.c
        src/gc_repo.c
        src/jni_bridge.c)

target_include_directories(gitcore PRIVATE include)

find_library(log-lib log)
find_library(z-lib z)

target_link_libraries(gitcore
        ${log-lib}
        ${z-lib})

target_compile_options(gitcore PRIVATE -fvisibility=hidden)