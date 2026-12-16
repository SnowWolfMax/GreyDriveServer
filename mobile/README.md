# GreyDrive Mobile (skeleton)

Android + iOS client skeleton. Desktop stays **Rust + Slint**; mobile is planned as
**thin native UI over a shared Rust core**.

```
mobile/
  android/   Kotlin + Jetpack Compose (Material 3, dark theme)
  ios/       SwiftUI (dark theme)
```

## Status

Android 已经接入真实 API：

- 登录（`/auth/login`，如果账号启用了 MFA 会提示先绑定）
- 文件/文件夹列表、进入目录、返回上级
- SAF 选择文件 + 分片上传（初始化 → 逐片 PUT → complete）

还没做：

- 下载、预览、MFA 输入、refresh token 自动续期
- 相册自动备份、后台传输
- 共享 Rust core（`greydrive-core` + UniFFI）

iOS 仍是 SwiftUI 骨架，`APIClient.swift` 已包含登录/列表/缩略图 URL 的实现。

> 模拟器访问本机服务用 `http://10.0.2.2:20020`；真机改成电脑局域网 IP。
> 服务端默认强制 MFA，测试时可加 `--greydrive.security.mfa-required=false`，或在桌面端先绑定 TOTP。

## Next steps (recommended)

1. Create `mobile/core` (Rust): auth, HTTP, chunk upload state machine, retry/backoff.
2. Expose it with **UniFFI**; generate Kotlin and Swift bindings.
3. Android: `cargo-ndk` → `arm64-v8a` + `armeabi-v7a` + `x86_64`; iOS: XCFramework.
4. Keep UI thin: Compose / SwiftUI only render state and call the core.

## Android

Open `android/` in Android Studio (or run `gradle wrapper` first), then `./gradlew assembleDebug`.

The skeleton targets SDK 35, min SDK 26, Kotlin 2.0 / Compose BOM 2024.10.

## iOS

In Xcode: create a new **App** target named `GreyDrive`, then add the Swift files in
`ios/GreyDrive/` to the target. Allow local HTTP in `Info.plist` for development:

```xml
<key>NSAppTransportSecurity</key>
<dict>
  <key>NSAllowsLocalNetworking</key>
  <true/>
</dict>
```

## API contract

- `POST /api/v1/auth/login`
- `GET /api/v1/files?folderId=0&page=1&size=50`
- `POST /api/v1/uploads` (init), `PUT /api/v1/uploads/{id}/chunks/{index}`, `POST .../complete`
- `GET /api/v1/files/{id}/thumbnail?size=256`

Always send `Authorization: Bearer <accessToken>`.
