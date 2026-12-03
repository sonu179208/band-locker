# Band Locker (Android)

Android utility for monitoring live 4G LTE / 5G NR cellular bands, locking preferred network modes (RAT), computing/applying LTE band bitmasks, launching OEM engineering/testing menus, and running a background Band Guard watchdog.

## Features
- **Live RF Serving Cell & Neighbor Monitor**:
  - Displays active RAT (5G NR / 4G LTE / 3G WCDMA / 2G GSM), Band (e.g., `LTE B40`, `5G n78`), Downlink Frequency (MHz), EARFCN/NR-ARFCN, RSRP, RSRQ, SINR, CQI, PCI, Bandwidth, Cell ID, TAC/LAC, and neighbor cells.
  - Supports Dual-SIM / Multi-SIM subscription switching.
- **Network Mode (RAT) Locker**:
  - Supports `Auto`, `5G Only (NR)`, `4G Only (LTE)`, `5G + 4G`, `4G + 3G`, `3G Only`, and `2G Only`.
  - Root mode uses `cmd phone set-allowed-network-types-for-users` (Android 12+) and `preferred_network_mode` settings.
  - Non-root mode provides one-tap launchers for Android `RadioInfo` (`*#*#4636#*#*`) and OEM Band Menus (Samsung `*#2263#` / Hidden Network Settings, MediaTek `EngineerMode` `*#*#3646633#*#*`, or System Mobile Network Settings).
- **Band Selector & Bitmask Engine**:
  - Interactive selector for LTE (`B1–B71`) and 5G NR (`n1–n261`) bands with carrier/region presets.
  - Live calculation of Qualcomm NV 6828 (`uint64` & little-endian bytes) and MediaTek `AT+EPBSE` / `AT+EPBSEH` commands.
  - Root MediaTek AT execution via detected `/dev/radio/pttycmd*` ports with automatic backup/restore of original band masks.
- **Band Guard Watchdog Service**:
  - Foreground service that continuously tracks the serving band and raises a high-priority notification alert if the phone drifts outside your selected target bands.

## Build & Test
```bash
./gradlew testDebugUnitTest assembleDebug
```
