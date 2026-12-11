# Changelog

## v1.7.0
- **Multiple custom providers, no login required**: add any OpenAI-compatible endpoint (OpenRouter, Groq, Together, Fireworks, Ollama, LM Studio, your own proxy) with its own name, Base URL and API key. PocketHF fetches `GET /models` and caches the whole catalog, so every one of those models appears in the chat picker — even after an app restart.
- **One model picker for everything**: the new **Models & Engines** sheet searches across Local GGUF, Gemini, AntiGravity, Codex, Claude, OpenCode and every custom provider at once, with provider filters, model counts and per-provider Refresh.
- **Cleaner branding**: AntiGem references removed from the interface — it is simply PocketHF and its on-device harness bridge.
- **Login reliability**: CLI installs now wait for the real `installed` flag instead of looping blindly, OpenCode OAuth reads the attempt's `instructions`/device code and correctly recognises `complete`/`failed`, and AntiGravity login waits longer for the hub link and explains what to do when the hub is not ready.
- **Harness model lists**: Codex, Claude and OpenCode model catalogs can be refreshed straight from the model picker, and every discovered model is selectable (no 15-model cap).
- **Polish**: clearer provider cards, liquid-glass model sheet, friendlier empty states and error messages.

## v7.1.0-beta
- **Beta update channel**: New v7.1.0-beta release with updated build system
- **Liquid glass polish**: Additional UI refinements and consistency improvements
- **Custom provider enhancements**: Model picker improvements and search refinements
- **OAuth reliability fixes**: Additional edge case handling for OpenCode and other providers
- **Bridge stability**: Improved AntiGravity hub protobuf handling and session persistence

## v1.7.1-beta
- **Minor version bump**: Updated build system with latest fixes
- **Hub protobuf improvements**: Better StartCascade/SendUserCascadeMessage handling
- **OAuth reliability**: Additional edge case handling for OpenCode provider
- **CLI install reliability**: Enhanced AntiGravity CLI installation detection
- **Bridge stability fixes**: Session persistence and crash prevention

## v1.6.0
- **Harness chats that actually work, on the real protocol**:
  - **AntiGravity (`agy`)**: PocketHF now speaks the hub's own protocol — `StartCascade` / `SendUserCascadeMessage` over Connect protobuf with the bridge's framed security header, then reads steps through the bridge's `/api/agy/step` and streams them into the chat. The old JSON calls could never answer (the hub is protobuf only).
  - **Claude**: sessions use a real UUID (the bridge rejects any other id), the prompt carries a message `uuid`, streaming deltas are forwarded in order, the whole `assistant` block is only used when no delta arrived (no doubled answers), and a hard 5-minute cap reports a clear error instead of hanging.
  - **OpenCode**: only this prompt's reply is streamed (an older turn is never repeated), and a lost session (OpenCode restarted) is recreated and the message resent once.
  - **Codex**: a dropped thread/read reports that the harness lost the chat and starts a fresh thread on the next message instead of failing silently.
- **Harness chats survive app restarts**: Codex thread, Claude session, OpenCode session and AntiGravity cascade ids are saved per conversation, so the next launch continues the same conversation instead of starting over.
- **Reset AI Context** in the chat overflow menu: forgets the harness side of the current chat (Codex thread, Claude/OpenCode session, AntiGravity cascade) and starts clean on the next message.
- **In-chat bridge health banner**: when a harness bridge is unavailable or failed, the chat says why and offers a one-tap **Retry** (restarts the bundled Go bridge).
- **Prompt Enhance** no longer borrows a chat's context: each enhancement runs in its own throwaway harness session.

## v1.5.0
- **Full AntiGem OAuth Logins for All 4 Harnesses**:
  - **AntiGravity (`agy`)**: Calls `POST /api/auth/start-login` and polls `/api/auth/login-url` (`loginUrl`) + `/api/agy/accounts` to sign in via Google OAuth in browser.
  - **Codex**: Starts `codex app-server` via `/api/codex/start` and triggers ChatGPT OAuth (`account/login/start`) with browser link + device code support.
  - **OpenCode**: Fetches `/api/opencode/x/integration` OAuth providers, lets you pick your provider, and completes browser OAuth + verification code via `/api/opencode/x/integration/{id}/connect/oauth`.
  - **Claude**: Starts Claude OAuth via `/api/claude/auth/login` with live status polling.
