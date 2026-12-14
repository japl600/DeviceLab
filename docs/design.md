# DeviceLab design

DeviceLab shows how an Android app discovers, controls, pairs with and updates a connected
device over Bluetooth Low Energy, using only the platform BLE APIs.

## Hardware

| Role | Device | Android |
|------|--------|---------|
| Peripheral (simulated smart plug) | Huawei Mate 10 Lite | 8.0 (API 26) |
| Central (DeviceLab app) | Google Pixel 6 Pro | 12 or later |

An ESP32 may replace the phone that plays the plug later, so the GATT contract must not
depend on Android-only behavior.

## Milestones

**M1: connect and control.**
The simulator advertises a connectable "smart plug" with a custom service. DeviceLab scans
filtered by that service UUID, lists the results with RSSI, connects, discovers services,
reads the power state, toggles it with a write, and receives notifications when the state
changes on the simulator. The UI shows the connection state.

**M2: robust connection.**
One GATT operation at a time through a queue, with a timeout per operation. MTU request
after connecting. Firmware version read from the standard Device Information Service.
Automatic reconnection with exponential backoff and jitter after an unexpected link loss;
no reconnection after a user-initiated disconnect. Explicit handling of common failures
(status 133, operation timeouts, Bluetooth turned off, permissions revoked).

**M3: onboarding and pairing.**
Discover, pair (bond), name and save a device. A configuration characteristic that requires
an encrypted link, so writing it triggers bonding. Known devices are persisted and
reconnected from a "My devices" screen. A known device must be recognized across address
changes: an Android peripheral advertises under a new random address each time it starts
(seen during M1 testing), so a stored address alone goes stale; bonding gives the identity
that resolves it. Bond loss is handled (the device was unpaired on either side).
Wi-Fi provisioning, as a camera does during setup: DeviceLab sends a network name and
password over the encrypted link and shows the result the device reports (connecting,
connected or wrong password). The simulator only models these answers and never joins a
network.

**M4: OTA firmware update.**
A custom, chunked update protocol. DeviceLab sends a firmware image and shows progress;
the simulator validates size, version and CRC32 before "installing" it and reporting the
new firmware version. After a disconnection the transfer resumes from the last
acknowledged offset; a CRC mismatch or an older version is rejected with an error. The
simulator can inject failures (drop the link mid-transfer, corrupt a chunk, reject the
version).

**M5: Wi-Fi smart plugs (separate design, later).**
Local-network control of Tuya-based plugs, and device, app and backend state sync.

## Out of scope

- Matter, Thread, mesh networking and iOS.
- Real device firmware: the simulator only models the behavior.
- Nordic DFU: the peripheral is not Nordic hardware, so the OTA protocol is custom.
- Security beyond BLE bonding and encrypted characteristics.

## Constraints

- Kotlin 2, `minSdk` 26 for both apps.
- Permissions differ by version: API 26–30 needs location permission (and location
  services on) to scan; API 31+ needs `BLUETOOTH_SCAN` (with `neverForLocation`) and
  `BLUETOOTH_CONNECT`, and the simulator needs `BLUETOOTH_ADVERTISE`.
- Aggressive OEM skins kill background apps, so the simulator's GATT server and advertiser
  run in a foreground service.
- BLE does not work on the emulator. Unit tests cover everything that does not touch the
  radio; the radio paths have a [manual checklist](testing/m1-manual-checklist.md).

## Approaches considered

- **Two apps on the platform BLE APIs (chosen).** The simulator uses `BluetoothGattServer`
  and `BluetoothLeAdvertiser`; DeviceLab uses `BluetoothLeScanner` and `BluetoothGatt`,
  wrapped in coroutines and Flow. A shared module holds the contract. Every part of the
  GATT conversation stays visible in the code.
- A BLE library on the central side: faster to build, but it hides the callbacks, the
  operation queue and the failure handling this project is about.
- No simulator app, only a peripheral configured in nRF Connect: fastest to start, but it
  cannot simulate state changes or OTA.

## Architecture

DeviceLab uses a single Activity, Fragments with XML layouts and ViewBinding, the
Navigation component, ViewModels exposing `StateFlow`, Dagger 2 and Coroutines / Flow, in
a multi-module Clean Architecture.

| Module | Kind | Contents |
|--------|------|----------|
| `:protocol` | Kotlin/JVM | UUIDs and payload encoding, shared by both apps. |
| `:core:domain` | Kotlin/JVM | Models, repository interfaces, use cases. |
| `:core:ble` | Android library | Scanner as a `callbackFlow`; a GATT client that turns `BluetoothGattCallback` into suspend functions and flows, one operation at a time with timeouts. |
| `:core:data` | Android library | Repository implementations. |
| `:core:testing` | Kotlin/JVM | Test fakes and rules. |
| `:feature:scan` | Android library | Scan and device list. |
| `:feature:device` | Android library | Device control. |
| `:app` | Application | Activity, navigation graph, Dagger `AppComponent` with one subcomponent per feature. |
| `:simulator` | Application | Foreground service with the GATT server and advertiser, and a small screen with the power switch and an event log. |

The simulator is a test tool and uses manual dependency injection.

DeviceLab keeps the BLE connection only while the device screen is in the foreground: it
disconnects in `onStop` (except on rotation) and reconnects in `onStart`.

## GATT contract

- **Smart Plug service** (custom 128-bit UUID)
  - Power state: read, write, notify. One byte: 0 = off, 1 = on.
  - Device name: read, encrypted write (M3).
  - Wi-Fi credentials: encrypted write (M3). Network name and password do not fit in the
    default MTU, so this relies on the larger MTU requested in M2.
  - Wi-Fi status: read, notify (M3): connecting, connected or wrong password.
- **Device Information service** (`0x180A`, M2)
  - Firmware Revision String (`0x2A26`).
- **OTA service** (custom, M4)
  - Control point: write, notify. Start (image size, version, CRC32), acknowledge offset,
    finish, abort, error with a reason code.
  - Data: write without response. Each packet carries its offset and a chunk sized to the
    negotiated MTU.

The advertising packet carries only the service UUID (a 128-bit UUID uses most of the 31
bytes); the device name goes in the scan response.
