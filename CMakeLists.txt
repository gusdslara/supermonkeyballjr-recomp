cmake_minimum_required(VERSION 3.16)
project(smbjr VERSION 1.0.8 LANGUAGES C)
if(WIN32)
	enable_language(RC)
endif()

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# ---------------------------------------------------------------- SDL3
set(SDL_SHARED OFF CACHE BOOL "" FORCE)
set(SDL_STATIC ON CACHE BOOL "" FORCE)
set(SDL_TEST_LIBRARY OFF CACHE BOOL "" FORCE)
set(SDL_TESTS OFF CACHE BOOL "" FORCE)
set(SDL_EXAMPLES OFF CACHE BOOL "" FORCE)
if(ANDROID)
	# SDLActivity loads libSDL3.so + libmain.so
	set(SDL_SHARED ON CACHE BOOL "" FORCE)
	set(SDL_STATIC OFF CACHE BOOL "" FORCE)
endif()
add_subdirectory(externals/SDL EXCLUDE_FROM_ALL)

# ---------------------------------------------------------------- engine
# SMBJR_ENGINE_LIBS: folder with librecomp_gba.so and libtcc.so for this target, made by
# externals/gba-recomp/AndroidPort/scripts/engine.py (the Android build does it by itself). With it
# the game is recompiled to native code on the device and mGBA is not part of the build at all.
set(SMBJR_ENGINE_LIBS "" CACHE PATH "Recompiler libraries for this target (empty = libmgba)")
set(SMBJR_ENGINE_DIR ${CMAKE_CURRENT_SOURCE_DIR}/externals/gba-recomp/AndroidPort CACHE PATH "Recompiler sources")
if(ANDROID AND SMBJR_ENGINE_ROOT)
	set(SMBJR_ENGINE_LIBS ${SMBJR_ENGINE_ROOT}/${ANDROID_ABI})
endif()
if(ANDROID AND NOT SMBJR_ENGINE_LIBS)
	message(FATAL_ERROR "Android builds run on the recompiler: set SMBJR_ENGINE_LIBS")
endif()

if(NOT SMBJR_ENGINE_LIBS)
# ---------------------------------------------------------------- mGBA (libmgba only)
set(M_CORE_GBA ON CACHE BOOL "" FORCE)
set(M_CORE_GB OFF CACHE BOOL "" FORCE)
set(ENABLE_SCRIPTING OFF CACHE BOOL "" FORCE)
set(ENABLE_DEBUGGERS OFF CACHE BOOL "" FORCE)
set(ENABLE_GDB_STUB OFF CACHE BOOL "" FORCE)
set(USE_ZLIB OFF CACHE BOOL "" FORCE)
set(USE_PNG OFF CACHE BOOL "" FORCE)
set(USE_LIBZIP OFF CACHE BOOL "" FORCE)
set(USE_MINIZIP OFF CACHE BOOL "" FORCE)
set(USE_LZMA OFF CACHE BOOL "" FORCE)
set(USE_ELF OFF CACHE BOOL "" FORCE)
set(USE_SQLITE3 OFF CACHE BOOL "" FORCE)
set(USE_LUA OFF CACHE BOOL "" FORCE)
set(USE_JSON_C OFF CACHE BOOL "" FORCE)
set(USE_FFMPEG OFF CACHE BOOL "" FORCE)
set(USE_EDITLINE OFF CACHE BOOL "" FORCE)
set(USE_DISCORD_RPC OFF CACHE BOOL "" FORCE)
set(USE_EPOXY OFF CACHE BOOL "" FORCE)
set(BUILD_GL OFF CACHE BOOL "" FORCE)
set(BUILD_GLES2 OFF CACHE BOOL "" FORCE)
set(BUILD_GLES3 OFF CACHE BOOL "" FORCE)
set(LIBMGBA_ONLY ON CACHE BOOL "" FORCE)
if(EMSCRIPTEN)
	# Single-threaded build (works on any static host, no COOP/COEP headers); _GNU_SOURCE exposes PATH_MAX.
	add_compile_definitions(_GNU_SOURCE DISABLE_THREADING)
	# mGBA forces USE_PTHREADS on every UNIX target; patches/ turns that off for Emscripten.
	set(MGBA_PATCH ${CMAKE_CURRENT_SOURCE_DIR}/patches/mgba-emscripten-no-pthreads.patch)
	execute_process(COMMAND git apply --ignore-whitespace --reverse --check ${MGBA_PATCH}
		WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba RESULT_VARIABLE MGBA_PATCHED OUTPUT_QUIET ERROR_QUIET)
	if(NOT MGBA_PATCHED EQUAL 0)
		execute_process(COMMAND git apply --ignore-whitespace ${MGBA_PATCH}
			WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba RESULT_VARIABLE MGBA_APPLY)
		if(NOT MGBA_APPLY EQUAL 0)
			message(FATAL_ERROR "Could not apply ${MGBA_PATCH}")
		endif()
	endif()