- **Direct Chat with `AGY`, `Codex`, `OpenCode`, and `Claude` in ChatScreen**:
  - Added `AiProvider.ANTIGRAVITY` (`AntiGravity (agy)`) and fixed `ChatScreen` so selecting `AntiGravity`, `OpenCode`, `Codex`, or `Claude` never redirects to the Offline GGUF download screen.
  - Wired `ChatRepository` to route `AntiGravity`, `Codex`, `OpenCode`, and `Claude` turns directly through `AntiGemBridgeManager` (`libagy_bridge.so`) when using OAuth/bridge sessions.

## v1.4.0
- **Bundled AntiGem Go Bridge (`libagy_bridge.so`)**: Compiles `antigem/antigem`'s `agy_ide_bridge` directly into PocketHF's native library directory (`arm64-v8a` & `x86_64`), running on `127.0.0.1:12345` to drive real **AntiGravity (`agy`) OAuth login**, **Claude Code OAuth**, **Codex**, and **OpenCode** installers/logins inside PocketHF.

## v1.3.2
- **Fixed `CANNOT LINK EXECUTABLE ... libreadline.so.8: only found 18 bytes`**: Ported AntiGem's exact `readZipUnixModes` + `Os.symlink` (`S_IFLNK`) ZIP extraction and added automatic startup symlink repair (`repairBrokenRootfsSymlinks`) for already-extracted rootfs `.so` and binary symlinks (`libreadline.so.8 -> libreadline.so.8.2`, etc.).

