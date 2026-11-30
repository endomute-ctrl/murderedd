cmake_minimum_required(VERSION 3.22.1)
project("murdered")

set(CMAKE_CXX_STANDARD 17)

# Dobby: собираем статически и без лишнего
set(DOBBY_GENERATE_SHARED OFF CACHE BOOL "" FORCE)
set(DOBBY_DEBUG OFF CACHE BOOL "" FORCE)

include(FetchContent)
FetchContent_Declare(
    dobby
    GIT_REPOSITORY https://github.com/jmpews/Dobby.git
    GIT_TAG master
)
FetchContent_MakeAvailable(dobby)

add_library(murdered SHARED native-lib.cpp)

find_library(log-lib log)
target_link_libraries(murdered ${log-lib} android dobby)