<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="128" height="128" alt="Telegram Stream TV Icon" />
</p>

<h1 align="center">Telegram Stream TV</h1>

[![Release](https://img.shields.io/github/v/release/mvelludo/Telegram-Stream-TV?color=2AABEE&label=Release)](https://github.com/mvelludo/Telegram-Stream-TV/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%20TV-3DDC84?logo=android)](https://github.com/mvelludo/Telegram-Stream-TV/releases/latest)
[![Player](https://img.shields.io/badge/Player-MPV%20%7C%20VLC-FFAA3F)](https://f-droid.org/packages/is.xyz.mpv/)

**English** | [Italiano](#-italiano)

![Telegram Stream TV Screenshot](docs/screenshot-tv.jpg)

---

## English

**Telegram Stream TV** is an Android TV client based on [saieshshirodkar/Tele](https://github.com/saieshshirodkar/Tele), redesigned for fast remote-first navigation across all your Telegram **folders and chats**, automatic **streaming link extraction**, and **direct local TDLib video streaming** into **mpv-android (`is.xyz.mpv`)** or any external player — **no third-party file-to-link bots required**.

### Download
Grab the latest signed APK from [**Releases**](https://github.com/mvelludo/Telegram-Stream-TV/releases/latest):
- **`app-armeabi-v7a-release.apk`** (~19.9 MB) — 32-bit Android TVs/boxes
- **`app-arm64-v8a-release.apk`** (~20.7 MB) — 64-bit Android TVs/boxes
- **`app-universal-release.apk`** (~39.6 MB) — universal fallback

### Key Features
- **Two-panel TV UI** (dark Telegram-blue theme):
  - **Left sidebar**: real Telegram **Chat Folders** (`All` + **`★ Favorites`** + your account's folders).
  - **Top bar**: horizontal scrollable **chat chips** + separate **`Search`** (text search & filters) and **`Menu`** (settings, language, refresh, cache) buttons — also accessible via the remote's `Menu` key.
  - **Content area**: compact **vertical list view** with `VIDEO` / `LINK` badges, quick filters (**All / Video / Links**), and sorting (**Recent / A → Z / Z → A**).
- **Local Favorites**: pin your favorite chats/channels locally (stored in JSON via `SharedPreferences`) by holding **OK** on a chat chip or toggling it from **`Menu`**. Marked with `★` and accessible immediately from the **`★ Favorites`** folder.
- **Multi-language (i18n)**: automatic detection from your TV system language (`Auto (TV)`) plus manual override in **`Menu`** for **English**, **Italiano**, **Español**, **Français**, and **Deutsch** — instant switch without losing your Telegram session.
- **Direct TDLib streaming (no bot)**:
  - Built-in `127.0.0.1` loopback HTTP proxy (`TdLibStreamServer`) with HTTP `Range` support (`200`/`206`/`416`), progressive 1 MB chunks, and per-file locking for TDLib sparse files.
  - Silent `ForegroundService` (`StreamProxyService`) prevents Android's `lowmemorykiller` from killing the stream while MPV/VLC is playing.
  - Automatic **2 GB** video cache cap + manual cache clearing from **`Menu`**.
- **Streaming link extraction**: extracts `http`/`https` URLs from messages and `LinkPreview`s with deduplication.
- **Encrypted credentials**: `API_ID` and `API_HASH` stored with `AndroidKeyStore` (`AES/GCM/NoPadding` + `GCMParameterSpec`).

### Getting your Telegram API credentials (`api_id` & `api_hash`)
Before using the app, you need your own personal Telegram API credentials:
1. Go to [https://my.telegram.org/apps](https://my.telegram.org/apps)
2. Log in with your Telegram phone number
3. Click **"API development tools"**
4. Fill in the form:
   - **App title**: `Telegram Stream TV`
   - **Short name**: `telestreamtv`
   - **Platform**: `Android`
   - **Description**: `Personal Android TV client for Telegram`
5. Click **"Create application"**
6. Copy your **`api_id`** (numeric) and **`api_hash`** (32-character hex string) and keep them private

### Requirements
- An **Android TV** device (`armeabi-v7a` or `arm64-v8a`)
- Your own Telegram `api_id` and `api_hash` from [my.telegram.org/apps](https://my.telegram.org/apps)
- **[mpv-android](https://f-droid.org/packages/is.xyz.mpv/)** (`is.xyz.mpv`) installed on the TV (or VLC / MX Player)

### Build & Install via ADB
```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
adb connect <TV_IP>
adb install -r app\build\outputs\apk\debug\app-armeabi-v7a-debug.apk
```

---

## Italiano

**Telegram Stream TV** è un client Android TV personale basato su [saieshshirodkar/Tele](https://github.com/saieshshirodkar/Tele), riprogettato per navigare tutte le **cartelle e chat Telegram**, estrarre **link streaming** e riprodurre **file video Telegram in streaming diretto locale** con **mpv-android (`is.xyz.mpv`)** o altri player Android — **senza bot file-to-link esterni**.

### Download
Scarica l'ultima release firmata da [**Releases**](https://github.com/mvelludo/Telegram-Stream-TV/releases/latest):
- **`app-armeabi-v7a-release.apk`** (~19,9 MB) — Android TV/box 32-bit
- **`app-arm64-v8a-release.apk`** (~20,7 MB) — Android TV/box 64-bit
- **`app-universal-release.apk`** (~39,6 MB) — universale

### Funzionalità principali
- **Layout TV a 2 pannelli** (tema dark blu-Telegram):
  - **Barra sinistra**: cartelle Telegram reali (`Tutte` + **`★ Preferiti`** + le cartelle del tuo account).
  - **In alto**: strip orizzontale scorrevole di chip chat + pulsanti separati **`Cerca`** (ricerca e filtri chat) e **`Menu`** (impostazioni, lingua, aggiorna chat, cache) — apribile anche dal tasto `Menu` del telecomando.
  - **Sotto**: filtri rapidi (**`Tutti` / `Video` / `Link`**), ordinamento (**`Recenti` / `A → Z` / `Z → A`**) e **list view verticale** compatta con badge `VIDEO` / `LINK`.
- **Favoriti locali**: salva chat e canali preferiti in locale (JSON su `SharedPreferences`) tenendo premuto **OK** su una chip chat oppure dal **`Menu`**. Le chat salvate mostrano `★` accanto al nome e compaiono nella cartella dedicata **`★ Preferiti`**.
- **Multilingua (i18n)**: rilevamento automatico dalla lingua della TV (`Auto (TV)`) più selezione manuale da **`Menu`** tra **English**, **Italiano**, **Español**, **Français** e **Deutsch** — cambio immediato senza perdere la sessione Telegram.
- **Streaming diretto TDLib (senza bot esterni)**:
  - Server HTTP locale su `127.0.0.1` (`TdLibStreamServer`) con supporto `Range` (`200`/`206`/`416`) e download progressivo a chunk da 1 MB.
  - `StreamProxyService` (`ForegroundService` silenzioso) per evitare che Android chiuda lo stream in background mentre si usa MPV/VLC.
  - Cache video limitata automaticamente a **2 GB** con svuotamento manuale da **`Menu`**.
- **Link streaming**: estrazione automatica di URL `http`/`https` da messaggi e `LinkPreview`.
- **Credenziali cifrate**: `API_ID` e `API_HASH` salvati con `AndroidKeyStore` (`AES/GCM/NoPadding` + `GCMParameterSpec`).

### Come ottenere `api_id` e `api_hash` da Telegram
Prima di usare l'app ti servono le tue credenziali personali Telegram API:
1. Vai su [https://my.telegram.org/apps](https://my.telegram.org/apps)
2. Accedi con il tuo numero di telefono Telegram (con prefisso internazionale, es. `+39...`)
3. Clicca su **"API development tools"**
4. Compila il modulo:
   - **App title**: `Telegram Stream TV`
   - **Short name**: `telestreamtv`
   - **Platform**: `Android`
   - **Description**: `Client Android TV personale per Telegram`
5. Clicca su **"Create application"**
6. Copia **`api_id`** (numero) e **`api_hash`** (stringa esadecimale da 32 caratteri) e conservali privatamente senza condividerli con nessuno

### Requisiti e Installazione
- Un dispositivo **Android TV** (`armeabi-v7a` o `arm64-v8a`)
- Credenziali `api_id` e `api_hash` personali da [my.telegram.org/apps](https://my.telegram.org/apps)
- **[mpv-android](https://f-droid.org/packages/is.xyz.mpv/)** (`is.xyz.mpv`) installato sulla TV (o VLC / MX Player)

### Note di sicurezza
- Non committare mai `api_id`, `api_hash`, numeri di telefono, codici o file `*.local.txt` / `local.properties` / `*.jks`.
- Il traffico HTTP in chiaro è consentito **solo** verso `127.0.0.1` / `localhost` (`network_security_config.xml`).
