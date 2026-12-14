# Changelog

[English](CHANGELOG.md) · [Русский](CHANGELOG.ru.md)

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Read the release history offline in English or Russian from About.
- On Android 10 and later, you can turn on automatic downloads over unmetered connections. Save the verified APK to Downloads when you’re ready to install it.

### Changed

- Automatic update checks follow your selected channel. Dev checks every two hours, Beta every six hours and Stable once a day. Android may defer a check.

## [0.3.0] - 2026-12-13

### Added

- Choose Stable, Beta or Dev in Settings → About. Check GitHub manually or once a day and turn notifications on or off. Only you can start an installation.
- See a badge for installed Dev and Beta builds. Stable has no badge.
- Copy the app version and build number from About. The feedback email subject also includes both.

### Changed

- Official builds now share a dedicated signing certificate. If you use an older build with a different signature, export your data and verify the backup on another device before switching. See the [migration guide](README.md#moving-from-021-or-a-debug-build).

### Fixed

- Use natural wording for recorded fouls and a gender-neutral question for the maniac at night.
- Disabled system backup and restore for Consigliere on Android 8–11. Use in-app export and import to move the archive.

## [0.2.1] - 2026-11-11

This is the first tagged release; earlier history is not listed here. No change to the
app's behaviour is claimed.
