## 1. Contracts and design

- [x] 1.1 Record FR01 scenarios and design tokens, prototype and visually review the entry states in FigCraft.
- [x] 1.2 Pin the Kotlin, Android and Rust build toolchain and generate a Gradle wrapper.

## 2. Foundation

- [x] 2.1 Test and implement Android capability mapping, including no emitter, invalid readings and service errors.
- [x] 2.2 Test and implement the Rust workspace and JNI ABI and package the two Android ABIs.
- [x] 2.3 Test the ViewModel refresh lifecycle and build the bilingual Compose screen with loading, supported, no-emitter and error states.

## 3. Verification

- [x] 3.1 Run Rust and Gradle checks and validate the APK manifest and libraries.
- [x] 3.2 Smoke-test the APK, native ABI and UI on Android, including accessibility configurations.
- [ ] 3.3 Record IR-capable physical phone detection and carrier ranges.
- [x] 3.4 Independently review changes and write sprint evidence.

## 4. Reliability and coverage

- [ ] 4.1 Cover the capability check deadline, late completion, manual retry, and lifecycle cancellation with failing tests before the fix.
- [ ] 4.2 Validate timeout and recovery labels in FigCraft, Compose, and localized resources.
- [ ] 4.3 Add an instrumentation check for the IR-positive device gate.
- [ ] 4.4 Re-run the foundation checks and publish audit matrices and user guide.
