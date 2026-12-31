#!/bin/bash
# Dentro de un contenedor Debian (lo lanza compilar.sh): libavcodec y libavutil estáticas de FFmpeg con solo el
# decodificador MPEG-4 Parte 2 (y el de H.263, que lo necesita), para arm64-v8a y armeabi-v7a.
# /src = fuente de FFmpeg (solo lectura), /sysroot = sysroot del NDK, /out = salida.
set -e
command -v clang >/dev/null || { apt-get update -qq >/dev/null && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq clang lld llvm make >/dev/null; }
# Las pruebas de enlace de configure piden libgcc: basta una vacía (lo de verdad lo enlaza el NDK en compilar.sh).
mkdir -p /tmp/falso; [ -f /tmp/falso/libgcc.a ] || llvm-ar rc /tmp/falso/libgcc.a
for ABI in arm64-v8a armeabi-v7a; do
  case $ABI in
    arm64-v8a) ARCH=aarch64; CPU=armv8-a; TARGET=aarch64-linux-android26; EXTRA=""; TRI=aarch64-linux-android ;;
    armeabi-v7a) ARCH=arm; CPU=armv7-a; TARGET=armv7a-linux-androideabi26; EXTRA="-mfpu=neon -mfloat-abi=softfp -mthumb"; TRI=arm-linux-androideabi ;;
  esac
  rm -rf /tmp/b-$ABI; mkdir -p /tmp/b-$ABI; cd /tmp/b-$ABI
  /src/configure \
    --prefix=/out/$ABI --target-os=android --arch=$ARCH --cpu=$CPU --enable-cross-compile \
    --cc=clang --host-cc=clang --ar=llvm-ar --nm=llvm-nm --ranlib=llvm-ranlib --strip=llvm-strip \
    --sysroot=/sysroot \
    --extra-cflags="--target=$TARGET -fPIC -O2 -ffunction-sections -fdata-sections $EXTRA" \
    --extra-ldflags="--target=$TARGET -fuse-ld=lld -B/sysroot/usr/lib/$TRI/26 -L/sysroot/usr/lib/$TRI/26 -L/sysroot/usr/lib/$TRI -L/tmp/falso" \
    --enable-pic --enable-static --disable-shared --disable-programs --disable-doc --disable-everything \
    --disable-avdevice --disable-avformat --disable-swscale --disable-swresample --disable-avfilter \
    --disable-network --disable-iconv --disable-zlib --disable-bzlib --disable-lzma --disable-debug \
    --disable-autodetect --disable-vulkan --disable-mediacodec --disable-jni \
    --enable-decoder=mpeg4 \
    > /out/configure-$ABI.log || { tail -30 ffbuild/config.log; exit 1; }
  make -j8 install > /out/make-$ABI.log 2>&1
done
