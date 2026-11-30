## Why

RemotePlus starts with specifications and needs an Android foundation that can report real IR hardware capabilities and prove the Rust library loads on Android.

## What Changes

- Bootstrap the minimal Kotlin, Compose and Rust modules for Sprint 01.
- Implement FR01 detection and meaningful no-emitter and error states.
- Verify the versioned JNI boundary through a per-device smoke check.
- Build an offline, bilingual Devices entry screen with the RemotePlus design tokens.

## Capabilities

### New Capabilities

- `ir-foundation`: Detect Android IR capabilities and report the local native bridge status.

## Impact

Android application, core capability modules, Rust workspace, design system and sprint evidence. Pairing, transmission, local AI and voice are gated to later sprints.
