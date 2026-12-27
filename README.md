# Axil Player

An Android video player built with a native **Axil** engine (`arm64-v8a` + `x86_64`, zero NDK) and **Kotlin / Jetpack Compose** with a clean Claymorphism UI, all-codec playback via LibVLC, and support for up to **8K HDR 60fps**.

## Features

- **All-Codec & 8K HDR 60fps Playback**
  - Hardware-accelerated zero-copy decoding (`MediaCodec`) with automatic or manual software fallback (`FFmpeg` / `dav1d`).
  - Supports HEVC/H.265 (10-bit Main10), AV1, VP9 Profile 2 HDR, H.264/AVC, MPEG-1/2/4, VC-1, ProRes, AC-3, E-AC-3, DTS, TrueHD, FLAC, Opus, AAC, MP3, and containers including MKV, MP4, WebM, MOV, AVI, FLV, MPEG-TS, OGG, and WMV.
  - Network streaming over HTTP/HTTPS, HLS (`.m3u8`), MPEG-DASH (`.mpd`), RTSP, and RTMP.
  - Android HDR color mode (`COLOR_MODE_HDR`) and automatic 60Hz/120Hz display refresh-rate matching.
- **Native Axil Core (`src/main.axil` -> `libaxil_video_engine.so`)**
  - Compiled directly by `axilc.py` to 16 KB page-aligned ELF64 JNI shared libraries for both `arm64-v8a` and `x86_64` (~16.8 KB per ABI, zero NDK).
  - Handles hot-path math with zero JVM allocations: resolution classification, 60fps/HDR frame budgets, A/V sync decisions, display refresh cadence matching, adaptive cache sizing, aspect-preserving thumbnail dimensions, scrub progress, gesture mapping, seek clamping, 10-band EQ curves, HDR tone-map curves, and magic-byte container sniffing.
- **Player Controls & UI**
  - Clean Claymorphism video library with real thumbnails, local file picker, and stream URL dialog.
  - Full-screen gestures (left swipe brightness, right swipe volume, horizontal scrub, double-tap seek), screen lock, Picture-in-Picture, A-B repeat, playback speed (`0.5x`–`3.0x`), aspect ratios, multi-track audio & subtitles, external `.srt`/`.ass`/`.vtt` loader, audio/subtitle sync delay, and a 10-band equalizer.

## Project Structure

```text
├── axil.toml                                 # Axil Android package manifest
├── src/main.axil                             # Native Axil video engine (19 JNI functions)
├── scripts/
│   ├── build_axil_android.py                 # Compiles arm64-v8a & x86_64 16KB-aligned .so
│   └── verify_axil_engine.py                 # Validates ELF64 alignment, JNI symbols & native logic
├── app/
│   └── src/main/
│       ├── jniLibs/{arm64-v8a,x86_64}/       # Compiled libaxil_video_engine.so
│       └── java/com/axil/vlcplayer/
│           ├── MainActivity.kt               # HDR window, refresh-rate matching, PiP, BackHandler
│           ├── nativebridge/AxilVideoEngine.kt
│           ├── player/VlcPlaybackEngine.kt
│           ├── data/MediaLibraryRepository.kt
│           ├── model/MediaModels.kt
│           └── ui/                           # Claymorphism theme, LibraryScreen, PlayerScreen
└── .github/workflows/
    ├── ci.yml                                # Build, ELF verify, unit tests, debug APK artifact
    └── release.yml                           # Tag-triggered signed APK release pipeline
```

## Build Locally

### Prerequisites
- JDK 21
- Android SDK (API 36)
- Python 3.10+ and the [Axil compiler](https://github.com/irealashu/Axil)

### Commands
```bash
# 1. Build Axil dual-ABI native libraries (set AXIL_ROOT if not in default path)
python scripts/build_axil_android.py

# 2. Verify 16 KB ELF64 alignment and JNI exports
python scripts/verify_axil_engine.py --elf-only

# 3. Run unit tests & build Debug APK
./gradlew testDebugUnitTest assembleDebug

# 4. Install on connected device
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
```

## CI & Release Pipeline

- **CI (`ci.yml`)**: Runs on every push to `main` and pull request. Checks out `irealashu/Axil`, compiles both `arm64-v8a` and `x86_64` `.so` libraries, verifies 16 KB ELF64 alignment, runs JUnit tests, builds the Debug APK, and uploads it as a build artifact.
- **Release (`release.yml`)**: Runs on pushing a version tag (`v*`, e.g. `v1.0.0`) or manual dispatch. Builds and verifies the Axil native libraries and Android APKs, signs the release APK (using `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` repository secrets if configured, or a generated signing key otherwise), computes SHA-256 checksums, and publishes a GitHub Release.

## License

MIT — see [LICENSE](LICENSE).
