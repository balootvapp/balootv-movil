/*
 * BalooTV en el móvil: decodificador de vídeo MPEG-4 Parte 2 (DivX, Xvid) con libavcodec de FFmpeg.
 *
 * Muchos móviles solo traen el decodificador de Android para MPEG-4, que no admite el perfil avanzado (fotogramas B,
 * el «packed bitstream» de DivX 5): esos vídeos fallan nada más empezar. Este decodifica por software y deja cada
 * imagen en YUV 4:2:0 para Media3 (`DecodificadorMpeg4.kt`), que la pinta aquí mismo en la superficie del vídeo.
 *
 * La forma de pintar en la ventana (YV12 con el paso de croma alineado a 16) sigue a la de la extensión VP9 de
 * Media3 (vpx_jni.cc, Apache-2.0). Se compila con `compilar.sh`; FFmpeg va enlazado estático (LGPL-2.1 o posterior).
 */
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include <android/native_window.h>
#include <android/native_window_jni.h>

#include <libavcodec/avcodec.h>
#include <libavutil/error.h>

#define FUNC(TIPO, NOMBRE) JNIEXPORT TIPO JNICALL Java_app_balootv_movil_reproductor_DecodificadorMpeg4_##NOMBRE

/* Tras tantos paquetes seguidos que no se pueden leer, se da el vídeo por roto. */
#define MAX_ROTOS 50

static const int FORMATO_YV12 = 0x32315659;

/*
 * Lo justo de la estructura ANativeWindow de Android (system/window.h, la misma desde Android 2.3) para llamar a su
 * «perform». El NDK no publica cómo desconectar la ventana, y pintar con ANativeWindow_lock la deja conectada «para
 * la CPU» hasta que la superficie se destruye: si después el mismo reproductor pone un vídeo H.264 o HEVC en esa
 * superficie, el decodificador del móvil no puede conectarse a ella («already connected») y el vídeo no arranca.
 */
typedef struct {
    int magic;
    int version;
    void *reservado[4];
    void (*incRef)(void *);
    void (*decRef)(void *);
    const uint32_t flags;
    const int minSwapInterval;
    const int maxSwapInterval;
    const float xdpi;
    const float ydpi;
    intptr_t oem[4];
    int (*setSwapInterval)(void *, int);
    int (*dequeueBuffer_DEPRECATED)(void *, void **);
    int (*lockBuffer_DEPRECATED)(void *, void *);
    int (*queueBuffer_DEPRECATED)(void *, void *);
    int (*query)(const void *, int, int *);
    int (*perform)(void *, int, ...);
} VentanaPorDentro;

#define MAGIA_VENTANA ((int)(('_' << 24) | ('w' << 16) | ('n' << 8) | 'd'))
#define VENTANA_DESCONECTAR 14 /* NATIVE_WINDOW_API_DISCONNECT */
#define VENTANA_API_CPU 2      /* NATIVE_WINDOW_API_CPU */

/* Suelta la ventana, desconectada antes para que otro decodificador pueda pintar en ella. */
static void soltar(ANativeWindow *ventana, int conectada) {
    if (!ventana) return;
    VentanaPorDentro *v = (VentanaPorDentro *)ventana;
    if (conectada && v->magic == MAGIA_VENTANA && v->perform) v->perform(v, VENTANA_DESCONECTAR, VENTANA_API_CPU);
    ANativeWindow_release(ventana);
}

typedef struct {
    AVCodecContext *codec;
    AVPacket *paquete;
    AVFrame *imagen;
    int rotos;
    /* La ventana se toca solo desde el hilo que pinta. */
    ANativeWindow *ventana;
    /* Si ya se ha pintado en ella (y por tanto está conectada para la CPU). */
    int conectada;
    int ancho;
    int alto;
} Contexto;

static Contexto *ctx(jlong c) { return (Contexto *)(intptr_t)c; }

static void cerrar(JNIEnv *env, Contexto *x) {
    soltar(x->ventana, x->conectada);
    av_frame_free(&x->imagen);
    av_packet_free(&x->paquete);
    avcodec_free_context(&x->codec);
    free(x);
}

