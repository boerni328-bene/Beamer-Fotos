# Beamer-Fotos – Übergabe (einzige Datei, wird laufend überschrieben)

Stand: 11.12.2026 · `main` = Version 0.17.0 (versionCode 27) · Regeln und Code-Aufbau in `CLAUDE.md`, Verlauf in Git und `CHANGELOG.md`.

## Projekt in drei Sätzen
Beamer-Fotos: Android-TV-App (Kotlin, Compose, `com.beamerfotos.app`, ab Android 9) für den XGIMI MoGo 4 Laser. Handys senden Fotos, Videos und Musik per QR-Code über eine Browser-Seite an einen kleinen Webserver in der App; die App zeigt sie als Diashow, spielt Musik und Radio. Repository `boerni328-bene/Beamer-Fotos` (öffentlich), Build nur über GitHub Actions, Installation über die App „Downloader“.

## Stand
- Vom Inhaber geprüft: bis 0.7.0 („Alles klappt“). 0.8.1: Musik-Auswahl in Edge scheiterte an der fehlenden Mikrofon-Berechtigung von Edge; der Inhaber hat sie erteilt, das Problem ist erledigt.
- Ungeprüft auf dem Beamer: 0.7.1, 0.8.0, 0.8.2, 0.9.0, 0.10.0 (alle Builds grün, APKs in `apk\`).
- 0.8.0: Bilderrahmen (Leerlauf in `App()`, `startWithShow`, `Clock`), Fortsetzen (`resumeKey`, `saveResume`), Favoriten und Ausblenden (Prefs-Sets), Duplikate per SHA-256.
- 0.8.2, USB-Speicher:
  - `PhotoStore.locations()` über `StorageManager.storageVolumes`. Ab API 30 Fotos in `<Stick>/Pictures/Beamer-Fotos` und Musik in `<Stick>/Music/Beamer-Fotos` (`Location.musicRoot`, `PUBLIC_FOLDER`), sonst `Android/data`.
  - MediaLibrary und MusicLibrary blenden diese Pfade aus. Temp-Dateien behalten die Endung (`.<n>.part.jpg`), da FUSE nur passende Typen erlaubt.
  - `moveAllTo` (Einstellungen „Alle Fotos und Musik verschieben nach …“), `moveMusic`/`deleteMusic` (Musikseite). `storageReport()` zeigt in den Einstellungen, was Android meldet, falls der Stick fehlt.
  - Risiko: Schreibrechte auf dem Stick (FUSE). Falls es scheitert, wäre die Alternative MediaStore-Insert oder SAF.
- 0.9.0:
  - `data/Layouts` (getestet): Einstellung „Fotos je Bild“ (`Layout.SINGLE/PAIRS/COLLAGE`, Pref „anordnung“). Paare nur bei zwei Hochformaten (`ImageLoader.isPortrait`, Kopf + EXIF, gemerkt), Collage bis 4, Videos allein.
  - In der Diashow `groupAt`/`groupFrom`, `previousGroup`, `drawGroup` und `drawPhoto(area)`. Zoom und Drehen nur bei einzelnen Fotos. Mehrfachbilder bleiben 1,5× so lange stehen. LRU der großen Bilder 10.
  - `data/Timeline` (getestet), `ui/TimelineScreen`: Schlüssel „zeit:JJJJ“, „zeit:JJJJ-MM“, „heute“ als Diashow-Quelle. Startseite: „Zeitleiste“ und „Heute vor x Jahren“.
- 0.10.0:
  - Handy-Fernbedienung: `RemoteCommand` ist jetzt ein sealed interface (`GoTo`, `ZoomTo`). `UploadServer.show` (`ShowState`) wird von der Diashow gesetzt.
  - Endpunkte `/api/show`, `/api/thumb?i=` (JPEG aus dem Vorschau-Cache, `ImageLoader.thumbJpeg`), `/api/stations`; Befehle `goto`, `zoom`, `station`.
  - Handy-Seite: Bildleiste (40 um das aktuelle Foto), Fingerzoom-Vorschau (16:9, Verschiebung als Anteil wie `pan`), Senderknöpfe, Abfrage alle 2,5 s.
  - „Schnell senden“ (Handy-Seite, localStorage „fastSend“, ab Werk aus): JPG/PNG/WebP mit langer Seite > 3840 werden per Canvas auf 3840 verkleinert (JPEG 0,92). Das EXIF-Datum liest `exifDate()` aus; der Server schreibt es als `exifdate` per ExifInterface zurück.
  - Am PC mit dem Testserver geprüft (`scratchpad/mock.ps1`, Port 8765, Code test42), auf Handy und Beamer noch nicht.

## Entscheidungen (Inhaber)
- 26.11.: QR-Code und Browser, keine Handy-App; Aufbau wie Tabletten-Checker; Repository öffentlich.
- 27.11.:
  - „Medien lesen“ ist freigegeben. Musik nur in der App. Trennung nach Handy im Album.
  - Ideen 1, 2, 4, 5, 6, 8, 10 umgesetzt; 7 nur als Schalter, ab Werk aus.
  - 0.9.0 und 0.10.0 ohne Rückfrage gebaut.
  - Alles wahlweise auf dem USB-Stick; gesendete Musik löschen und verschieben.

## Offen / nächste Schritte
0000000. **Offen:** In `build.yml` hat „Herkunftsnachweis anlegen“ vorübergehend `continue-on-error: true` (Sigstore-Störung 11.12.2026, Freigabe Projektinhaber). Wieder entfernen, sobald der Nachweis zuverlässig läuft; Releases ohne Nachweis: siehe GitHub-Laufprotokoll.
0000000. **0.17.0 (ungeprüft):** `EVERYTHING = "alles"` als albumKey (eigene + Medien, distinct); `Order.toggleRandom()` (RANDOM ↔ CAPTURED), Knopf auf Startseite und im Diashow-Menü; Liste wird bei Wechsel von Inhalt oder Reihenfolge neu aufgebaut. Sigstore-Herkunftsnachweis lieferte am 11.12. mehrfach 500 – ggf. Lauf mit `gh run rerun --failed` wiederholen.
000000. **0.16.0:** HomeScreen: Menü als senkrechte Spalte (250 dp, verticalScroll), Knopf „Beenden“; BackHandler auf der Startseite zeigt ConfirmDialog (jetzt mit `cancel`/`confirmIcon`), „Ja, beenden“ → `Activity.finish()`. Release 0.15.0 scheiterte zweimal am Sigstore-Herkunftsnachweis (500), daher nur 0.16.0.
00000. **0.15.0 (nicht veröffentlicht):** Randleiste: `yearFolders()` in BrowseScreen baut virtuelle Alben je Aufnahmejahr (Location-ID „jahre“, ohne Doppelte, `captured > 0`) vor den echten Ordnern; Diashow über `Timeline.yearKey` (`playKey`). Aus der Diashow geöffnet, wird der echte Ordner gewählt.
0000. **0.14.0:** `Content` (ALL/PHOTOS/VIDEOS, Pref „inhalt“) filtert die Diashow-Quelle; Wechsel baut die Liste neu (`contentShown`). Video-Standbild: `METADATA_KEY_VIDEO_ROTATION` beachtet (Hochformat-Videos waren gestaucht), Video-Vorschauen mit Suffix „_v2“ neu. Fehlermeldung nennt Formate (`ui/VideoFormats` per MediaExtractor + `errorCodeName`). Offen: Verzerrung beim Abspielen selbst nicht belegt; nicht abspielbare Formate je nach Meldung ggf. mit FFmpeg-Ton (Jellyfin media3-ffmpeg-decoder) oder libVLC lösen – größere Entscheidung, vorher fragen.
000. **0.13.2:** Randleiste ◀ = erste Zeile, ▶ = letzte (`targetIndex` + `jump`), Vollbild jetzt mit OK lang (vorher ▶); `FullViewKeys` reagiert nur auf OK ohne Wiederholung. **0.13.1:** OK lang (Tastenwiederholung, `repeatCount > 0`) in der Diashow öffnet `Screen.Browse`; OK kurz wirkt beim Loslassen und nur, wenn das Drücken hier begann (`ok`-Array). BrowseScreen ignoriert OK, bis es neu gedrückt wird (`okArmed`). 0.13.0 vom Inhaber geprüft: „funktioniert super“.
00. **0.13.0:** Inhaber meldete Absturz beim Zurückschalten (Ursache vermutlich `Layouts.previousStart`, simulierte von 0 an mit Dateiköpfen im Hauptthread → ANR; jetzt nur `BACK_WINDOW` = 12, getestet). Falls er bei „Ein Foto“ auftrat: Bericht unter Einstellungen → „Letzter Absturz“ erbitten. Neu `ui/BrowseScreen` (`Screen.Browse(startKey)`): Randleiste 380 dp mit Ordnern (eigene Alben + MediaLibrary) und Fotos, `BigPhoto` zeigt Vorschau sofort, scharf nach 250 ms; ▶ Vollbild (`FullViewKeys`); OK → `Screen.Show(album, foto)` ersetzt eine darunterliegende Diashow. Einstieg: Startseite „Durchsuchen“, Diashow-Menü „Ordner“.
0a. **0.12.1 (ungeprüft): kein Dunkel beim Weiterschalten.** `currentReady` in der Diashow: `goTo` startet keinen Übergang mehr, ein `LaunchedEffect(index, imagesReady)` blendet erst ein, wenn alle Bilder der Gruppe geladen sind (sonst nach 6 s); `p` gilt bis dahin als 0, das vorige Bild bleibt stehen; Timer zählt erst ab `currentReady`; Vorabladen auch des vorigen Fotos (nur Einzelfotos). Risiko: `Layouts.previousStart` bei Paaren/Collagen simuliert von 0 an (liest bei Tausenden Fotos viele Dateiköpfe im Hauptthread).
0. **0.12.0 (ungeprüft), Absturz bei einigen Tausend Fotos vom USB-Stick beim Vor- und Zurückblättern.** Ursache nicht belegt (kein Protokoll), vermutet: Panoramen bzw. sehr große Fotos wurden mit `setTargetSampleSize` kaum verkleinert, dadurch Speicher voll oder „Canvas: bitmap too large“. Geändert: `data/Sizes.target` (getestet) mit `setTargetSize` (lange Seite ≤ 2× Bildschirm, ≤ 4096), `fulls`-LRU nach KB (80 MB), `ImageLoader.trim` bei `onTrimMemory`, `largeHeap`. Neu: `data/CrashLog` schreibt Absturzursachen nach `files/absturz.txt`, die Einstellungen zeigen sie unter „Letzter Absturz“. Stürzt es weiter ab, den Inhaber um ein Foto dieses Berichts bitten.
1. **Beamer-Fotos PC** (`pc/`, eigener Commit am 10.12.): PowerShell-Start (`Beamer-Fotos PC starten.cmd` → `Beamer-Fotos-PC.ps1`), Server in `PcServer.cs` (Add-Type, TcpListener Port 8080–8099, Code in `%APPDATA%\Beamer-Fotos-PC\einstellungen.txt`). Seiten: `pc.html` (nur localhost: QR, Ordnerwahl per FolderBrowserDialog, Liste), `handy.html` (Upload per PUT, Unterordner, mtime). `qr.js` (eigener Erzeuger, Byte-Modus, M, Version 1–10) mit eigener Rücklese-Prüfung im Browser bestanden; mit einer echten Handy-Kamera noch nicht geprüft. Am PC getestet: Upload, Unterordner, Duplikat, Namenskonflikt „(2)“, Pfadangriff abgewehrt, Datei-Datum.
2. Noch ungeprüft auf dem Beamer: Fingerzoom und „Schnell senden“ vom iPhone, AVI/MKV-Videos.
3. Risiken: viele Fotos in `ShowState` (Liste wird bei jedem Wechsel kopiert), PlayerView mit Compose-Einblendungen.
4. Erledigt: USB-Stick nur mit exFAT/FAT32 beschreibbar (0.10.2); Bildeinstellung je Foto (0.11.0, geprüft); Lizenz GPL-3.0.
