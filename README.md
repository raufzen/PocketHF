<div align="center">

# 🤗 PocketHF

**Run Hugging Face AI Models 100% Locally & Offline on Android**

[![Build Android APK](https://github.com/raufzen/PocketHF/actions/workflows/android-build.yml/badge.svg)](https://github.com/raufzen/PocketHF/actions/workflows/android-build.yml)
[![Latest Release](https://img.shields.io/github/v/release/raufzen/PocketHF?color=f59e0b&label=Download%20APK)](https://github.com/raufzen/PocketHF/releases/latest)
[![Platform](https://img.shields.io/badge/Android-9.0%2B%20(API%2028%2B)-34d399)](#)
[![Engine](https://img.shields.io/badge/Engine-llama.cpp%20v1.1.1-38bdf8)](https://github.com/ggml-org/llama.cpp)

*Download GGUF models directly from Hugging Face Hub once — then chat completely offline forever with zero API fees, zero cloud tracking, and seamless in-app GitHub updates.*

</div>

---

## ✨ Key Features

- **🧠 100% Offline On-Device Inference**
  - Powered by native C++ [`llama.cpp`](https://github.com/ggml-org/llama.cpp) (`v1.1.1`) via JNI (`arm64-v8a` with KleidiAI + OpenMP, plus `x86_64` emulator support).
  - Real-time token streaming with tokens/sec telemetry, copy, stop generation, and regenerate response.
- **🤗 Direct Hugging Face Hub Integration**
  - **1-Tap Recommended Starter Models**: Pre-verified GGUF builds ready to run on phones with 2 GB–6+ GB RAM.
  - **Live Hub Search**: Search any public (or token-gated) GGUF repository on Hugging Face, inspect quantization variants (`Q4_K_M`, `IQ4_XS`, `Q8_0`, etc.) and exact file sizes, and download directly.
- **⬇️ Resumable Foreground Downloads**
  - Uses HTTP `Range` requests with `.part` checkpoints, persistent notification progress bars, Pause / Resume / Cancel controls, and free-storage validation.
- **🎙️ Voice Input & Text-to-Speech (TTS)**
  - **Voice-to-Text Mic** button right in the chat bar for hands-free prompting.
  - **Google Gemini Cloud TTS** (`gemini-2.5-flash-preview-tts` with selectable voices: `Kore`, `Puck`, `Aoede`, `Charon`, `Fenrir`, `Zephyr`), **ElevenLabs**, and **Built-in Offline Android TTS**.
- **🎨 Gemini Image Generation & Vision (Nano Banana)**
  - Generate images directly inside chat using `gemini-2.5-flash-image` / `gemini-3.1-flash-image`, attach photos from your gallery for Vision Q&A or image editing, and save generated images to your Gallery.
- **📂 Import & Auto-Detect Local `.gguf` Models**
  - Pick any `.gguf` model from your phone storage via **Import .gguf** or drop files into the app's models folder and tap **Rescan**.
- **✨ Hybrid Google AI Studio (Gemini) Multi-Key Mode**
  - Plug in one or more free Google AI Studio (`aistudio.google.com/apikey`) keys to browse **all** Gemini models (`Text`, `Thinking`, `Image`, `Voice/TTS`) inside the **same chat history** with automatic rate-limit failover.
- **🔄 Built-In GitHub Auto-Updater (`Update Now` / `Update Later`)**
  - Automatically checks GitHub Releases on startup (and manually in Settings).
  - Prompts with release notes and **Update Now** / **Update Later**.
  - Downloads and installs signed APK updates **in-place** over your existing installation — preserving all downloaded models and offline chat history with zero package-conflict errors.
- **💬 Multi-Session Offline Chat History & Rich Formatting**
  - Persisted locally in **Room (SQLite)** with automatic KV-cache history restoration when switching chats.
  - Renders fenced code blocks with syntax labels & 1-tap code copy, inline monospace code, and bold text.
- **🎛️ Full Inference Control**
  - Customize your System Prompt, Temperature, Top-P, Max Response Tokens, Context Window (`512`–`8192`), CPU Threads, and optional Hugging Face read token.

---

## 📦 Recommended Starter Models (Built-In)

| Model | Quantization | Download Size | Recommended RAM | Best For |
| :--- | :---: | :---: | :---: | :--- |
| **SmolLM2 360M Instruct** | `Q4_K_M` | ~258 MB | 2 GB+ | Fastest responses on any device |
| **Qwen 2.5 0.5B Instruct** | `Q4_K_M` | ~469 MB | 3 GB+ | Multilingual chat & quick tasks |
| **Llama 3.2 1B Instruct** | `Q4_K_M` | ~770 MB | 4 GB+ | Balanced everyday assistant |
| **Qwen 2.5 1.5B Instruct** | `Q4_K_M` | ~1.04 GB | 4 GB+ | Strong reasoning & coding |
| **Gemma 2 2B Instruct** | `Q4_K_M` | ~1.59 GB | 6 GB+ | Detailed, high-quality answers |

---

## 📥 Installation

1. Visit [**Releases**](https://github.com/raufzen/PocketHF/releases/latest) and download **`PocketHF-release.apk`** (recommended, signed & optimized) or `PocketHF-debug.apk`.
2. Install the APK on your Android 9.0+ device.
3. Open **Models** → tap **Get** on any starter model (or search Hugging Face Hub) → tap **Load** → switch off Wi-Fi/Mobile Data if you want and chat 100% offline!

> **Note on In-App Updates:** Starting from `v1.0.2`, release builds are signed consistently with the repository's release keystore so every future update (`Update Now`) installs cleanly in-place without uninstalling the app.

---

## 🏗️ Architecture

```text
PocketHF/
├── app/                          # Jetpack Compose Material 3 Android App
│   ├── data/
│   │   ├── download/             # Resumable HTTP Range downloader + ForegroundService
│   │   ├── local/                # Room DB (conversations, messages, models) & DataStore
│   │   ├── model/                # Curated starter GGUF models & Hugging Face DTOs
│   │   ├── remote/               # Hugging Face Hub REST API client (OkHttp + JSON)
│   │   ├── repository/           # Chat orchestration & KV-cache synchronization
│   │   └── update/               # GitHub Releases auto-updater & FileProvider installer
│   └── ui/
│       ├── chat/                 # Multi-session chat UI, code block cards, streaming
│       ├── models/               # Starter models, HF Hub search, download manager
│       ├── settings/             # Update checker, HF token, sampler & CPU controls
│       └── update/               # Update Now / Update Later dialog & progress state
├── llama/                        # Native C++ JNI Bridge Module
│   └── src/main/cpp/
│       ├── CMakeLists.txt        # Builds llama.cpp + llama-jni shared libraries
│       └── llama_jni.cpp         # Thread-safe JNI wrapper (context shift, chat templates)
├── third_party/llama.cpp/        # Pinned submodule (ggml-org/llama.cpp v1.1.1)
└── .github/workflows/
    └── android-build.yml         # CI: unit tests, signed APK build & GitHub Release publishing
```

---

## 🛠️ Building & CI/CD

### GitHub Actions (Automated)
Every push to `main` runs unit tests, builds signed APKs, and **automatically publishes a GitHub Release** for the new `versionName` (`v1.0.3`, etc.)—no manual tagging required. Pushing a `v*` tag also publishes a Release.

To enable consistent in-place release signing in GitHub Actions, configure these repository secrets:
- `ANDROID_KEYSTORE_BASE64` — Base64-encoded `.jks` / `.p12` keystore
- `ANDROID_KEYSTORE_PASSWORD` — Keystore password
- `ANDROID_KEY_ALIAS` — Signing key alias
- `ANDROID_KEY_PASSWORD` — Key password

### Local Build (Android Studio / CLI)
```bash
git clone --recursive https://github.com/raufzen/PocketHF.git
cd PocketHF
./gradlew testDebugUnitTest assembleDebug
```
Requires JDK 17, Android SDK 36, NDK `29.0.13113456`, and CMake `3.31.6`.

---

## 📄 License

Built on top of [`ggml-org/llama.cpp`](https://github.com/ggml-org/llama.cpp) (MIT License). Model weights downloaded from Hugging Face remain subject to their respective model licenses.
