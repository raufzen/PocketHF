<div align="center">

<img src="assets/banner.svg" alt="PocketHF Banner" width="100%" />

<br />
<br />

[![Latest Release](https://img.shields.io/github/v/release/raufzen/PocketHF?style=for-the-badge&logo=android&logoColor=white&color=F59E0B&label=Download%20APK)](https://github.com/raufzen/PocketHF/releases/latest)
[![Build Status](https://img.shields.io/github/actions/workflow/status/raufzen/PocketHF/android-build.yml?style=for-the-badge&logo=githubactions&logoColor=white&label=CI%20Build)](https://github.com/raufzen/PocketHF/actions/workflows/android-build.yml)
[![Android](https://img.shields.io/badge/Android-9.0%2B%20(API%2028%2B)-10B981?style=for-the-badge&logo=android&logoColor=white)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](#)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](#)
[![llama.cpp](https://img.shields.io/badge/llama.cpp-v1.1.1%20JNI-38BDF8?style=for-the-badge&logo=cplusplus&logoColor=white)](https://github.com/ggml-org/llama.cpp)

<p align="center">
  <strong>Download GGUF models from Hugging Face once and chat 100% offline — or seamlessly switch to Google AI Studio (Gemini, Nano Banana Images &amp; Cloud TTS) inside the same chat history.</strong>
</p>

<p align="center">
  <a href="#-highlights">Highlights</a> •
  <a href="#-offline--cloud-models">Models</a> •
  <a href="#-hybrid-ai-flow">Architecture</a> •
  <a href="#-installation--updates">Install APK</a> •
  <a href="#-guides--faq">Guides</a> •
  <a href="#-building-from-source">Build</a>
</p>

</div>

---

## ✨ Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🧠 100% Offline On-Device AI</h3>
      <p>Compiled natively with <strong>llama.cpp v1.1.1</strong> (ARM KleidiAI + OpenMP for <code>arm64-v8a</code> and <code>x86_64</code>). Stream responses directly on your phone with zero internet, zero tracking, and zero token fees.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🤗 Hugging Face Hub &amp; Local Import</h3>
      <p>1-tap curated starter models, live GGUF Hub search with quantization &amp; size inspection, resumable foreground downloads, plus <strong>Import <code>.gguf</code></strong> and folder <strong>Rescan</strong> for local files.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>⚡ Hybrid Google Gemini Multi-Key</h3>
      <p>Plug in one or more free <strong>Google AI Studio</strong> keys to access all Gemini models (Text, Thinking, <strong>Nano Banana</strong> Image Generation, Vision, and TTS) with automatic rate-limit key rotation.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎙️ Hands-Free Voice Call &amp; Multi-Engine TTS</h3>
      <p>Built-in speech-to-text mic button, <strong>Hands-Free Voice Call</strong> mode, and 3 text-to-speech engines: <strong>Google Gemini TTS</strong> (<code>Kore</code>, <code>Puck</code>, <code>Aoede</code>…), optional <strong>ElevenLabs</strong>, and free <strong>Offline Android TTS</strong>.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>💬 Rich Chat UI &amp; Slash Commands</h3>
      <p>Floating composer with <strong>Slash Commands</strong> (<code>/summarize</code>, <code>/explain</code>, <code>/code</code>, <code>/translate</code>, <code>/imagine</code>, <code>/clear</code>), collapsible <code>&lt;think&gt;</code> reasoning cards, syntax-highlighted code blocks, Markdown export, and Room SQLite persistence.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎨 Live Theme Gallery &amp; Auto-Updater</h3>
      <p>6 built-in Dark &amp; Light themes with live mini-preview cards, Light/Dark/Auto mode, chat font scaling, grouped drill-down settings, plus consistent keystore-signed in-app GitHub updates.</p>
    </td>
  </tr>
</table>

---

## 📦 Offline & Cloud Models

### Curated Hugging Face GGUF Starter Models (Offline)

| Model | Quant | Size | Min RAM | Best For |
| :--- | :---: | :---: | :---: | :--- |
| **SmolLM2 360M Instruct** | `Q4_K_M` | ~258 MB | 2 GB+ | Instant replies on any phone |
| **Qwen 2.5 0.5B Instruct** | `Q4_K_M` | ~469 MB | 3 GB+ | Multilingual chat & quick Q&A |
| **Llama 3.2 1B Instruct** | `Q4_K_M` | ~770 MB | 4 GB+ | Balanced everyday assistant |
| **Qwen 2.5 1.5B Instruct** | `Q4_K_M` | ~1.04 GB | 4 GB+ | Coding, math & reasoning |
| **Gemma 2 2B Instruct** | `Q4_K_M` | ~1.59 GB | 6 GB+ | Rich, detailed responses |

### Google AI Studio / Gemini Capabilities (Dynamic from Your API Key)

*No hardcoded cloud models — PocketHF dynamically loads whatever models your Google AI Studio API key supports:*

| Category | Capability | What PocketHF Supports |
| :--- | :--- | :--- |
| **Text & Thinking** | `TEXT` / `THINKING` | SSE token streaming, photo Vision Q&A, shared chat history |
| **Image Generation** | `IMAGE` | Text-to-image, photo editing, in-chat preview & **Save to Gallery** |
| **Voice (TTS)** | `TTS` | Cloud voice synthesis using dynamically loaded TTS models (falls back to **Offline Android TTS** when no key is set) |

---

## 🔄 Hybrid AI Flow

```mermaid
flowchart LR
    U["User Prompt / Mic / Photo"] --> R{"Active Provider"}
    R -- "Offline (GGUF)" --> L["llama.cpp JNI Engine"]
    L --> DB["Room SQLite History"]
    R -- "Cloud (Gemini)" --> G{"Model Type"}
    G -- "Text / Thinking" --> GS["SSE Stream + Key Rotation"]
    G -- "Nano Banana (Image)" --> GI["Image Gen / Edit -> Gallery"]
    G -- "TTS Model" --> GV["Gemini Audio WAV -> Speaker"]
    GS --> DB
    GI --> DB
    GV --> DB
```

---

## 📥 Installation & Updates

1. Open the [**Latest Release**](https://github.com/raufzen/PocketHF/releases/latest) page.
2. Download **`PocketHF-v<version>-release.apk`** (signed, R8-optimized, ~112 MB).
3. Install it on Android **9.0+ (API 28+)** — `arm64-v8a` and `x86_64` supported.
4. Choose your mode:
   - **Offline AI**: Open **Models** → tap **Get** on any starter model (or search Hugging Face / **Import `.gguf`**) → tap **Load** → chat with internet turned off.
   - **Cloud AI**: Open **Settings** → paste a free Google AI Studio key → tap **Load Models** → switch freely between Offline and Gemini models inside the same chat.

> **In-App Updates:** Starting from `v1.0.2+`, release APKs share the same persistent signing keystore. Whenever a new GitHub Release is published, PocketHF prompts **Update Now** / **Update Later** and installs updates in-place without losing downloaded models or chat history.

---

## 📚 Guides & FAQ

<details>
<summary><strong>1. How to get free Google AI Studio (Gemini) API keys & avoid rate limits</strong></summary>

1. Visit [`aistudio.google.com/apikey`](https://aistudio.google.com/apikey) and create a free API key.
2. Open **Settings → Google AI Studio (Gemini)** in PocketHF and paste your key.
3. PocketHF automatically fetches **all** available models (`Text`, `Thinking`, `Image`, `Voice/TTS`).
4. **Pro Tip:** Add 2 or more keys in Settings—if Key #1 hits a rate limit (`429`/`403`), PocketHF automatically rotates to Key #2 mid-conversation without losing chat history!

</details>

<details>
<summary><strong>2. Why doesn't PocketHF run local Hugging Face image generation models?</strong></summary>

Heavy diffusion models (such as Stable Diffusion XL or FLUX, 4 GB–12 GB+) exceed mobile RAM budgets and cause severe thermal throttling on low- and mid-end smartphones. Instead, PocketHF recommends:
- **Offline**: Quantized `Q4_K_M` / `IQ4_XS` text models (`360M`–`2B`).
- **Image Generation**: Free **Nano Banana** (`gemini-2.5-flash-image` / `gemini-3.1-flash-image`) via your Google AI Studio API key directly inside PocketHF.

</details>

<details>
<summary><strong>3. How to load existing <code>.gguf</code> models from phone storage</strong></summary>

- **From any folder**: Open **Models → Import `.gguf`** and pick any `.gguf` file from Downloads or SD card (PocketHF validates the `GGUF` header automatically).
- **Manual folder restore**: If you placed `.gguf` files inside `Android/data/com.localhf.chat/files/models/`, tap **Rescan** in the **Models** tab to register them instantly.

</details>

---

## 🏗️ Project Architecture

```text
PocketHF/
├── assets/banner.svg             # Vector hero banner
├── CHANGELOG.md                  # Structured release notes used by CI & in-app updater
├── app/                          # Jetpack Compose Material 3 Android App
│   ├── data/
│   │   ├── download/             # Resumable HTTP Range downloader, GGUF importer & ForegroundService
│   │   ├── local/                # Room DB v2 (Migration 1->2) & DataStore Preferences
│   │   ├── model/                # Curated starter GGUF models & Hugging Face DTOs
│   │   ├── remote/               # Hugging Face Hub & Google Gemini (Stream/Image/TTS) clients
│   │   ├── repository/           # Unified Local + Gemini orchestration & key rotation
│   │   ├── update/               # GitHub Releases auto-updater & FileProvider installer
│   │   └── voice/                # Gemini TTS, ElevenLabs & Android Offline TTS manager
│   └── ui/
│       ├── chat/                 # Multi-session chat, code cards, images, mic & TTS playback
│       ├── models/               # Starter models, HF Hub search, local GGUF import & downloads
│       ├── settings/             # Updates, multi-key Gemini manager, Voice/TTS & sampler controls
│       └── update/               # Update Now / Update Later modal & download progress
├── llama/                        # Native C++ JNI Bridge Module
│   └── src/main/cpp/
│       ├── CMakeLists.txt        # Builds llama.cpp + llama-jni shared libraries
│       └── llama_jni.cpp         # Thread-safe JNI wrapper (KV-cache restore, context shifting)
├── third_party/llama.cpp/        # Pinned submodule (ggml-org/llama.cpp v1.1.1)
└── .github/workflows/
    └── android-build.yml         # CI: unit tests, keystore signing & automatic GitHub Releases
```

---

## 🛠️ Building from Source

```bash
git clone --recursive https://github.com/raufzen/PocketHF.git
cd PocketHF
./gradlew testDebugUnitTest assembleDebug
```

**Requirements:** JDK 17 • Android SDK 36 • NDK `29.0.13113456` • CMake `3.31.6`

<details>
<summary><strong>GitHub Actions Automated Release Secrets</strong></summary>

Every push to `main` runs unit tests, builds signed APKs, and automatically publishes a GitHub Release when `versionName` changes (or on `v*` tags). Configure these repository secrets for consistent release signing:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

</details>

---

<div align="center">
  <sub>Built with Kotlin, Jetpack Compose, and <a href="https://github.com/ggml-org/llama.cpp">llama.cpp</a> (MIT License). Downloaded model weights remain subject to their respective Hugging Face / Google AI Studio licenses.</sub>
</div>
