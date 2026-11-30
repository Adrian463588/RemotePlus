## ADDED Requirements

### Requirement: FR-507 Immediate Home Save Visibility & Filter Reset
After pairing and saving any IR device, RemotePlus SHALL reset stale Home room/favorites/search filters if the saved device would be hidden, flush Room + SAF persistence immediately, and navigate directly back to Home so the newly saved device card renders in the top grid immediately and survives process kill.

#### Scenario: TC-06 Pairing and saving LG AC returns to Home and shows card immediately
- **GIVEN** the user searches or selects `Air Conditioner -> LG -> LG Split AC (28-bit Checksum)` and confirms `Yes, it worked`
- **WHEN** naming it `LG Bedroom` and tapping `Save`
- **THEN** the app returns to Home (`All`), `LG Bedroom` appears visibly in the 2-column grid immediately without pulling to refresh, and remains visible after force-stop & cold relaunch

### Requirement: FR-508 Strict Category+Brand IR Pairing Isolation & Single Stepper
`PairDeviceScreen` and `UniversalDeviceCatalog.candidateProfileIdsFor` SHALL isolate candidate profiles strictly to the chosen `(category, brand)` pair (`Profile X of N` for that brand only) and display a single clean `< [⏻ Test] >` navigation pattern.

#### Scenario: TC-07 Stepping LG AC profiles never jumps into Daikin or other brands
- **GIVEN** the user opens IR pairing for `LG` Air Conditioner (`Profile 1 of N`)
- **WHEN** tapping `>` (`Next profile`) through every available profile
- **THEN** every displayed profile belongs exclusively to brand `LG`, never jumping to `Daikin` or unrelated brands, and no duplicate Prev/Next button rows appear

### Requirement: FR-509 Validated Multi-Profile CC0-1.0 IR Database & D-Pad Normalization
RemotePlus SHALL expand bundled offline IR profiles from pinned `CC0-1.0` Flipper-IRDB across priority AC, TV, Fan, STB, Audio, Projector, and Other brands, validate 100% of `.ir` profiles through Rust `parse_flipper_ir`, remove identical duplicate signal sets, promote rich TV profiles above minimal 6-key stubs, and map Sony/TV `*_arrow` signals to native D-pad actions.

#### Scenario: TC-08 Sony & LG TV profiles drive native D-pad and priority commands
- **GIVEN** paired `Sony` (`sony-bravia.ir` with `up_arrow`/`down_arrow`/`left_arrow`/`right_arrow`) and `LG` TV profiles
- **WHEN** inspecting `TvAction.fromSignalName` and opening `TvRemoteScreen`
- **THEN** rich full-featured LG WebOS/TV profiles appear before minimal stubs, Sony arrow keys populate the native cross D-pad instead of `Additional profile keys`, and unsupported buttons stay hidden/disabled cleanly

#### Scenario: TC-09 Bundled .ir catalog passes Rust decoding and deduplication checks
- **WHEN** running Rust and JVM catalog integrity tests across all bundled `.ir` files
- **THEN** 100% parse validly under `parse_flipper_ir`, carry complete metadata (`profile_id`, `category_id`, `brand_id`, `protocol`, `supported_commands`, `license`), and contain zero identical command-signature duplicates within any `(category, brand)`
