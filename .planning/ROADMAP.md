# Roadmap — Telegram Stream TV

## Phase 1 — Core Streaming & Link Extraction (Done)
- Rimozione bot file-to-link
- `TdLibStreamServer` loopback HTTP con `Range` e cache 2 GB
- `StreamProxyService` ForegroundService anti-LMK
- `LinkExtractor` + `MediaMapper.mapMessageAll` + test unitari JVM

## Phase 2 — Two-Panel TV Redesign & Folders (Done)
- Layout custom 2 pannelli (`fragment_browse.xml`)
- Cartelle Telegram reali in sidebar sinistra (`UpdateChatFolders` in `TdLibClient`)
- Chip chat orizzontali + list view contenuti con badge `VIDEO`/`LINK`
- Filtri contenuti (`Tutti`/`Video`/`Link`) e ordinamento (`Recenti`/`A → Z`/`Z → A`)
- Tema scuro blu-Telegram

## Phase 3 — Branding & Personal Release Prep (In Progress)
- [x] Rinomina in `Telegram Stream TV`
- [x] Nuove icone *Minimal Paper Plane Play* e banner TV 16:9
- [x] Documentazione GSD (`.planning/`) e `README.md`
- [ ] Configurare repository personale GitHub (`git remote`) e push
- [ ] Opzionale: generare keystore personale e build `release` firmata (R8 attivo)
