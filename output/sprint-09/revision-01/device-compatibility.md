# Sprint 09 Revision-01 — Samsung AC Compatibility Matrix (`v0.9.2`)

| Profile ID | Display Name (under Samsung) | Protocol Engine | Carrier / Pulses | Field Target | Physical AC |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `ac-samsung-ar09` | Digital Inverter / AR-Series (21B Power + 14B State) | `SAMSUNG_AC` (`02 92 0F...`) | `38 kHz` / `349p` ON/OFF, `233p` state | AR09/AR12/AR13/Wind-Free | **BLOCKED** (retest) |
| `ac-samsung-coolix-oem` | Split AC HQ / RG10A OEM (Coolix 24-bit x2) | `COOLIX_24BIT` (`B2 4D...`) | `38 kHz` / `199p` (2 bursts, `5244 µs` gap) | Samsung ID kost/budget (`TSHQBURN`, `RG10A/BGEF`) | **BLOCKED** (test #1 priority) |
| `ac-samsung-kelvinator-oem` | Split AC TSHGAWK OEM (Kelvinator 64-bit Dual) | `KELVINATOR_64` (`9010/4505`) | `38 kHz` / `279p` | Samsung OEM (`TSHGAWK`) | **BLOCKED** (test #2 priority) |
| `ac-samsung-midea-oem` | Split AC Midea OEM (48-bit Dual) | `MIDEA_48` (`A1 82...`) | `38 kHz` / `199p` | Samsung Midea-OEM units | **BLOCKED** (test #3 priority) |

## Quick User Test Flow (30 seconds)
1. Open **RemotePlus v0.9.2 → Manual IR Lab → Easy → AC** (or **Add Device → AC → Samsung**).
2. Aim POCO X7 Pro at your rented-room Samsung AC (1–3 m line-of-sight).
3. Test the 4 Samsung profiles in order — tapping **Test** once per profile:
   1. `Samsung AC · Power ON (21B Extended)`
   2. `Samsung AC · HQ / RG10A OEM Power ON (Coolix x2)`
   3. `Samsung AC · TSHGAWK OEM Power ON (Kelvinator Dual)`
   4. `Samsung AC · Midea OEM Power ON (48-bit Dual)`
4. Note which one makes the AC beep and open its louver! If none of the 4 work, check the SmartIR entries under **Add Device → AC → Samsung** (now properly testing `cool 24` instead of `"off"`).
