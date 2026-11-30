## ADDED Requirements

### Requirement: FR02 offline TV discovery and pairing

RemotePlus SHALL search bundled profiles offline by category, brand and model, and save the selected profile only after an explicit positive equipment response to a submitted test signal.

#### Scenario: A supported model can be found offline

- **GIVEN** network connectivity is disabled and the catalog parses successfully
- **WHEN** the user searches for a supported category, brand, or model
- **THEN** the matching profile can be inspected and selected

#### Scenario: The model is not in the starter catalog

- **GIVEN** the requested model is absent or a bundled file failed validation
- **WHEN** the user searches for that profile
- **THEN** the app shows an empty or error state and offers no IR command for the missing profile

#### Scenario: User confirms a successful test

- **GIVEN** Android returned after a validated power toggle call
- **WHEN** the user says the TV responded within ten seconds and saves the name
- **THEN** Room persists a single device for the pairing ID and the device appears on Devices after restart

#### Scenario: Test fails or response time expires

- **GIVEN** the IR check is unsupported, the test fails, or the user did not confirm before the deadline
- **WHEN** pairing shows the outcome
- **THEN** saving remains unavailable and the user may explicitly test again when there is no pending send

### Requirement: FR03 FR05 FR11 validated TV submission and receipt

The app SHALL encode and validate a profile action before hardware dispatch, serialize Android IR calls and distinguish a returned call from a verified appliance state.

#### Scenario: Supported TV action is submitted

- **GIVEN** a saved profile advertises the action and Android supports the encoded carrier
- **WHEN** the user presses the action
- **THEN** the dispatcher submits one validated frame through ConsumerIrManager and displays SENT_UNVERIFIED if the call returns

#### Scenario: Queue expiry or duplicate request

- **GIVEN** a request waits more than three seconds for the serialized hardware lane, or its logical request ID was already accepted
- **WHEN** the dispatcher resolves the request
- **THEN** it reports a typed non-send result without calling Android for that request

#### Scenario: An in-flight send cannot be stopped by coroutine cancellation

- **GIVEN** a valid command has entered the synchronous Android API
- **WHEN** the caller is cancelled
- **THEN** the next dispatch waits until the Android call returns and no automatic resend occurs

### Requirement: FR07 bounded starter data importer

The native core SHALL accept only the bounded Sprint 02 subset of v1 Flipper IR files and reject malformed records before producing any candidate profile.

#### Scenario: Supported frame is parsed

- **GIVEN** a well-formed NEC, NECext or supported raw record
- **WHEN** the native importer parses the file
- **THEN** it produces positive pulse timings and a valid carrier with a frame shorter than two seconds

#### Scenario: Malformed or unsafe profile

- **GIVEN** malformed input, an unknown protocol, duplicate names, unsupported carrier values, or invalid frame size or timing
- **WHEN** the native importer parses the file
- **THEN** it rejects the profile without returning a sendable signal
