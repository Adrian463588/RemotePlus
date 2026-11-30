## ADDED Requirements

### Requirement: FR-510 Clean Crayon Main Tab Redesign (`Home`, `Energy`, `Smart`, `AI`, `Settings`)
RemotePlus SHALL redesign `Home`, `Energy`, `Smart`, `AI`, and `Settings` in Clean Crayon Style (`Paper` light / `Slate` dark, ink outlines, max 3 data points per card, zero permanent banners): `Home` puts saved IR/IoT cards in an immediate 2-col top grid; `Energy` shows one summary, chart, and metered devices; `Smart` shows `Automation | Scenes` switches; `Settings` groups preferences cleanly.

#### Scenario: TC-16 Home shows saved devices in top 2-col grid and clean empty states elsewhere
- **GIVEN** saved IR + Smart Home devices exist
- **WHEN** opening `Home`, `Energy`, `Smart`, and `Settings` at 1.0x font scale
- **THEN** saved devices render immediately in Home's top viewport (`y` within first screen), Energy/Smart/Settings stay free of permanent tutorial/debug clutter, and all cards have single-purpose badges

### Requirement: FR-511 Clean Crayon AC & Capability-Driven TV Remote Redesign
RemotePlus SHALL present an ergonomic single-viewport Mi-Remote-inspired AC controller (`18°`/`24°C` hero, mode chips, compact `- Temp +`, capability buttons, transient Snackbar confirmation) and a structured TV controller (`[⏻][Input]`, `VOL+/-` & `CH+/-` rockers, true cross D-pad, `[Back][Home][Menu]`, `[Mute][123][More]`) strictly rendering/enabling only keys supported by the paired profile.

#### Scenario: TC-17 AC & TV remotes remain compact and strictly capability-accurate
- **GIVEN** paired AC and TV remotes with different command capabilities
- **WHEN** viewing `AcRemoteScreen` and `TvRemoteScreen` and tapping controls
- **THEN** no permanent green telemetry banner stays pinned permanently, transient `Signal sent` feedback resolves smoothly, and TV controls never show broken/fake actions unsupported by the paired `.ir` profile

### Requirement: FR-512 Accessibility, Localization, Theme & Offline Performance Compliance
All redesigned screens SHALL maintain `>=48dp` touch targets, `TalkBack` labels, Light/Dark contrast compliance, clean `1.0x`/`1.3x`/`2.0x` font scaling without overlap, English/Indonesian parity, and zero unprompted background network or permission prompts.

#### Scenario: TC-18..TC-20 Light/Dark, EN/ID, 200% Font Scale & Reduced Motion pass
- **WHEN** running accessibility and responsive verification on POCO X7 Pro and instrumentation tests
- **THEN** interactive controls stay `>=48dp`, `2.0x` font layouts scroll cleanly without overlapping/clipped text, both themes maintain readable ink/surface contrast, and cold launch never requests `CAMERA` or `RECORD_AUDIO`