endif()
# mGBA 0.10.5 asks for an old cmake_minimum_required that CMake 4 rejects.
if(NOT DEFINED CMAKE_POLICY_VERSION_MINIMUM)
	set(CMAKE_POLICY_VERSION_MINIMUM 3.5)
endif()
add_subdirectory(externals/mgba EXCLUDE_FROM_ALL)
endif()

# ---------------------------------------------------------------- game shell
set(SMB_SRC
	src/main.c
	src/input.c
	src/view.c
	src/hud.c
	src/sprites.c
)
if(SMBJR_ENGINE_LIBS)
	list(APPEND SMB_SRC src/emu_recomp.c)
	set(SEEDS ${CMAKE_CURRENT_SOURCE_DIR}/tools/recomp/engine-seeds.txt)
	set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS ${SEEDS})
	file(STRINGS ${SEEDS} SEED_LINES REGEX "^[TA] ")
	list(TRANSFORM SEED_LINES REPLACE "^T (.*)$" "0x\\1|1,")
	list(TRANSFORM SEED_LINES REPLACE "^A (.*)$" "0x\\1,")
	list(JOIN SEED_LINES "\n" SEED_LINES)
	file(CONFIGURE OUTPUT engine/engine_seeds.h CONTENT "static const uint32_t kEngineSeeds[] = {\n@SEED_LINES@\n};\n" @ONLY)
else()
	list(APPEND SMB_SRC src/emu.c src/recomp/recomp.c)
endif()

