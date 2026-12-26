# GN Shield Reminder

Android-App (Kotlin, ab Android 10), die jeden Abend daran erinnert, den Schild zu aktivieren.

**Download:** [Neueste Version (APK)](https://github.com/FabiGitAccount/GN-Shield-Reminder/releases/latest)

> Kostenloses Hobbyprojekt, Nutzung auf eigene Gefahr. Erinnerungen können ausfallen, zum Beispiel bei
> leerem Akku. Verlass dich nicht allein auf die App. Es gilt die [Lizenz](LICENSE).

| Zeit | Was passiert |
| --- | --- |
| 22:00 | Benachrichtigung „Schild aktivieren!“ mit Knopf **Schild ist aktiv** |
| 22:30 | Erinnert noch einmal mit Ton (Abstand einstellbar, Standard 30 Minuten) |
| 23:00 | Klingelt wie ein Anruf, falls noch nicht bestätigt: Vollbild, volle Wecker-Lautstärke, Vibration, bis zu 2 Minuten |
| danach | Klingelt alle 15 Minuten erneut, auch nach Mitternacht, bis bestätigt wird |

Bestätigen geht in der Benachrichtigung, im Anrufbildschirm oder jederzeit in der App.
Aus Versehen bestätigt? In der App auf **Rückgängig** tippen, dann läuft die Erinnerung weiter.
**Später** beendet nur das aktuelle Klingeln. Wegwischen zählt nicht als Bestätigung:
Die Benachrichtigung kommt lautlos zurück, bis bestätigt wird.

In der App unter **Einstellungen** änderbar: Uhrzeit der ersten Erinnerung, Beginn der Anrufe und Abstand der
Zwischenerinnerungen (auch „aus“). Die 15 Minuten zwischen den Anrufen sind fest. Die Tabelle zeigt
die Standardwerte.

## Lokal mit VS Code

1. Einmalig: `Strg+Umschalt+P` → **Tasks: Run Task** → **Android: Einrichten (einmalig)**.
   Lädt JDK 17 und Android SDK; die Google-Lizenzen mit `y` bestätigen. Danach VS Code neu starten.
2. Bauen: `Strg+Umschalt+B`. Die APK liegt in `app/build/outputs/apk/debug/`.
3. Installieren: am Handy *Entwickleroptionen → USB-Debugging* einschalten, per USB anschließen,
   dann den Task **Android: Auf Handy installieren** starten. Die App öffnet sich danach von selbst.

## Mit GitHub

Voraussetzung ist Git (`winget install Git.Git`, danach VS Code neu starten). Zum Hochladen in VS Code:
*Quellcodeverwaltung → Auf GitHub veröffentlichen*.

Jeder Push auf `main` baut die App: **Actions** → letzter Lauf → Artefakt `GN-Shield-Reminder`.
Ein Tag wie `v1.0` erzeugt zusätzlich ein Release mit der APK zum direkten Herunterladen.

Ohne weitere Einrichtung signiert GitHub jeden Build mit einem anderen Schlüssel. Android verlangt
dann vor jedem Update eine Deinstallation. So nutzt GitHub deinen lokalen Schlüssel
(nach dem ersten lokalen Build in PowerShell):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\.android\debug.keystore")) | Set-Clipboard
```

Den Inhalt im Repository unter *Settings → Secrets and variables → Actions* als
`DEBUG_KEYSTORE_BASE64` speichern.

## Nach der Installation

- App einmal öffnen und Benachrichtigungen erlauben. Fehlt eine Berechtigung, zeigt die App einen ⚠-Knopf.
- Unter **Einstellungen** auf **Testanruf** drücken und das Handy sperren, um Ton und Lautstärke zu prüfen.
- Bei Samsung, Xiaomi, Huawei u. a.: Akku-Optimierung für die App ausschalten („Nicht eingeschränkt“).
- „Beenden erzwingen“ in den Einstellungen löscht alle Alarme, bis die App wieder geöffnet wird.
- „Nicht stören“ muss Wecker zulassen (Standard). Bei „Totale Stille“ bleibt der Ton aus.

## Selbst prüfen, dass nichts Schädliches drin ist

- **Kein Internetzugriff:** Die App fordert die Berechtigung `INTERNET` nicht an und kann daher selbst
  keine Netzwerkverbindung öffnen. Jeder Build bricht ab, falls sie doch auftaucht. Alle Berechtigungen stehen
  im [Manifest](app/src/main/AndroidManifest.xml).
- **Kein fremder Code:** Die App bindet außer der Kotlin-Standardbibliothek keine Bibliotheken ein.
- **Aus diesem Quellcode gebaut:** GitHub baut die APK und signiert einen Herkunftsnachweis. Prüfen mit der
  [GitHub CLI](https://cli.github.com):

  ```
  gh attestation verify GN-Shield-Reminder.apk --repo FabiGitAccount/GN-Shield-Reminder
  ```

- **Prüfsumme:** Die SHA-256-Summe liegt bei jedem Release als eigene Datei.

## Lizenz

Kein Open Source: Ansehen, prüfen, unverändert kompilieren und privat nutzen ist erlaubt. Ändern und
Weitergeben nur mit Zustimmung. Einzelheiten in der [Lizenz](LICENSE).
