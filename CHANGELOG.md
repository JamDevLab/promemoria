# Changelog

**English** · [Deutsch](CHANGELOG.de.md)

All notable changes are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.2] - 2026-12-30

### Fixed

- A dose that is still open when the time zone changes no longer rings a second time at the new local time, and its answer goes to the planned time instead of counting as an extra.

## [0.1.1] - 2026-12-30

### Fixed

- A dose that was missed while the phone was off now rings even if an earlier dose of the same reminder is still open.
- Postponed doses and repeats are planned again when the app opens after "Force stop". Before, they stayed silent.
- A backup with a damaged template no longer replaces reminders and history before the import fails. Invalid settings in a backup are skipped.
- A failed import or CSV export no longer shows "Backup failed" but says what failed.
- The app and its descriptions now state the limits: an alert repeats at most 12 times, and an alarm sounds for up to 10 minutes each time.

## [0.1.0] - 2026-12-30

First public release.

### Added

- Reminders for tasks and medication: one-off, daily, on weekdays, monthly, yearly or every n days, weeks or months, with several times per day and an optional end date.
- Full-screen alarm or plain notification, repeated until confirmed, with escalation from notification to alarm. Own sound per reminder, or vibration only.
- Alarms are planned again after a reboot, an app update and a change of clock or time zone. The Reliability page shows missing permissions and has a test alarm.
- Medication: dose, stock with refill warning and pack sizes, next dose a set number of hours after confirmation.
- Single entries can be postponed, skipped or changed (time, dose, amount, note); extra entries count for the stock but not for the rate.
- Pause until a date, archive, and "Use again" for finished reminders.
- History with rate, streak, average delay and month view, a searchable list of all entries, and CSV export.
- Templates with custom fields and ready-made examples such as birthday, car inspection and appointment.
- Three home screen widgets and launcher shortcuts.
- Lock screen shows no details by default; cover name per reminder.
- Backup of reminders, history, templates and settings to a JSON file, with import.
- Light, dark and system theme with preset or own colors, screen reader support, English and German.

[Unreleased]: https://github.com/JamDevLab/promemoria/compare/v0.1.2...HEAD
[0.1.2]: https://github.com/JamDevLab/promemoria/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/JamDevLab/promemoria/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/JamDevLab/promemoria/releases/tag/v0.1.0
