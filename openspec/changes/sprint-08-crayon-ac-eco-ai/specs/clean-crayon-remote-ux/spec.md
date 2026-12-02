## ADDED Requirements

### Requirement: FR-802 Function-First Clean Crayon AC Remote Ergonomics
Daily AC and device remote screens SHALL expose essential controls (`-`, `Power`, `+`, `Mode`, `Fan`, `Swing`, supported `Eco`, and `More`) above the fold without vertical scrolling at `360dp` and `412dp` portrait widths under default font size, removing duplicate mode/fan chip strips and all technical jargon (`checksum`, `carrier`, `38,000 Hz`, `IR state unverified`, `Spec`).

#### Scenario: TC-802 Core AC controls appear without duplicate strips or protocol jargon
- **WHEN** opening a paired `LG AC` at `360dp` or `412dp` portrait width
- **THEN** header shows device name and room only, central controls show `[ - ] (Power) [ + ]`, `[Mode] [Fan] [Swing]`, `[Eco] [More]`, all hit targets meet `>=48dp` without overlap, and no protocol/checksum/frequency text renders on the screen

### Requirement: FR-803 Balanced More Controls Sheet & Settings Diagnostics Separation
The `More AC Controls` bottom sheet SHALL render only protocol-supported controls in balanced equal-width rows (plus Energy Control levels where supported, concise Quick Mode/Fan options, and contextual `"Try another remote profile"` switcher) with zero disabled `(N/A)` clutter and zero developer/protocol blocks. Detailed protocol labels, carrier frequencies, packet hex words, and local AI token diagnostics SHALL reside strictly in `Settings -> Hardware & Native Engine Diagnostics`.

#### Scenario: TC-803 More sheet hides unsupported N/A controls and relocates protocol details to Settings Diagnostics
- **WHEN** opening `More AC Controls` on `LG AC` and subsequently opening `Settings -> Hardware & Native Engine Diagnostics`
- **THEN** `More AC Controls` displays balanced rows without `(N/A)` pills or `Protocol & Checksum` cards, and technical IR/AI diagnostics appear cleanly inside `Settings`

### Requirement: FR-811 Localized Natural ID/EN Copy, Accessibility & Motion Compliance
All updated remote, assistant, and settings controls SHALL provide natural Indonesian and English string resources, `>=4.5:1` text contrast in Light and Dark themes, TalkBack labels/state descriptions, and zero animation duration when `Reduced Motion` is enabled (`200%` font scale safe without critical text clipping).

#### Scenario: TC-811 Indonesian and English modes adapt without clipped buttons at 200% font scale
- **WHEN** rendering AC Remote and Assistant under `200%` font scaling in both `EN` and `ID` locales across Light and Dark themes
- **THEN** all labels remain legible without overlapping controls or truncated interactive CTAs