FUNC(jlong, abrirNativo)(JNIEnv *env, jobject yo, jbyteArray extra) {
    const AVCodec *codec = avcodec_find_decoder(AV_CODEC_ID_MPEG4);
    if (!codec) return 0;
    Contexto *x = calloc(1, sizeof(Contexto));
    if (!x) return 0;
    x->codec = avcodec_alloc_context3(codec);
    x->paquete = av_packet_alloc();
    x->imagen = av_frame_alloc();
    if (!x->codec || !x->paquete || !x->imagen) {
        cerrar(env, x);
        return 0;
    }
    if (extra) {
        int n = (*env)->GetArrayLength(env, extra);
        if (n > 0) {
            x->codec->extradata = av_mallocz(n + AV_INPUT_BUFFER_PADDING_SIZE);
            if (x->codec->extradata) {
                (*env)->GetByteArrayRegion(env, extra, 0, n, (jbyte *)x->codec->extradata);
                x->codec->extradata_size = n;
            }
        }
    }
    /* Los tiempos van en microsegundos, como en Media3. */
    x->codec->pkt_timebase = (AVRational){1, 1000000};
    x->codec->thread_count = 1;
    if (avcodec_open2(x->codec, codec, NULL) < 0) {
        cerrar(env, x);
        return 0;
    }
    return (jlong)(intptr_t)x;
}

FUNC(void, cerrarNativo)(JNIEnv *env, jobject yo, jlong c) {
    if (c) cerrar(env, ctx(c));
}

FUNC(void, vaciarNativo)(JNIEnv *env, jobject yo, jlong c) {
    Contexto *x = ctx(c);
    avcodec_flush_buffers(x->codec);
    av_frame_unref(x->imagen);
    x->rotos = 0;
}

/* Entrega un paquete. Devuelve 0 o un error de FFmpeg (negativo) si el vídeo no se puede leer. */
FUNC(jint, decodificarNativo)(JNIEnv *env, jobject yo, jlong c, jobject datos, jint largo, jlong tiempoUs) {
    Contexto *x = ctx(c);
    const uint8_t *origen = (*env)->GetDirectBufferAddress(env, datos);
    if (!origen || largo <= 0) return 0;
    /* av_new_packet deja el relleno a ceros que pide libavcodec al final. */
    int r = av_new_packet(x->paquete, largo);
    if (r < 0) return r;
    memcpy(x->paquete->data, origen, largo);
    x->paquete->dts = tiempoUs;
    x->paquete->pts = AV_NOPTS_VALUE;
    r = avcodec_send_packet(x->codec, x->paquete);
    if (r == AVERROR(EAGAIN)) {
        /* Quedaba una imagen sin recoger: se tira para que entre el paquete. */
        av_frame_unref(x->imagen);
        avcodec_receive_frame(x->codec, x->imagen);
        av_frame_unref(x->imagen);
        r = avcodec_send_packet(x->codec, x->paquete);
    }
    av_packet_unref(x->paquete);
    if (r == AVERROR_INVALIDDATA) {
        /* Un trozo dañado se salta; muchos seguidos son un vídeo roto. */
        return ++x->rotos > MAX_ROTOS ? r : 0;
    }
    if (r < 0) return r;
    x->rotos = 0;
    return 0;
}

/*
 * Recoge la imagen siguiente, si hay. En [info]: [0] 1 si hay imagen, 0 si aún no, -1 si es de un formato que no se
 * sabe pintar; [1] ancho, [2] alto, [3] paso de luma, [4] paso de croma; [5] cuántas imágenes retiene el
 * decodificador (las B). El tiempo de cada imagen lo pone el lado de Kotlin (OrdenTiemposMpeg4): el de FFmpeg con
 * solo dts va un paquete tarde.
 */
FUNC(void, recibirNativo)(JNIEnv *env, jobject yo, jlong c, jintArray info) {
    Contexto *x = ctx(c);
    jint valores[6] = {0, 0, 0, 0, 0, 0};
    av_frame_unref(x->imagen);
    int r = avcodec_receive_frame(x->codec, x->imagen);
    if (r >= 0) {
        AVFrame *f = x->imagen;
        if ((f->format != AV_PIX_FMT_YUV420P && f->format != AV_PIX_FMT_YUVJ420P) || f->linesize[0] <= 0 ||
            f->linesize[1] <= 0 || f->linesize[1] != f->linesize[2]) {
            valores[0] = -1;
        } else {
            valores[0] = 1;
            valores[1] = f->width;
            valores[2] = f->height;
            valores[3] = f->linesize[0];
            valores[4] = f->linesize[1];
        }
    }
    valores[5] = x->codec->has_b_frames;
    (*env)->SetIntArrayRegion(env, info, 0, 6, valores);
}

