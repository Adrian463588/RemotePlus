## ADDED Requirements

### Requirement: FR01 IR capability detection

The app SHALL use Android's built-in infrared service to identify an emitter and report valid advertised inclusive carrier ranges in hertz when available.

#### Scenario: Emitter with valid ranges

- **GIVEN** Android reports an IR emitter and valid carrier ranges
- **WHEN** the startup or manual refresh probe completes
- **THEN** the UI reports the detected emitter and the advertised range bounds

#### Scenario: Emitter absent

- **GIVEN** Android does not declare the built-in IR feature
- **WHEN** the probe completes
- **THEN** the UI reports no built-in emitter and shows no carrier ranges

#### Scenario: Hardware status cannot be read

- **GIVEN** Android declares an IR feature but the service is missing, reports no emitter, or cannot return valid ranges
- **WHEN** the probe completes
- **THEN** the UI reports detection or range failure and offers a manual refresh

### Requirement: Installed app checks the native ABI

The app SHALL report a local bridge version only when the packaged Rust JNI library loads and returns the expected ABI.

#### Scenario: Rust library loads

- **GIVEN** an APK containing the native library for the device ABI
- **WHEN** the in-app JNI check runs
- **THEN** the UI reports native ABI 1 if the native method returns 1

#### Scenario: Native check fails

- **GIVEN** the library, method or expected ABI is unavailable
- **WHEN** the in-app native check runs
- **THEN** the UI reports the native check failure while retaining the separate hardware probe result

### Requirement: Offline Devices screen

The app SHALL show probe progress and outcomes using local English and Indonesian resources, with a user-initiated recheck.

#### Scenario: User checks capabilities offline

- **GIVEN** the app starts with connectivity disabled
- **WHEN** the user opens the Devices screen or rechecks status
- **THEN** the UI completes the local check and does not present pairing or send controls

 
### Requirement: FR01 bounded startup and manual capability checks

The app SHALL stop showing progress after five seconds and report a timeout for each check still pending. It SHALL preserve completed results and keep manual retry disabled while the previous check is still running.

#### Scenario: One platform check takes too long

- **GIVEN** one capability check is still pending at the five-second deadline
- **WHEN** the deadline expires
- **THEN** the screen displays a timeout for that check, preserves the completed result, and explains why retry is unavailable

#### Scenario: Pending work finishes after timeout

- **GIVEN** the screen has timed out while work is still running
- **WHEN** the pending work finishes
- **THEN** the previous result remains timed out and the user can start one new check manually
- **AND** no automatic retry is started

#### Scenario: User leaves during a check

- **GIVEN** the ViewModel owns an active capability check
- **WHEN** the ViewModel is cleared
- **THEN** its checks are cancelled and a result received after cancellation does not update its screen
