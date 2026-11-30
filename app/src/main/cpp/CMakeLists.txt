cmake_minimum_required(VERSION 3.22.1)
project("murdered")

set(CMAKE_CXX_STANDARD 17)

add_library(murdered SHARED native-lib.cpp)

find_library(log-lib log)
target_link_libraries(murdered ${log-lib} android)