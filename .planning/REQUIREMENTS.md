# Requirements — Telegram Stream TV

## Completati (v1.0)
- [x] **AUTH-01**: Fix decifratura `AES/GCM/NoPadding` in `ApiCredentialsStore` (`GCMParameterSpec`) per mantenere il login tra i riavvii.
- [x] **AUTH-02**: Fix UX login TV (`actionNext`, `nextFocusDown`, contrasto pulsanti, doppio `Back` anche su `AuthFragment`).
- [x] **CHAT-01**: Caricamento di tutte le chat (`Saved Messages` in cima in `Tutte`, fino a 200 chat) e rimozione filtro solo-video.
- [x] **CHAT-02**: Supporto cartelle Telegram reali nella barra laterale sinistra (`UpdateChatFolders` catturato in `TdLibClient`).
- [x] **CHAT-03**: Ricerca chat per nome, filtro chat (`All`/`With videos`/`With links`), refresh e svuotamento cache nel dialog `ChatsFilterDialogFragment` (`Cerca / Menu` o tasto `Menu`).
- [x] **LINK-01**: Estrazione URL `http`/`https` da messaggi e `LinkPreview`, deduplica (incluso trailing `/`) e filtro rumore `t.me`/`telegram.org`/`telegra.ph`.
- [x] **STREAM-01**: Streaming diretto locale TDLib (`TdLibStreamServer` su `127.0.0.1:0` con `Range`, chunk 1 MB, lock per `fileId` su file sparsi).
- [x] **STREAM-02**: Protezione processo da `lowmemorykiller` tramite `StreamProxyService` (`ForegroundService` `mediaPlayback` silenzioso).
- [x] **STREAM-03**: Rimozione dipendenza dal bot `@reaperfiletolinkbot` / `@FileToLinkV5Bot`.
- [x] **PLAY-01**: Menu su OK con `Play with MPV` (`is.xyz.mpv`), `Open with other player` (`Intent.createChooser`), `Details`, `Delete`.
- [x] **UI-01**: Restyling completo a 2 pannelli (cartelle a sinistra, chip chat orizzontali in alto, list view verticale compatta con badge `VIDEO`/`LINK`), tema dark blu-Telegram.
- [x] **UI-02**: Filtro rapido contenuti (`Tutti` / `Video` / `Link`) e ordinamento (`Recenti` / `A → Z` / `Z → A`).
- [x] **BRAND-01**: Rinomina in `Telegram Stream TV`, nuove icone launcher (`mdpi`–`xxxhdpi`) e banner TV 16:9 (`ic_banner_v2.png`).
