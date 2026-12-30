# Changelog

[English](CHANGELOG.md) · **Deutsch**

Alle wichtigen Änderungen stehen hier. Das Format folgt [Keep a Changelog](https://keepachangelog.com/de/1.1.0/), die Versionsnummern folgen [Semantic Versioning](https://semver.org/lang/de/).

## [Unreleased]

## [0.1.2] - 2026-12-30

### Behoben

- Eine Dosis, die beim Wechsel der Zeitzone noch offen ist, klingelt nicht noch einmal zur neuen Ortszeit. Die Antwort zählt für die geplante Zeit und nicht mehr als Extra.

## [0.1.1] - 2026-12-30

### Behoben

- Eine Dosis, die bei ausgeschaltetem Handy verpasst wurde, klingelt jetzt auch dann, wenn eine frühere Dosis derselben Erinnerung noch offen ist.
- Verschobene Dosen und Wiederholungen werden neu geplant, wenn du die App nach „Beenden erzwingen“ öffnest. Vorher blieben sie stumm.
- Eine Sicherung mit beschädigter Vorlage ersetzt nicht mehr Erinnerungen und Verlauf, bevor der Import abbricht. Ungültige Einstellungen in einer Sicherung werden übersprungen.
- Schlägt ein Import oder CSV-Export fehl, steht dort nicht mehr „Sicherung fehlgeschlagen“, sondern was fehlgeschlagen ist.
- App und Beschreibungen nennen jetzt die Grenzen: Eine Meldung wiederholt sich höchstens 12-mal, und ein Alarm klingelt jedes Mal bis zu 10 Minuten.

## [0.1.0] - 2026-12-30

Erste öffentliche Version.

### Neu

- Erinnerungen für Aufgaben und Medikamente: einmalig, täglich, an Wochentagen, monatlich, jährlich oder alle n Tage, Wochen oder Monate, mit mehreren Uhrzeiten pro Tag und Enddatum auf Wunsch.
- Vollbild-Alarm oder einfache Benachrichtigung, wiederholt bis zur Bestätigung, mit Hochstufung von Benachrichtigung zu Alarm. Eigener Ton pro Erinnerung oder nur Vibration.
- Alarme werden nach Neustart, App-Update und Änderung von Uhr oder Zeitzone neu geplant. Die Seite „Zuverlässigkeit“ zeigt fehlende Berechtigungen und hat einen Testalarm.
- Medikamente: Dosis, Vorrat mit Nachfüll-Warnung und Packungsgrößen, nächste Einnahme eine feste Zahl von Stunden nach der Bestätigung.
- Einzelne Einträge lassen sich verschieben, auslassen oder ändern (Uhrzeit, Dosis, Anzahl, Notiz); Extra-Einträge zählen für den Vorrat, aber nicht für die Quote.
- Pause bis zu einem Datum, Archiv und „Neu starten“ für beendete Erinnerungen.
- Verlauf mit Quote, Serie, durchschnittlicher Verspätung und Monatsansicht, durchsuchbare Liste aller Einträge und CSV-Export.
- Vorlagen mit eigenen Feldern und fertigen Beispielen wie Geburtstag, TÜV und Termin.
- Drei Startbildschirm-Widgets und App-Kurzbefehle.
- Der Sperrbildschirm zeigt standardmäßig keine Details; Ersatzname pro Erinnerung.
- Sicherung von Erinnerungen, Verlauf, Vorlagen und Einstellungen in eine JSON-Datei, mit Import.
- Helles, dunkles und System-Design mit Farbvorgaben oder eigener Farbe, Unterstützung für Bildschirmleser, Deutsch und Englisch.

[Unreleased]: https://github.com/JamDevLab/promemoria/compare/v0.1.2...HEAD
[0.1.2]: https://github.com/JamDevLab/promemoria/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/JamDevLab/promemoria/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/JamDevLab/promemoria/releases/tag/v0.1.0
