# State — Telegram Stream TV

- **Branch**: `feat/chats-links-streaming`
- **Base upstream**: `saieshshirodkar/Tele` @ `9b6116a`
- **Ultima build verificata**: `:app:testDebugUnitTest` (36/36 passati) + `:app:assembleDebug` (`BUILD SUCCESSFUL`)
- **Hardware verificato**: Android TV 10 (API 29, `armeabi-v7a`, `192.168.1.106:5555`)
  - Persistenza login tra riavvii: **OK** (`GCMParameterSpec`)
  - Cartelle reali (`Tutte`, `Personali`, `Serie`): **OK**
  - Streaming video diretto su `is.xyz.mpv` (con `StreamProxyService`): **OK**
  - Ordinamento (`Recenti` / `A → Z` / `Z → A`): **OK**
  - Icona e banner `Telegram Stream TV`: **OK**
- **Prossimo passo**: collegare il repository GitHub personale dell'utente (`origin`) ed eseguire `git push`.
