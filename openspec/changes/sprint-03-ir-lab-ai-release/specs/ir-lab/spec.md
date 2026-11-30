## ADDED Requirements

### Requirement: IR-01 Hardware Diagnostics & Honest Wavelength Boundary

RemotePlus SHALL display accurate IR emitter presence, exact disjoint supported carrier ranges reported by `ConsumerIrManager`, and state explicitly that LED optical wavelength is not measured or configurable via Android APIs.

#### Scenario: Phone has no built-in IR emitter
- **GIVEN** `ConsumerIrManager.hasIrEmitter()` returns false or service is unavailable
- **WHEN** the user opens Manual IR Lab from Add Device or Tools
- **THEN** the hardware diagnostics card shows `No built-in IR emitter`, `Optical wavelength: Not measured`, disables physical transmission controls, and still permits local encoding validation and waveform preview

#### Scenario: Disjoint carrier ranges reject intermediate gaps
- **GIVEN** Android reports disjoint supported ranges such as `30,000–34,000 Hz` and `38,000–40,000 Hz`
- **WHEN** the user enters or selects `36,000 Hz`
- **THEN** RemotePlus marks `36,000 Hz` as outside supported carrier intervals and disables transmit until a frequency inside a supported interval is chosen

### Requirement: IR-02 Easy Mode Guided Legacy Discovery

Manual IR Lab Easy Mode SHALL guide users through category selection and explicit per-candidate testing with bounded rate limits and zero automatic brute-force loops.

#### Scenario: User tests candidates and saves verified signal
- **GIVEN** the user opens Easy Mode for a selected device category
- **WHEN** the user triggers one test transmission, waits past the 1,000 ms cooldown, marks `It worked!`, and saves with a device name
- **THEN** the custom device profile is persisted in Room and appears on Devices after navigation or restart

#### Scenario: Bounded session limit prevents spam
- **GIVEN** a single Easy Mode discovery session has executed 20 candidate tests
- **WHEN** the user attempts a 21st test in the same session
- **THEN** Easy Mode halts further tests and requires explicit session reset

### Requirement: IR-03 IR-04 IR-05 Advanced Carrier, Multi-Protocol & Waveform Preview

Manual IR Lab Advanced Mode SHALL allow selecting supported carrier frequencies, protocols (`NEC`, `NECext`, `Samsung32`, `Sony SIRC`, `RC5`, `RC6`, `JVC`, `Raw`), and hexadecimal address/command or raw mark/space microsecond lists, rendering an accurate encoded waveform preview and supporting custom remote save and SAF JSON export/import.

#### Scenario: Real encoded waveform preview renders without physical transmit
- **GIVEN** valid protocol fields or positive even/odd raw mark/space intervals totaling less than 2,000,000 µs
- **WHEN** the user edits carrier frequency, protocol, address/command, or raw timings
- **THEN** Rust `ir-core` encodes the frame, computes total frame duration in µs, and renders a labeled simulated/encoded waveform preview without claiming physical emission

#### Scenario: Invalid raw timings or corrupted JSON import are rejected
- **GIVEN** negative/zero raw pulse timings, empty raw lists, frame length >= 2,000,000 µs, or malformed JSON via SAF import
- **WHEN** encoding or SAF import runs
- **THEN** the engine returns a typed validation error and leaves persisted profiles unchanged

### Requirement: IR-06 External Learning Hardware Boundary

RemotePlus SHALL NOT present simulated IR learning or unverified USB IR adapter support as working capture hardware.

#### Scenario: No verified external USB IR receiver attached
- **GIVEN** Android USB host inspection detects no verified compatible IR capture device
- **WHEN** the user opens External Learning in Manual IR Lab
- **THEN** RemotePlus clearly labels External Learning as unavailable/unsupported on current hardware without fake capture timers
