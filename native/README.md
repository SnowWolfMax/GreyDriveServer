# greydrive-native

Optional native acceleration for GreyDrive, loaded by `com.greydrive.nativebridge.NativeLibrary`.

## What is accelerated

| Function | Java fallback | Notes |
|---|---|---|
| `thumbnail(src, dst, edge)` | Thumbnailator / ImageIO | Decodes, resizes and JPEG-encodes in Rust |
| `mergeChunks(dir, count, target)` | 流式复制 + `MessageDigest` | 按序合并 `0.part…` 并返回 SHA-256，固定 1 MB 缓冲 |

The functions take file paths (never large byte arrays), so nothing is copied across JNI.
Any error or panic returns `null`/`false`; Java then falls back to its own implementation.

Measured on Linux x86_64, 4000x3000 JPEG -> 320 px preview:

| | time |
|---|---|
| Thumbnailator (Java) | ~267 ms |
| Rust (image + Lanczos3) | ~70 ms |

SHA-256 alone was benchmarked and intentionally **not** exposed as a separate call: Java 21
already uses SHA-NI intrinsics. The merge path instead hashes with `ring` (also SHA-NI), so
合并和哈希在同一次遍历里完成，不需要再把文件读一遍。

## Build

```bash
./native/build.sh
```

This produces:

```
src/main/resources/native/linux-x86_64/libgreydrive_native.so
src/main/resources/native/windows-x86_64/greydrive_native.dll
```

Then package the server as usual (`mvn package`). The libraries are loaded from the jar at
startup and extracted to a temp directory keyed by content hash.

## Disable / troubleshooting

```
-Dgreydrive.native.mode=off
```

or set `GREYDRIVE_NATIVE_MODE=off`. The startup log prints either
`Native acceleration enabled: ...` or `Native acceleration not available (...)`.
