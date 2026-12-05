# DeviceLab

DeviceLab is an Android app that discovers, connects to and controls a smart plug over Bluetooth Low Energy. It is built on the platform BLE APIs (no BLE library), so every part of the GATT conversation is visible in the code: scanning, connecting, reading and writing characteristics, notifications, and later reconnection, bonding and firmware updates. A second app, the **simulator**, turns an old Android phone into the smart plug.

## Milestones

| Milestone | Scope | Status |
|-----------|-------|--------|
| M1: connect and control | Scan by service UUID, connect, read and toggle the power state, live notifications | In progress |
| M2: robust connection | GATT operation queue with timeouts, MTU, firmware version, reconnection with backoff and jitter, error handling | Planned |
| M3: onboarding and pairing | Discover, bond, name and save a device; encrypted characteristic; bond loss | Planned |
| M4: OTA firmware update | Chunked transfer with progress, version and CRC32 validation, resume after disconnection | Planned |
| M5: Wi-Fi smart plugs | Local-network control of Tuya-based plugs and device, app and backend state sync | Planned |

## Hardware

| Role | Device | Android |
|------|--------|---------|
| Peripheral (simulated smart plug) | Huawei Mate 10 Lite | 8.0 (API 26) |
| Central (DeviceLab app) | Google Pixel 6 Pro | 12 or later |

## Run it

1. On the phone that plays the plug (Android 8.0 or later with BLE advertising): `./gradlew :simulator:installDebug`, open **DeviceLab Simulator** and tap **Start**.
2. On the other phone: `./gradlew :app:installDebug`, open **DeviceLab**, tap **Scan** and pick the plug.

The radio paths are checked by hand with the [M1 manual checklist](docs/testing/m1-manual-checklist.md).

## Stack

Kotlin 2, Fragments with XML layouts and ViewBinding, Dagger 2, Coroutines and Flow, multi-module Clean Architecture, unit tests in GitHub Actions.

## Design

- [Design](docs/superpowers/specs/2026-12-05-devicelab-ble-design.md)
- [M1 implementation plan](docs/superpowers/plans/2026-12-05-devicelab-m1-connect-and-control.md)
