# Telegram Stream TV

Fork personale Android TV basato su [saieshshirodkar/Tele](https://github.com/saieshshirodkar/Tele), riprogettato per navigare **tutte le cartelle e chat Telegram**, estrarre **link streaming**, e riprodurre **file video Telegram direttamente via HTTP loopback (`127.0.0.1`)** con **mpv-android (`is.xyz.mpv`)** o player esterno — senza dipendenza da bot `file-to-link`.

## Architettura
- **UI custom a 2 pannelli** (`BrowseFragment`, `RecyclerView` + `ListAdapter` con `DiffUtil`):
  - **Sidebar sinistra**: cartelle Telegram (`Tutte` + cartelle reali via `UpdateChatFolders` catturato in `TdLibClient`).
  - **Corpo principale in alto**: strip orizzontale scorrevole di chip chat + pulsante `Cerca / Menu`.
  - **Corpo principale sotto**: filtri rapidi (`Tutti` / `Video` / `Link`), ordinamento (`Recenti` / `A → Z` / `Z → A`) e list view verticale compatta con badge `VIDEO` / `LINK`.
- **Streaming locale TDLib**:
  - `TdLibStreamServer` (`127.0.0.1:0`, supporto `Range` `200`/`206`/`416`, download progressivo a chunk da 1 MB, lock per `fileId` per file sparsi TDLib).
  - `StreamProxyService` (`ForegroundService` `mediaPlayback` silenzioso con auto-stop idle dopo 5 min) per proteggere lo stream da `lowmemorykiller` su TV Android con poca RAM.
  - Limite cache automatica **2 GB** (`OptimizeStorage`) + svuotamento manuale dal menu `Cerca / Menu`.
- **Estrazione link**: `LinkExtractor` estrae URL `http`/`https` da entità URL, `TextUrl`, `LinkPreview` e regex sul testo, deduplicando anche trailing `/` e filtrando domini di rumore (`t.me`, `telegram.org`, `telegra.ph`).
- **Sicurezza & persistenza**:
  - `ApiCredentialsStore` cifrato con `AndroidKeyStore` (`AES/GCM/NoPadding` + **`GCMParameterSpec(128, iv)`** su API 26+, corretto rispetto all'upstream).
  - `network_security_config.xml` limita cleartext HTTP al solo `127.0.0.1`/`localhost`.
- **Branding**: nome app `Telegram Stream TV`, icona *Minimal Paper Plane Play* (`mdpi`–`xxxhdpi`) e banner TV 16:9 (`640×360`).

## Target verificato
- Android TV 10 (API 29), `armeabi-v7a` (`192.168.1.106`).
- Build multi-ABI supportate: `armeabi-v7a`, `arm64-v8a`, `universal`.
- Dipendenza esterna consigliata: **mpv-android** (`is.xyz.mpv`).