## v1.3.1
- **Fixed `error=13, Permission denied` on Linux Rootfs Binaries**: Set `targetSdk = 28` (matching AntiGem & Termux so Android's SELinux W^X restriction no longer blocks `execve()` on `/data/user/0/com.localhf.chat/files/linux/rootfs/usr/bin/bash`, `curl`, `node`, `codex`, `opencode`, `claude`, `gh`), and added automatic `chmod +x` + `SYMLINKS.txt` restoration on startup.

## v1.3.0
- **Real Rootfs-Native CLI Installers & OAuth Device-Code Logins**: Fixed `CliBridgeManager` to always execute inside PocketHF's installed Linux rootfs (never `/system/bin/sh` even when `Root (su)` is active), auto-installing `codex` (`chatgpt.com/codex/install.sh`), `opencode` (`opencode.ai/install`), `claude` (`claude.ai/install.sh`), and `gh` (`pkg install -y gh`), with a clickable **Copy Code & Open Browser** OAuth dialog.
- **Custom App Logo Switcher**: Choose from **Classic PocketHF**, **Liquid Glass**, **Hacker Terminal**, or **Crimson Core** app launcher icons in **Settings → Themes & Appearance**.
- **Redesigned Liquid Glass Update Screen**: Replaced the basic update popup with a sleek Liquid Glass update dialog featuring version transition badges, formatted release notes, and smooth download progress.

## v1.2.1
- **Fixed Linux Rootfs Shell Execution & CLI Auto-Install**: `LinuxEnvironmentManager` now uses the installed rootfs `bash`/`sh`, exports `LD_LIBRARY_PATH`, `SSL_CERT_FILE`, `NPM_CONFIG_PREFIX`, and `~/.local/bin` / `~/.npm-global/bin` / `usr/bin/applets`, and `CliBridgeManager` auto-installs missing `agy`, `codex`, `opencode`, and `claude` binaries inside your installed rootfs before login.
- **Fixed Overlapping `● 1 Live` Pill**: Moved **Live User Dashboard & Auth** cleanly into **Settings** so nothing overlaps text fields in Codex/Settings or Workspace Terminal.

## v1.2.0
- **Live Top 1–10 Ranked Open / Uncensored GGUFs**: Tapping **Open / Uncensored** in Models now fetches the live **#1–#10** ranked abliterated, Dolphin, and uncensored GGUF repositories directly from Hugging Face Hub with download counts, likes, and a 1-tap **Raw Prompt Mode** toggle.
- **AntiGravity (`agy`), Codex, OpenCode & Claude Account Logins**: Added dedicated CLI Account Login actions (`agy login`, `codex login --device-auth`, `opencode auth login`, `claude auth login`) in **Settings → AI Engines & Harnesses** alongside Workspace **CLI / Agy**.
- **1-Tap GitHub Token & Profile Connect**: Added a 1-tap **Generate Token on GitHub** link with pre-filled scopes alongside full GitHub profile & repository cloning.

## v1.1.1
- **Fixed Large GGUF Model (1.5GB–2.5GB+) Load Crash / Auto-Back**: Fixed Android Low Memory Killer (LMK) & SWA KV-cache OOM crashes during model loading (`llama_jni.cpp` now enforces `use_mmap=true`, `n_gpu_layers=0`, `Q8_0` KV cache, `BATCH_SIZE=256`, `swa_full=false`, and automatic context fallback; `LlamaEngineImpl` performs pre-flight `ActivityManager.MemoryInfo` RAM checks and adaptive context sizing).
- **Google Account Sign-In**: Added **Continue with Google** account picker directly in the Sign-Up / Login dialog for safe on-device & cloud-synced profile linking.
- **AntiGravity (`agy`) & OpenCode CLI Runner**: Added dedicated **CLI / Agy** tab in Workspace to detect, install, and run `agy`, `opencode`, `claude`, and `codex` CLIs inside your Linux sandbox or opted-in Shizuku/Root shell.

## v1.1.0
- **iOS 27 Floating Liquid Glass UI/UX**: Added frosted translucent `LiquidGlass` surfaces, specular hairline borders, and a floating glass pill bottom navigation bar with active glow indicator (`Settings → Themes → Liquid Glass UI`).
- **Optional Sign-Up / Login & Cloud-Ready Live User Dashboard**: First-launch onboarding with **Sign Up / Log In / Continue as Guest**, live active-user heartbeat badge (`Live`), total registered user counter, user directory, and optional **Supabase / Firebase RTDB / Custom REST** sync.
- **Android Automation Engine + Accessibility Service**: Added `AutomationAccessibilityService` & `AndroidAutomation` plus interactive agent tools (`android_ui_tree`, `android_tap`, `android_type`, `android_swipe`, `android_global_action`, `android_launch_app`), Shizuku/Root Accessibility shortcut, and **Settings → Android Automation**.
- **GitHub Profile Connect & Workspace HTML Live Preview**: Connect your GitHub profile (`@login`, bio, followers, repos) directly in Workspace → GitHub, and preview `.html` / `.htm` files live inside a sandboxed WebView dialog.

## v1.0.9
- **Separate Open / Uncensored GGUF Catalog + Raw Prompt Mode**: Added a dedicated **Open / Uncensored** model section in Hugging Face Models featuring verified abliterated & open-weight GGUFs (`Qwen 2.5 Coder 0.5B Abliterated`, `Josiefied Llama 3.2 1B Abliterated`, `Josiefied Qwen 2.5 1.5B Abliterated`, `Dolphin 3.0 Llama 3.2 3B`) plus a **Raw Prompt Mode** toggle in Inference Settings & Chat to bypass default persona system wrappers.
- **Opt-In Root (`su`) & Shizuku (`dev.rikka.shizuku`) Support**: Added `DeviceAccess`, `ShizukuShell`, `RootShell`, and `DeviceShellService` with explicit **Settings → Device Access**, Workspace Terminal mode switching (`Sandbox` / `Shizuku` / `Root`), and permission-gated agent `device_shell` execution.
- **AntiGem-Inspired Power Suite (10+ Upgrades)**:
  1. **Encrypted Private Space Vault**: PIN-locked AES-256-GCM + PBKDF2-SHA256 vault inside Workspace for storing secrets, prompts, and keys.
  2. **Isolated `:crash` Process Handler**: Captures uncaught exceptions, scrubs API keys/tokens, and opens a recovery screen with Copy/Share/Restart.
  3. **Troubleshoot & Diagnostics Engine**: Live system health checks for RAM/storage, Hugging Face API reachability, AI keys, Linux rootfs, Shizuku/Root, and crash logs with shareable reports.
  4. **GitHub Repo Browser & Cloner**: Inspect GitHub repos and clone/extract ZIP archives directly into Workspace without external git.
  5. **Web Fetch Tool (`fetch_url`)**: Lets agents fetch & clean webpage content with explicit confirmation.
  6. **Incoming Share & `.gguf` Intent Receiver**: Send snippets, code, or `.gguf` models from any Android app directly into PocketHF.
  7. **Foldable Tool Step Group Pills**: Collapsible `Tool step • <tool>` cards inside assistant replies.
  8. **Conversation Fork / Branching & User Prompt Edit & Resend**: Branch any chat or edit any prompt to regenerate cleanly from that turn.
  9. **Markdown & JSON Exporter**: Share `.md` or copy `.json` transcripts right from Chat.
  10. **Live Context Window Meter, Find-in-Chat, Prompt Templates Strip & Floating Theme Quick Panel**.

## v1.0.8
- Restored pure **PocketHF (`com.localhf.chat`)** codebase and UI cleanly on `v1.0.7` architecture (Chat, Hugging Face GGUF Models, Workspace Terminal & Files, Settings, Theme Gallery, Gemini Wizard, Jarvis Voice Mode, and Offline `llama.cpp`).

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
