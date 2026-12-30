<div align="center">

<img src="docs/icon.svg" width="96" alt="">

# ProMemoria

### Private Erinnerungen mit echtem Alarm

[English](README.md) · **Deutsch**

[![Release](https://badgen.net/github/tag/JamDevLab/promemoria?label=release)](https://github.com/JamDevLab/promemoria/releases/latest)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-blue)](LICENSE)
[![CI](https://github.com/JamDevLab/promemoria/actions/workflows/ci.yml/badge.svg)](https://github.com/JamDevLab/promemoria/actions/workflows/ci.yml)

</div>

ProMemoria ist eine Android-App, die an Aufgaben und Medikamente erinnert, einmalig oder nach Plan. Sie klingelt wie ein Wecker und wiederholt sich bis zu 12-mal, wenn du nicht antwortest, auch nach einem Neustart. Auf dem Sperrbildschirm steht standardmäßig nur, dass etwas ansteht, aber nicht was.

<p>
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/1.png" width="200" alt="Heute">
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/2.png" width="200" alt="Alarm">
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/3.png" width="200" alt="Verlauf">
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/4.png" width="200" alt="Neue Erinnerung">
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/5.png" width="200" alt="Alle Einträge">
  <img src="fastlane/metadata/android/de-DE/images/phoneScreenshots/6.png" width="200" alt="Vorrat">
</p>

> **Hinweis:** ProMemoria ist eine Erinnerungshilfe und kein Medizinprodukt. Verlass dich bei wichtigen Medikamenten nicht allein darauf. Siehe [Haftungsausschluss](#haftungsausschluss).

## Funktionen

- **Zeitpläne**: einmalig, täglich, an Wochentagen, monatlich, jährlich oder alle n Tage, mit mehreren Uhrzeiten pro Tag.
- **Alarm oder Benachrichtigung**: Vollbild-Alarm oder einfache Benachrichtigung, alle paar Minuten wiederholt, bis du bestätigst, höchstens 12-mal. Ein Alarm klingelt jedes Mal bis zu 10 Minuten. Jede Erinnerung kann einen eigenen Ton haben oder nur vibrieren.
- **Medikamente**: Dosis, Vorrat mit Nachfüll-Warnung und „X Stunden nach Bestätigung wiederholen“.
- **Nur dieses Mal**: Tippe auf einen Eintrag, um ihn zu verschieben, auszulassen oder Uhrzeit, Dosis, Anzahl und Notiz zu ändern.
- **Pause**: setzt eine Erinnerung bis zu einem Datum aus, zum Beispiel im Urlaub.
- **Verlauf**: Quote, Serie und durchschnittliche Verspätung, eine durchsuchbare Liste aller Einträge und CSV-Export.
- **Vorlagen**: neue Erinnerungen mit eigenen Vorgaben und eigenen Feldern beginnen.
- **Widgets und Kurzbefehle**: drei Widgets für den Startbildschirm, dazu Kurzbefehle am App-Symbol.
- **Aussehen**: hell, dunkel oder wie das System, vier Farbvorgaben oder eine eigene Farbe.
- **Sprachen**: Deutsch und Englisch.

## Datenschutz

- Keine Internet-Berechtigung, kein Konto, keine Werbung, kein Tracking.
- Die Daten liegen im privaten Ordner der App und gehören nicht zur Cloud-Sicherung von Android. Sie verlassen das Handy nur, wenn du eine Datei exportierst oder mit der Android-Übertragung von Gerät zu Gerät umziehst.
- Auf dem Sperrbildschirm sind Erinnerungen standardmäßig verborgen. Du kannst jeder einen Ersatznamen geben oder sie offen anzeigen.

## Schnellstart

Benötigt Android 9 (API 28) oder neuer.

1. `ProMemoria-X.Y.Z.apk` aus dem [neuesten Release](https://github.com/JamDevLab/promemoria/releases/latest) laden und auf dem Handy öffnen. Android fragt einmal, ob Browser oder Dateimanager Apps installieren dürfen.
2. **Einstellungen → Zuverlässigkeit** öffnen, Fehlendes erlauben und den Testalarm auslösen.
3. Mit **+** die erste Erinnerung anlegen.

Wer den Download prüfen will, lädt `SHA256SUMS.txt` aus demselben Release und führt `sha256sum -c SHA256SUMS.txt` aus. Updates werden über die vorhandene App installiert, die Daten bleiben erhalten.

## Zuverlässige Alarme

Manche Hersteller (Xiaomi, Samsung, OnePlus und andere) beenden Hintergrund-Apps sehr aggressiv. Schalte die Akku-Optimierung für ProMemoria aus und löse den Testalarm auf deinem eigenen Gerät aus. Die Schritte pro Hersteller stehen auf [dontkillmyapp.com](https://dontkillmyapp.com).

Die App plant pro Erinnerung nur den nächsten Alarm, und zwar als exakten Alarm. Löst er aus, wird zuerst der folgende geplant und dann der Alarm angezeigt. Nach einem Neustart, einem App-Update oder einer Änderung von Uhr oder Zeitzone wird alles neu geplant, ebenso bei einer täglichen Prüfung um 00:05 Uhr.

## Entwicklung

Voraussetzungen: JDK 17 und das Android SDK (Plattform 36).

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Die APK liegt danach in `app/build/outputs/apk/debug/`.

### Screenshots und Grafiken

Die Screenshots entstehen auf der JVM aus Demo-Daten, ein Handy ist nicht nötig. Sie landen in `.tools/shots/` (Deutsch) und `.tools/shots/en/` (Englisch); die gewünschten nach `fastlane/metadata/android/` kopieren.

```sh
./gradlew testDebugUnitTest -Pscreenshots --tests '*DesignShotsTest*' --rerun
SHOTS_LANG=en ./gradlew testDebugUnitTest -Pscreenshots --tests '*DesignShotsTest*' --rerun
node tools/make-social.mjs   # docs/social-preview.png, braucht Node 22 und Chrome
```

### Veröffentlichen

1. `versionCode` und `versionName` in `app/build.gradle.kts` erhöhen, den Abschnitt in beiden Changelogs nach der Version benennen und `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` anlegen.
2. Den Tag `vX.Y.Z` pushen. Der Release-Workflow führt die Tests aus, signiert die APK und veröffentlicht sie mit Prüfsummen und dem Changelog-Abschnitt.

Der Workflow braucht die Repository-Secrets `SIGNING_KEYSTORE_BASE64` und `SIGNING_STORE_PASSWORD`. Lokale Release-Builds lesen `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) und nutzen ohne diese Datei den Debug-Schlüssel.

## Mitwirken

Issues und Pull Requests sind willkommen, siehe [CONTRIBUTING.md](CONTRIBUTING.md). Sicherheitslücken bitte privat melden, wie in [SECURITY.md](SECURITY.md) beschrieben.

## KI-Unterstützung

Dieses Projekt wurde mit Hilfe von KI-Werkzeugen (Claude von Anthropic) entwickelt. Anforderungen, Designentscheidungen sowie Prüfung und Test der Ergebnisse liegen beim Maintainer.

Der Code ist durch automatische Tests abgedeckt (`./gradlew testDebugUnitTest`), aber nicht unabhängig geprüft. Prüfe ihn selbst oder lass ihn prüfen, bevor du ihn für wichtige Medikamente nutzt. Fehler bitte als Issue, Sicherheitslücken privat melden (siehe [SECURITY.md](SECURITY.md)).

## Lizenz

ProMemoria steht unter der [Apache License 2.0](LICENSE) (Apache-2.0). Copyright (C) 2026 JamDevLab. Fremde Komponenten: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

### Haftungsausschluss

Die Software wird ohne Gewähr bereitgestellt (Apache-2.0, Abschnitte 7 und 8). ProMemoria ist kein Medizinprodukt und gibt keine medizinische Beratung. Ein Alarm kann ausbleiben, zum Beispiel bei leerem Akku, ausgeschaltetem Handy oder wenn das System die App beendet. Halte dich an die Angaben von Arztpraxis oder Apotheke und nutze für Medikamente, die du nicht verpassen darfst, eine zweite Erinnerung.
