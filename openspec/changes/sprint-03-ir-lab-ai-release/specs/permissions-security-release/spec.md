## ADDED Requirements

### Requirement: UX-01 Contextual Native Permissions Without Startup Prompts or Forced Redirects

RemotePlus SHALL request Android runtime permissions only at point of user action using native system contracts and NEVER prompt on cold startup or automatically open Android App Settings.

#### Scenario: Microphone permission requested only on voice tap
- **GIVEN** the user opens RemotePlus and navigates to Assistant without tapping the microphone
- **WHEN** screens compose initially
- **THEN** `RECORD_AUDIO` is NOT requested automatically; tapping the mic button triggers native `RequestPermission`, and denial displays an inline non-blocking explanation with manual text fallback

#### Scenario: Permanently denied permission offers optional Settings action
- **GIVEN** the user previously denied `RECORD_AUDIO` with "Don't ask again"
- **WHEN** the user taps the microphone again
- **THEN** RemotePlus shows inline explanation plus a manual `Open App Settings` button instead of auto-redirecting

### Requirement: SEC-01 SEC-02 REL-01 DOC-01 R8 Hardening, GPL-3.0-or-later & DevSecOps CI

RemotePlus SHALL ship under `GPL-3.0-or-later` (`LICENSE`), enable R8 minification/resource shrinking for release builds with narrow keep rules, provide pinned-SHA DevSecOps CI, and keep unverified hardware/release claims clearly separated.

#### Scenario: R8 release build preserves JNI & Room contracts without committing secrets
- **GIVEN** `app/build.gradle.kts` enables `isMinifyEnabled = true` and `isShrinkResources = true`
- **WHEN** `:app:assembleRelease` executes
- **THEN** release build succeeds, keeps `NativeBridge` JNI signatures intact, and no signing keys, `.litertlm` weights, or `mapping.txt` are tracked by git
