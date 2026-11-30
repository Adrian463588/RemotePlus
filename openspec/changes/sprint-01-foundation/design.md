## Decisions

- `app` wires `core:remote`, `core:model`, `core:nativebridge` and `core:designsystem`. The transport reads Android hardware. A JNI version check has its own result so a missing binary cannot misstate hardware availability.
- One lifecycle-owned ViewModel runs probes on an IO dispatcher, retains state during recreation and coalesces repeated refresh taps. The UI observes an immutable StateFlow.
- Build Rust through pinned cargo-ndk, with arm64 for hardware and x86_64 for emulator. Essential JNI loading goes through the installed APK.
- Retain the PRD minimum of API 26 and compile/target 36 for this debug foundation. Publishing requirements will be checked at release.
- The Devices entry screen answers whether this phone has IR and whether Android can report its ranges. Use a quiet paper layout and one original sketch remote inside the hardware panel. Paper, sage, ochre and sky surfaces follow the provided direction. The Devices empty message explains that setup comes later.
- Use a single scroll column with a capped reading width in larger windows, so the available actions remain reachable at increased font scales. This screen has one active destination. Four-tab navigation requires the corresponding user flows.
- Document verification independently for the physical IR-positive path, emulator and host tests.

- Give the two independent read-only checks a five-second UI deadline. Keep the underlying jobs owned by the ViewModel so a pending Binder or JNI call cannot be mistaken for stopped work. A late result releases the retry button without replacing the timeout. Production caps concurrent executions of each synchronous check across instances.