/* Copia la imagen recogida en [destino], con los pasos que dijo recibirNativo: Y, luego U, luego V. */
FUNC(jint, copiarNativo)(JNIEnv *env, jobject yo, jlong c, jobject destino) {
    Contexto *x = ctx(c);
    AVFrame *f = x->imagen;
    uint8_t *d = (*env)->GetDirectBufferAddress(env, destino);
    if (!d || !f->data[0]) return -1;
    size_t y = (size_t)f->linesize[0] * f->height;
    size_t uv = (size_t)f->linesize[1] * ((f->height + 1) / 2);
    if ((*env)->GetDirectBufferCapacity(env, destino) < (jlong)(y + 2 * uv)) return -1;
    memcpy(d, f->data[0], y);
    memcpy(d + y, f->data[1], uv);
    memcpy(d + y + uv, f->data[2], uv);
    av_frame_unref(f);
    return 0;
}

/* Pinta una imagen YUV 4:2:0 (como la dejó copiarNativo) en la superficie del vídeo. */
FUNC(jint, pintarNativo)(JNIEnv *env, jobject yo, jlong c, jobject superficie, jobject datos, jint ancho, jint alto,
                         jint pasoY, jint pasoUv) {
    Contexto *x = ctx(c);
    const uint8_t *origen = (*env)->GetDirectBufferAddress(env, datos);
    if (!origen) return -1;
    /*
     * La ventana se pide en cada imagen: el SurfaceView reutiliza el mismo objeto Surface de Java cuando su superficie
     * se destruye y se crea otra (al ir a Inicio y volver, al apagar la pantalla), pero la ventana de debajo es otra y
     * en la vieja ya no se puede pintar. Pedirla solo suma una referencia.
     */
    ANativeWindow *ventana = ANativeWindow_fromSurface(env, superficie);
    if (!ventana) return 1;
    if (ventana != x->ventana) {
        soltar(x->ventana, x->conectada);
        x->ventana = ventana;
        x->conectada = 0;
        x->ancho = 0;
        x->alto = 0;
    } else {
        ANativeWindow_release(ventana);
    }
    if (x->ancho != ancho || x->alto != alto) {
        ANativeWindow_setBuffersGeometry(x->ventana, ancho, alto, FORMATO_YV12);
        x->ancho = ancho;
        x->alto = alto;
    }
    ANativeWindow_Buffer b;
    /* Al bloquearla por primera vez se conecta (si falla, desconectar después no hace daño). */
    x->conectada = 1;
    if (ANativeWindow_lock(x->ventana, &b, NULL)) return -1;
    if (!b.bits) {
        ANativeWindow_unlockAndPost(x->ventana);
        return -1;
    }
    uint8_t *destino = b.bits;
    int filas = alto < b.height ? alto : b.height;
    int bytes = ancho < b.stride ? ancho : b.stride;
    for (int i = 0; i < filas; i++) memcpy(destino + (size_t)i * b.stride, origen + (size_t)i * pasoY, bytes);
    /* YV12: tras la luma va V y luego U, con el paso de croma alineado a 16. */
    const int pasoDestinoUv = (b.stride / 2 + 15) & ~15;
    const int altoUvVentana = (b.height + 1) / 2;
    const int filasUv = ((alto + 1) / 2) < altoUvVentana ? (alto + 1) / 2 : altoUvVentana;
    const int bytesUv = ((ancho + 1) / 2) < pasoDestinoUv ? (ancho + 1) / 2 : pasoDestinoUv;
    const uint8_t *u = origen + (size_t)pasoY * alto;
    const uint8_t *v = u + (size_t)pasoUv * ((alto + 1) / 2);
    uint8_t *destinoV = destino + (size_t)b.stride * b.height;
    uint8_t *destinoU = destinoV + (size_t)altoUvVentana * pasoDestinoUv;
    for (int i = 0; i < filasUv; i++) {
        memcpy(destinoU + (size_t)i * pasoDestinoUv, u + (size_t)i * pasoUv, bytesUv);
        memcpy(destinoV + (size_t)i * pasoDestinoUv, v + (size_t)i * pasoUv, bytesUv);
    }
    return ANativeWindow_unlockAndPost(x->ventana);
}
