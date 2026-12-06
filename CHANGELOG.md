# Changelog

## v2.0.0
- **Full AntiGem Engine + Linux Environment**: Includes the complete AntiGem (`standalone`) architecture with native 10-byte package relocation (`com.pockhf`), `agy_ide_bridge` Go daemon, Termux Linux Rootfs downloader (GitHub / Hugging Face), Ubuntu Chroot, Interactive Terminal, IDE, Browser + MCP, Jarvis, MiniApps, Notes, Files, Run Panel, and Private Space.
- **Native CLI Agents & Account Logins inside Linux**: Install and sign in directly to **AntiGravity (Google OAuth)**, **Claude Code CLI**, **OpenAI Codex CLI**, and **OpenCode** (with 200+ providers/models, effort/thinking controls, approvals, and subagents) inside the Linux environment.
- **Dedicated Offline HuggingFace & Direct Gemini Section**: Switch seamlessly via the Drawer, Floating Switcher, or Installer into PocketHF's **100% Offline `llama.cpp` GGUF** engine (Hugging Face Hub search, resumable downloads, local `.gguf` import/rescan) + **Direct Google Gemini API** (Multi-Key failover, Nano Banana Image Gen, Vision, Gemini TTS, and 3-step `Text → Image → Voice` Setup Wizard).

## v1.0.7
- **Instant Local ↔ Cloud Engine Switcher (No Lock-In)**: Switch freely between **Local Offline GGUF**, **AntiGravity (Gemini)**, **Codex (OpenAI)**, **Claude (Anthropic)**, and **OpenCode / DeepSeek / Ollama** from the Chat top bar or Settings without losing API keys or loaded GGUF models.
- **Step-by-Step Gemini Setup Wizard**: Adding a Gemini API key launches a guided 3-step wizard (**Text Model → Next → Image Model → Next → Voice / TTS Model & Speaker**), with the option to keep Local Offline active.
- **Multi-Agent Harnesses & Tool Approvals**: Connected agents can read/write workspace files, save memories/notes, and run shell commands with explicit **Allow Once / Allow Session / Deny** safety prompts.
- **Built-in Linux Terminal & Workspace**: New **Workspace** tab with interactive Terminal Console, **GitHub / Hugging Face / Ubuntu Base** Linux rootfs downloader, File Explorer/Editor (with 1-tap Attach to Chat), Notes, Agent Memory, and Custom Slash Commands (`/`).
- **Jarvis Mode & Quick Settings Tile**: Full hands-free **Jarvis** HUD voice assistant loop with Quick Skills, provider switching by voice, and an Android Quick Settings Tile (`PocketHF Jarvis`).
- **User Profile & Prompt Enhancer**: Editable User Profile (`Name`, `Handle`, `Bio`, custom `Avatar` photo, `Global Context` instructions), pinned & searchable chat history, and 1-tap Prompt Enhancement (`✨`).

## v1.0.6
- **AntiGem-Inspired UI & Theme Gallery**: Added 6 built-in AntiGem palettes (`Discord Slate`, `Amber Night`, `Midnight Aurora`, `Emerald Night`, `Porcelain`, `Breeze Sky`) with live preview cards, Light/Dark/Auto mode switcher, and chat text scaling.
- **AntiGem Floating Composer Bar**: Redesigned the chat input pill with `+` attachment & quick-action sheet, signature 4-bar waveform button, mic dictation, and rounded send/stop button.
- **Hands-Free Voice Call Mode**: Tap the waveform button to open a full-screen voice conversation loop (speak -> AI answer -> auto TTS playback).
- **Slash Commands (`/`) & Thinking Blocks**: Type `/` for quick prompt templates & shortcuts; `<think>...</think>` reasoning automatically collapses into an expandable pill; code blocks feature syntax highlighting.
- **Grouped Settings & In-App Changelog**: Organized Settings into AntiGem-style rounded icon rows with clean sub-pages, chat export, and built-in changelog viewer.

## v1.0.5
- **Zero Hardcoded Cloud Models**: Removed all hardcoded Gemini text, image, and TTS model defaults. All cloud models (including image & TTS models) now load exclusively and dynamically from the user's API key.
- **Clean Offline TTS Default**: Without a Gemini or ElevenLabs API key, Voice/TTS runs directly on the phone's built-in Offline Android TTS; adding a Gemini API key automatically unlocks any TTS models returned by that key.

## v1.0.4
- **Full Gemini Model Catalog**: Displays all 30+ loaded Google AI Studio models with search and category badges (`Text`, `Thinking`, `Image`, `TTS`), fixing the previous 6/8 item cap and UI text wrapping.
- **Gemini Image Generation (Nano Banana / Nano Banana 2)**: Generate AI images directly in chat using `gemini-2.5-flash-image` and `gemini-3.1-flash-image`, attach photos for Vision/editing, and save images to your gallery.
- **Gemini Cloud Voice (TTS) + Voice Selection**: Added native `gemini-2.5-flash-preview-tts` voice synthesis (`Kore`, `Puck`, `Aoede`, `Charon`, `Fenrir`) alongside ElevenLabs and free Offline Android TTS.
- **Import & Auto-Detect Local GGUF Models**: Automatically scans the app models folder for manually restored `.gguf` files and adds an **Import Local `.gguf`** file picker in the Models tab.
- **Versioned APK Filenames & Structured Changelog**: GitHub Releases now attach `PocketHF-v<version>-release.apk` with full release notes.

## v1.0.3
- Added **Voice Input (Mic)** and **Text-to-Speech (TTS)** with Offline Android TTS + optional ElevenLabs API.
- Added **Google AI Studio (Gemini)** multi-key support with automatic rate-limit failover and shared chat history.
- Added low-end device guidance for image models and automatic GitHub Release publishing on `main`.

## v1.0.2
- Added in-app GitHub Releases auto-updater (**Update Now** / **Update Later**) with consistent Release Keystore signing.
- Added code block cards and inline formatting in chat messages.
