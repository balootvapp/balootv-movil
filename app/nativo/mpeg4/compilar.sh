#!/bin/bash
# Compila libmpeg4JNI.so (el decodificador de vídeo MPEG-4 Parte 2 de la app) en app/src/main/jniLibs/.
#
#   bash app/nativo/mpeg4/compilar.sh <fuente de FFmpeg 7.1.1> <carpeta de trabajo vacía>
#
# La fuente es la de https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz, descomprimida. Hace falta Docker (FFmpeg se
# configura en un contenedor Debian con clang) y el NDK 27.1.12297006 de Android (enlaza el .so final). La .so
# resultante se guarda en Git: Gradle no compila nada nativo. FFmpeg va con licencia LGPL-2.1 o posterior.
set -e
export MSYS_NO_PATHCONV=1
FUENTE=$(cd "$1" && (pwd -W 2>/dev/null || pwd))
TRABAJO=$2
AQUI=$(cd "$(dirname "$0")" && pwd)
# La raíz del repositorio, tres carpetas por encima de esta.
REPO=$(cd "$(dirname "$(dirname "$(dirname "$AQUI")")")" && (pwd -W 2>/dev/null || pwd))
SDK=${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}
NDK=$SDK/ndk/27.1.12297006/toolchains/llvm/prebuilt/windows-x86_64
[ -d "$NDK" ] || NDK=$SDK/ndk/27.1.12297006/toolchains/llvm/prebuilt/linux-x86_64

mkdir -p "$TRABAJO/sysroot/usr/lib" "$TRABAJO/ffmpeg"
TRABAJO=$(cd "$TRABAJO" && (pwd -W 2>/dev/null || pwd))
# Docker Desktop no ve dentro de la carpeta del SDK: el sysroot (cabeceras y bibliotecas de Android) va copiado.
cp -r "$NDK/sysroot/usr/include" "$TRABAJO/sysroot/usr/"
cp -r "$NDK/sysroot/usr/lib/aarch64-linux-android" "$NDK/sysroot/usr/lib/arm-linux-androideabi" "$TRABAJO/sysroot/usr/lib/"
AQUI_D=$(cd "$AQUI" && (pwd -W 2>/dev/null || pwd))
docker run --rm -v "$FUENTE:/src:ro" -v "$TRABAJO/sysroot:/sysroot:ro" -v "$TRABAJO/ffmpeg:/out" \
  -v "$AQUI_D:/h:ro" debian:trixie-slim bash /h/ffmpeg-contenedor.sh

for ABI in arm64-v8a armeabi-v7a; do
  case $ABI in
    arm64-v8a) TARGET=aarch64-linux-android26; EXTRA="" ;;
    armeabi-v7a) TARGET=armv7a-linux-androideabi26; EXTRA="-mfpu=neon -mfloat-abi=softfp -mthumb" ;;
  esac
  FF=$TRABAJO/ffmpeg/$ABI
  SALIDA=$REPO/app/src/main/jniLibs/$ABI
  mkdir -p "$SALIDA"
  "$NDK/bin/clang" --target=$TARGET $EXTRA -shared -fPIC -O2 -Wall -I"$FF/include" "$AQUI_D/mpeg4_jni.c" \
    "$FF/lib/libavcodec.a" "$FF/lib/libavutil.a" -landroid -lm \
    -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384 -Wl,--build-id=none \
    -o "$SALIDA/libmpeg4JNI.so"
  "$NDK/bin/llvm-strip" --strip-unneeded "$SALIDA/libmpeg4JNI.so"
  ls -la "$SALIDA/libmpeg4JNI.so"
done
