/* Pengganti keluaran ./configure untuk LAME 3.100 di Android (arm64-v8a, x86_64) dan host Linux 64-bit.
 * Tanpa NASM, SSE intrinsik, dan dekoder mpglib. */
#ifndef VOCA_LAME_CONFIG_H
#define VOCA_LAME_CONFIG_H

#define STDC_HEADERS 1
#define HAVE_ERRNO_H 1
#define HAVE_FCNTL_H 1
#define HAVE_INTTYPES_H 1
#define HAVE_STDINT_H 1
#define HAVE_MEMCPY 1
#define HAVE_STRCHR 1

#define PACKAGE "lame"
#define VERSION "3.100"

typedef float ieee754_float32_t;
typedef double ieee754_float64_t;

#endif
