# M1 manual checklist

BLE does not run on the emulator, so the radio paths are checked by hand on two phones:

- **Huawei Mate 10 Lite (Android 8.0):** install the simulator (`./gradlew :simulator:installDebug`) and tap **Start**.
  It supports one advertiser at a time: close nRF Connect on the Huawei first, or Start fails with
  "advertising failed with code 2" (`ADVERTISE_FAILED_TOO_MANY_ADVERTISERS`).
- **Pixel 6 Pro:** install DeviceLab (`./gradlew :app:installDebug`).

## Simulator alone (with nRF Connect on the Pixel)

| # | Scenario | Expected | Result |
|---|----------|----------|--------|
| S1 | Scan in nRF Connect | A device advertising `a6c1e000-4b7d-4f3a-9c2e-1d5b8e6f7a01`, with the Huawei's name | Pass (2026-12-14) |
| S2 | Connect and read the power characteristic | `0x00` | Pass (2026-12-14) |
| S3 | Write `0x01` | The simulator switch turns on and the log shows the write | Pass (2026-12-14) |
| S4 | Enable notifications, flip the simulator switch | nRF Connect shows the new value | Pass (2026-12-14) |
| S5 | Write `0x02` | nRF Connect shows an error; the simulator state does not change | Pass (2026-12-14) |

S2: the first connection attempt from nRF Connect failed with GATT status 147 / 133 (connection not established);
the second one connected. DeviceLab shows Retry for this case; automatic retries belong to M2.

S5: the simulator answers with ATT error `0x13` (Value Not Allowed).

## DeviceLab end to end

| # | Scenario | Expected | Result |
|---|----------|----------|--------|
| 1 | First launch, deny the permissions | A message explains why they are needed; "Grant permissions" asks again or opens the app settings | Pass (2026-12-05) |
| 2 | Scan | The Huawei appears with its name and RSSI; the scan stops by itself after 15 s | Pass (2026-12-05) |
| 3 | Tap the Huawei | Connecting, then Connected; the switch matches the simulator | Pass (2026-12-05) |
| 4 | Toggle on the Pixel | The simulator switch follows | Pass (2026-12-05) |
| 5 | Toggle on the simulator | The Pixel switch follows within a second | Pass (2026-12-05) |
| 6 | Stop the simulator while connected | "The connection was lost" with Retry; after starting the simulator again, a new scan finds it (under a new address) and it connects | Pass (2026-12-05, second run) |
| 7 | Turn Bluetooth off on the Pixel and scan | "Bluetooth is off" with "Turn on Bluetooth", which turns it on | Pass (2026-12-05) |
| 8 | Press back while connecting, then open the device again five times | Every connection still succeeds (no leaked GATT clients) | Pass (2026-12-09) |
| 9 | Turn Bluetooth off on the Pixel during a scan | The scan stops at once with "Bluetooth is off" | Pass (2026-12-05) |
| 10 | Turn Bluetooth off on the Pixel while connected | The device screen leaves "Connected" for a failure with Retry | Pass (2026-12-09, second run) |
| 11 | Walk out of range while connected | The device screen shows the connection as lost | Pass (2026-12-09) |
| 12 | Press Home while connected, then come back | The simulator shows the Pixel disconnected while away; on return DeviceLab reconnects by itself | Pass (2026-12-05) |
| 13 | Rotate the Pixel while connected | The connection stays up (no reconnect) | Pass (2026-12-05) |

Watch during 8 and 12: some Android 8 stacks stop advertising after a central connects. If the Huawei does, reconnecting fails with a timeout; note it here before changing the simulator.

Row 6, first run (2026-12-05): failed, the Pixel stayed on "Connected". Stopping the simulator removes its GATT
service, but the link stays up because another GATT server on the Huawei (Google Play services) shares it, so the
Pixel got a Service Changed indication instead of a disconnection. DeviceLab now rediscovers services on Service
Changed and reports the connection as lost when the plug service is gone.

Row 6, second run: "connection lost" works. Retry after Start timed out, because Android gives the simulator a new
random address every time it starts advertising (seen: `…:B3:79`, then `…:79:4B`), so Retry dials an address
nobody answers. A real plug keeps its address. Recognizing a plug across address changes is M3 (bonding resolves
it), so row 6 now expects a new scan.

Row 10, first run (2026-12-09): failed, the screen stayed on "Connected" and every write was rejected. Turning
Bluetooth off takes the link down without calling onConnectionStateChange (the calls just fail with
DeadObjectException). The GATT client now watches the adapter state and reports "Bluetooth is off" with Retry.

Seen during row 11: after a lost connection the scan list sometimes shows the plug twice. The list is keyed by
address, and the Huawei starts advertising under a new random address, so within one scan both the old and the new
entry appear. Only the new one connects. Recognizing a plug across addresses is M3.
