# Telegram Stream TV

Client Android TV personale basato su [saieshshirodkar/Tele](https://github.com/saieshshirodkar/Tele), riprogettato per navigare tutte le cartelle e chat Telegram, estrarre link streaming e riprodurre file video Telegram in streaming diretto locale con **mpv-android (`is.xyz.mpv`)** o altri player Android.

## Funzionalità principali

- **Layout TV a 2 pannelli** (tema dark blu-Telegram):
  - **Barra sinistra**: cartelle Telegram (`Tutte` + cartelle reali dell'account).
  - **Corpo principale in alto**: strip orizzontale scorrevole di chip chat + pulsante **`Cerca / Menu`** (accessibile anche con il tasto `Menu` del telecomando).
  - **Corpo principale sotto**: filtri rapidi (**`Tutti` / `Video` / `Link`**), ordinamento (**`Recenti` / `A → Z` / `Z → A`**) e **list view verticale** compatta con badge `VIDEO` / `LINK`.
- **Streaming diretto TDLib (senza bot esterni)**:
  - Server HTTP locale su `127.0.0.1` (`TdLibStreamServer`) con supporto `Range` (`200`/`206`/`416`) e download progressivo a chunk da 1 MB.
  - `StreamProxyService` (`ForegroundService` `mediaPlayback` silenzioso) per evitare che Android termini lo stream in background mentre si usa MPV/VLC.
  - Cache video limitata automaticamente a **2 GB** con svuotamento manuale da `Cerca / Menu`.
- **Link streaming**: estrazione automatica di URL `http`/`https` da messaggi e `LinkPreview`.
- **Selettore player su OK**: `Play with MPV` (`is.xyz.mpv`), `Open with other player` (`Intent.createChooser`), `Details`, `Delete`.
- **Credenziali cifrate**: `API_ID` e `API_HASH` salvati con `AndroidKeyStore` (`AES/GCM/NoPadding` + `GCMParameterSpec`).

## Requisiti

- Un dispositivo **Android TV** (`armeabi-v7a` o `arm64-v8a`)
- Un account Telegram e le proprie credenziali da [my.telegram.org/apps](https://my.telegram.org/apps) (`api_id` e `api_hash`)
- **[mpv-android](https://f-droid.org/packages/is.xyz.mpv/)** (`is.xyz.mpv`) installato sulla TV (oppure VLC / MX Player)

## Build locale (Windows / Linux)

```powershell
# Test unitari + APK debug multi-ABI (armeabi-v7a, arm64-v8a, universal)
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
```

Gli APK vengono generati in `app/build/outputs/apk/debug/`.

## Installazione via ADB

```powershell
adb connect <TV_IP>
adb install -r app\build\outputs\apk\debug\app-armeabi-v7a-debug.apk
```

## Note di sicurezza

- Non committare mai `api_id`, `api_hash`, numeri di telefono, codici o file `*.local.txt` / `local.properties` / `*.jks`.
- Il traffico HTTP in chiaro è consentito **solo** verso `127.0.0.1` / `localhost` (`network_security_config.xml`).