# ---------------------------------------------------------------- static recompilation (phase 2)
# Point SMBJR_ROM at your own ROM to translate the game's code to C at build time. The generated
# code comes from the game, so it lives only in the build folder and is never committed.
set(SMBJR_ROM "" CACHE FILEPATH "Super Monkey Ball Jr. (USA) ROM to recompile (empty = interpreter only)")
if(SMBJR_ROM)
	find_package(Python3 REQUIRED COMPONENTS Interpreter)
	set(RC_GEN ${CMAKE_CURRENT_BINARY_DIR}/recomp)
	set(RC_SRC ${RC_GEN}/rc_table.c)
	foreach(i RANGE 0 31)
		if(i LESS 10)
			list(APPEND RC_SRC ${RC_GEN}/rc_0${i}.c)
		else()
			list(APPEND RC_SRC ${RC_GEN}/rc_${i}.c)
		endif()
	endforeach()
	set(RC_TOOL ${CMAKE_CURRENT_SOURCE_DIR}/tools/recomp)
	add_custom_command(OUTPUT ${RC_SRC} ${RC_GEN}/ops_thumb.h ${RC_GEN}/ops_arm.h
		COMMAND ${Python3_EXECUTABLE} ${RC_TOOL}/recomp.py --rom ${SMBJR_ROM}
			--mgba ${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba --entries ${RC_TOOL}/entries.txt --ramcode ${RC_TOOL}/ramcode.txt --out ${RC_GEN}
		DEPENDS ${RC_TOOL}/recomp.py ${RC_TOOL}/gbarom.py ${RC_TOOL}/opnames.py ${RC_TOOL}/entries.txt
			${RC_TOOL}/ramcode.txt ${SMBJR_ROM}
			${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba/src/arm/isa-thumb.c
			${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba/src/arm/isa-arm.c
			${CMAKE_CURRENT_SOURCE_DIR}/externals/mgba/src/gba/hle-bios.c
		COMMENT "Recompiling Super Monkey Ball Jr. to C"
		VERBATIM)
	add_library(smbjr_recomp STATIC ${RC_SRC})
	target_include_directories(smbjr_recomp PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/src/recomp ${RC_GEN})
	target_link_libraries(smbjr_recomp PRIVATE mgba)
	if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
		# Generated code is always optimized: it is the game itself.
		target_compile_options(smbjr_recomp PRIVATE -O2 -w)
	endif()
	option(SMBJR_RECOMP_STATS "Count instructions and slow memory paths (profiling)" OFF)
	if(SMBJR_RECOMP_STATS)
		target_compile_definitions(smbjr_recomp PRIVATE RC_STATS)
	endif()
	set_target_properties(smbjr_recomp PROPERTIES POSITION_INDEPENDENT_CODE ON)
endif()

if(ANDROID)
	add_library(main SHARED ${SMB_SRC})
	set(SMB_TARGET main)
	target_link_libraries(main PRIVATE android log)
else()
	if(MINGW)
		# .exe icon. windres splits include paths at spaces, so compile the .rc without the target's include dirs.
		add_custom_command(OUTPUT ${CMAKE_CURRENT_BINARY_DIR}/smbjr_rc.obj
			COMMAND ${CMAKE_RC_COMPILER} -O coff -i smbjr.rc -o ${CMAKE_CURRENT_BINARY_DIR}/smbjr_rc.obj
			WORKING_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/res
			DEPENDS res/smbjr.rc res/icon.ico)
		list(APPEND SMB_SRC ${CMAKE_CURRENT_BINARY_DIR}/smbjr_rc.obj)
	elseif(WIN32)
		list(APPEND SMB_SRC res/smbjr.rc)  # .exe icon
	endif()
	add_executable(smbjr ${SMB_SRC})
	set(SMB_TARGET smbjr)
	if(EMSCRIPTEN)
		set_target_properties(smbjr PROPERTIES SUFFIX ".html")
		# Relative: emcc cannot parse an @file path that contains spaces.
		file(RELATIVE_PATH EMCC_LIB_FUNCS ${CMAKE_CURRENT_BINARY_DIR} ${CMAKE_CURRENT_SOURCE_DIR}/web/emcc_lib_funcs.json)
		target_link_options(smbjr PRIVATE
			"SHELL:-s ALLOW_MEMORY_GROWTH=1"
			"SHELL:-s FORCE_FILESYSTEM=1"
			"SHELL:-s EXPORTED_RUNTIME_METHODS=['FS','IDBFS','ENV','ccall','addRunDependency','removeRunDependency']"
			"SHELL:-lidbfs.js"
			# SDL's software framebuffer (?sw=1) needs Emscripten's $Browser; a file avoids '$' escaping.
			"SHELL:-s DEFAULT_LIBRARY_FUNCS_TO_INCLUDE=@${EMCC_LIB_FUNCS}"
			"--shell-file=${CMAKE_CURRENT_SOURCE_DIR}/web/shell.html")
		# Favicon / home-screen icons next to smbjr.html (generated by android/make_icons.py).
		foreach(icon favicon.ico icon-192.png icon-512.png apple-touch-icon.png)
			add_custom_command(TARGET smbjr POST_BUILD COMMAND ${CMAKE_COMMAND} -E copy_if_different
				${CMAKE_CURRENT_SOURCE_DIR}/web/${icon} $<TARGET_FILE_DIR:smbjr>/${icon})
		endforeach()
	endif()
	if(APPLE)
		# macOS .app / iOS .app bundle (the iOS one is packed as an unsigned .ipa by CI).
		set_target_properties(smbjr PROPERTIES
			MACOSX_BUNDLE TRUE
			OUTPUT_NAME "SuperRecompBallJr"
			MACOSX_BUNDLE_GUI_IDENTIFIER "io.github.gusdslara.smbjr"
			MACOSX_BUNDLE_SHORT_VERSION_STRING "${PROJECT_VERSION}"
			MACOSX_BUNDLE_BUNDLE_VERSION "${PROJECT_VERSION}"
			XCODE_ATTRIBUTE_PRODUCT_BUNDLE_IDENTIFIER "io.github.gusdslara.smbjr")
		if(IOS)
			file(GLOB IOS_ICONS ${CMAKE_CURRENT_SOURCE_DIR}/res/ios/Icon-*.png)
			list(FILTER IOS_ICONS EXCLUDE REGEX "Icon-1024")
			# New-version notice (apps-hub/ios/GLUpdateNotice.m); registers itself, no call needed.
			enable_language(OBJC)
			target_sources(smbjr PRIVATE ${IOS_ICONS} src/ios/GLUpdateNotice.m)
			set_source_files_properties(src/ios/GLUpdateNotice.m PROPERTIES COMPILE_OPTIONS -fobjc-arc)
			target_link_libraries(smbjr PRIVATE "-framework UIKit" "-framework Foundation")
			set_target_properties(smbjr PROPERTIES
				MACOSX_BUNDLE_INFO_PLIST ${CMAKE_CURRENT_SOURCE_DIR}/res/apple/Info-iOS.plist.in
				RESOURCE "${IOS_ICONS}"
				XCODE_ATTRIBUTE_TARGETED_DEVICE_FAMILY "1,2"
				XCODE_ATTRIBUTE_COMBINE_HIDPI_IMAGES "NO"
				XCODE_ATTRIBUTE_IPHONEOS_DEPLOYMENT_TARGET "14.0")
		else()
			target_sources(smbjr PRIVATE res/smbjr.icns)
			set_target_properties(smbjr PROPERTIES
				MACOSX_BUNDLE_INFO_PLIST ${CMAKE_CURRENT_SOURCE_DIR}/res/apple/Info-macOS.plist.in
				RESOURCE res/smbjr.icns)
		endif()
	endif()
endif()

target_link_libraries(${SMB_TARGET} PRIVATE SDL3::SDL3)
if(SMBJR_ENGINE_LIBS)
	if(SMBJR_ROM)
		message(FATAL_ERROR "SMBJR_ROM belongs to the libmgba build; see build-with-rom.sh")
	endif()
	target_compile_definitions(${SMB_TARGET} PRIVATE SMBJR_ENGINE)
	target_include_directories(${SMB_TARGET} PRIVATE src ${SMBJR_ENGINE_DIR}/crates/recomp-capi/include ${CMAKE_CURRENT_BINARY_DIR}/engine)
	target_link_libraries(${SMB_TARGET} PRIVATE ${SMBJR_ENGINE_LIBS}/librecomp_gba.so)
else()
	target_link_libraries(${SMB_TARGET} PRIVATE mgba)
endif()
if(SMBJR_ROM)
	target_link_libraries(${SMB_TARGET} PRIVATE smbjr_recomp)
	target_compile_definitions(${SMB_TARGET} PRIVATE SMBJR_RECOMP)
	if(SMBJR_RECOMP_STATS)
		target_compile_definitions(${SMB_TARGET} PRIVATE RC_STATS)
	endif()
endif()
if(MINGW)
	target_link_options(${SMB_TARGET} PRIVATE -static -static-libgcc)
endif()
if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang")
	target_compile_options(${SMB_TARGET} PRIVATE -Wall -Wno-unused-parameter)
endif()
