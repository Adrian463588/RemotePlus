# RemotePlus User Guide — Universal IR & Multi-Profile Pairing (Sprint 03 Revision 02)

## 1. Pairing Any Infrared Device (18 Categories)
1. On **Home**, tap **+ Add** -> **Infrared**.
2. Filter by one of the **18 categories** (`Mi TV / Mi Box`, `Television`, `Set-top Box`, `Air Conditioner`, `Electric Fan`, `Smart Box`, `A/V Receiver`, `DVD / Blu-ray`, `Projector`, `Chinese Satellite TV`, `Camera`, `Soundbar`, `Home Theater`, `HDMI Switch`, `Lighting`, `Air Purifier`, `Heater / Water Heater`, `Custom IR Remote`) or search offline by brand/model (`LG`, `Daikin`, `Samsung`, `Sony`, etc.).
3. Tap an entry to enter the **Pairing Wizard**:
   - Point the phone's IR blaster at your appliance and tap **Test Power**.
   - Within the 10-second confirmation window, tap **Yes, it worked** or **No**.
   - If the appliance did not respond, tap **Try next profile** (`Profile 2 of N`) or **Previous profile** to cycle sibling codes for your brand.
   - After **Yes, it worked**, test optional secondary keys (e.g., `Cool 22°C`, `Mute`, `Vol +`) before assigning a custom name, room, and saving. Saving routes directly to your new remote.
4. If no catalog profile matches your older appliance, tap **Open Manual IR Lab** to run Easy/Advanced manual protocol sweeps or import a custom `.json`/`.ir` file via SAF.

## 2. Using the Full-State A/C Remote
- **Temperature & Mode:** Adjust `-` / `+` temperature (clamped to protocol min/max) and cycle `Mode`, `Speed`, `Direction`, and `Swing`.
- **Timer & More Sheet:** Tap **Timer** for preset auto-off durations, **Sleep** for night mode, and **More** (`...`) for `Horizontal Swing`, `Turbo`, `Eco`, `Quiet`, `Display/LED`, discrete `Power ON`/`OFF`, and protocol checksum details. Features unavailable on your AC protocol appear marked `(N/A)`.
- **State Honesty:** The top banner displays `Desired state · IR state unverified` because infrared is one-way; the phone cannot read back physical AC room status.

## 3. Managing Saved Remotes & Water Heater Safety
- **Home Grid:** Tap a device card to open its remote, tap the star icon to toggle favorite status, or tap `⋮` for **Duplicate**, **Rename / Room**, or **Delete**.
- **Water Heater / Heater:** Turning power ON or raising temperature triggers an explicit confirmation prompt (and requires explicit confirmation in Local AI commands).
