# Sprint 08 Device & Toolchain Compatibility Matrix

| Target / Environment | Role | Status | Observed Details |
| :--- | :--- | :---: | :--- |
| POCO X7 Pro (`2412DPC0AG`, `rodin_global`, Android `16` API `36`, `arm64-v8a`) | Physical target with ConsumerIr hardware + `2.41 GB` Gemma E2B weights | **PARTIAL (`PASS` / `BLOCKED`)** | Debug APK `v0.8.0` (`versionCode=8`) installed cleanly; `:core:database` (`10/10`) & `:core:iot` (`1/1`) passed. Live `:app:connectedDebugAndroidTest`, Gemma live latency, and physical LG AC IR actuation blocked by screen keyguard lock / absence of physical appliances. |
| GitHub Actions `ubuntu-latest` (`RemotePlus CI & DevSecOps`) | CI verification target (`rust-ir-core` + `android-verify-and-r8`) | Pending Push | Mirrored locally on Windows host with `rustc 1.100.0`, NDK `28.0.13004108`, JDK `17` (`exit 0` across Rust, JVM unit tests, lint, and R8 `assembleRelease`). |
| `16 KB` Android Page Size Compliance | Native ELF & APK alignment | **PASS** | All `4` `PT_LOAD` segments in release `arm64-v8a` `libremoteplus_ir.so` are `align 2**14`; `zipalign -c -P 16 4` passed (`exit 0`) on both Debug and Release APKs. |
