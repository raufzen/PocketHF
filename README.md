# PocketHF — Offline Local AI Chatbot with Hugging Face Hub

**PocketHF** is a native Android AI chatbot app built with **Kotlin, Jetpack Compose (Material 3), and `llama.cpp` (C++ JNI)**. It connects directly to **Hugging Face Hub** to search and download GGUF models onto your phone once, then runs inference **100% locally and offline**—no internet connection, cloud server, or per-token fees required.

## Features

- **100% Offline On-Device Inference**: Powered by `llama.cpp` (`v1.1.1`) compiled natively for `arm64-v8a` (with KleidiAI/OpenMP optimizations) and `x86_64`.
- **Direct Hugging Face Integration**:
  - **Recommended Starter Models** (1-tap download): SmolLM2 360M, Qwen 2.5 0.5B, Llama 3.2 1B, Qwen 2.5 1.5B, and Gemma 2 2B.
  - **Live Hugging Face Hub Search**: Search any GGUF repository, inspect available quantizations and file sizes, and download directly.
  - **Optional Hugging Face Token**: Access gated/private models cleanly.
- **Resumable Foreground Downloads**: Uses HTTP `Range` requests with a persistent notification progress bar, plus Pause, Resume, Cancel, and storage checks.
- **Multi-Session Offline Chat History**: Persisted locally using **Room (SQLite)** with automatic KV-cache context restoration, streaming token output, tokens/sec telemetry, copy, stop, and regenerate.
- **Tunable Inference Settings**: Customize System Prompt, Temperature, Top-P, Max Tokens, Context Window, and CPU Threads.

## Project Structure

- `:llama` — Native C++ JNI bridge + `llama.cpp` (`third_party/llama.cpp` submodule) & Kotlin `LlamaEngine` API
- `:app` — Jetpack Compose UI, Room database, DataStore preferences, Foreground download service, Hugging Face API client
- `.github/workflows/android-build.yml` — Automated GitHub Actions workflow that runs unit tests and builds both Debug and Release APKs

## Building the APK via GitHub Actions

Every push to `main` (or manual `workflow_dispatch`) triggers `.github/workflows/android-build.yml`, which:
1. Checks out the repository and initializes `third_party/llama.cpp`
2. Runs `./gradlew testDebugUnitTest`
3. Compiles C++ native libraries and builds `PocketHF-debug.apk` & `PocketHF-release-unsigned.apk`
4. Uploads both APKs under **Actions → Workflow Run → Artifacts → `PocketHF-APKs`**
