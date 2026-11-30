# PRD — RemotePlus: Manual IR Lab, Native Permissions & Secure GitHub Release

Status: Proposed | Author: Adrian Syah Abidin | Sprint: next available number after verified prior gate (do not assume Sprint 09).

## 1. Context and objective
Extend existing RemotePlus Kotlin/Compose + Rust architecture without regressions. Users with unlisted or legacy appliances need guided profile discovery and manual carrier/protocol configuration. Reduce permission friction and deliver a reproducible, signed, documented GitHub release. Preserve local Gemma, STT, SAF, remote dispatcher, offline operation and sketch design. Existing AGENTS.md, PRD.md, architecture.md, design.md and canonical OpenSpec govern conflicts; reconcile explicitly.

## 2. Requirements and acceptance
| ID | Priority | Requirement | Acceptance |
|---|---|---|---|
| IR-01 | P0 | Hardware diagnostics | Show actual emitter and disjoint supported carrier ranges; null/error distinct from absent; no fake wavelength measurement. |
| IR-02 | P0 | Easy discovery | Category/brand optional, ranked compatible catalog candidates, one explicit test per candidate, user feedback, stop/cancel, save only confirmed command/profile. No exhaustive address/command brute force. |
| IR-03 | P0 | Advanced calibration | Hz/kHz input and presets filtered by actual ranges; protocol-specific address/command/bit width; raw mark/space editor; reject unsupported values. |
| IR-04 | P0 | Waveform preview | Render actual encoded envelope with time axis in µs, carrier separate; label simulated/encoded vs measured. |
| IR-05 | P0 | Custom profile | Save tested commands, per-command verification, alias/room, provenance, export/import existing schema; no claim remaining commands work. |
| IR-06 | P1 | External learning | Only supported receiver adapters; record capabilities; demodulated receiver cannot measure exact carrier; raw photodiode/instrument needed for carrier measurement, spectrometer for optical wavelength; defer without hardware. |
| UX-01 | P0 | Native permissions | Contextual ActivityResult permission, native SAF/USB picker, resume intended action once after grant, deny/cancel fallback; settings only user-selected after permanent denial. |
| SEC-01 | P0 | R8 release | Code/resource shrinking enabled via installed AGP DSL, narrow JNI/reflection rules; signed minified APK installed and tested; mapping retained privately. |
| SEC-02 | P0 | DevSecOps | Secret scan, dependency/license/SBOM scan, Rust/Android CI, least privilege, pinned Actions SHA, protected release signing, no unresolved critical/high exploitable issue without documented exception. |
| REL-01 | P0 | GitHub repository | Existing remote reused or authorized repo created via gh; description/topics/LICENSE/README/SECURITY/third-party notices; no secrets/history leaks. |
| REL-02 | P0 | Distribution | SemVer tag, signed release APK, SHA256SUMS, changelog, real download links, tested ABI variants only; no debug APK presented as stable. |
| DOC-01 | P0 | README and guide | APK links first, overview, stack, user flow and ERD, developer/fork guide, real screen gallery, author, license; update existing manual guide. |

## 3. IR Lab design and workflow
Entry: Add Device > Can't find your device? > Manual IR Lab; Tools entry via existing navigation, not new redundant bottom tab. Diagnostics: emitter, frequency ranges, transport, optical wavelength unknown unless documented hardware specification (not measured). Typical 940 nm and 38 kHz are different quantities. Phone cannot change optical wavelength via ConsumerIrManager; cannot infer target receiver carrier automatically. Presets 30/33/36/38/40/56 kHz only if supported. Input Hz integer, show kHz conversion; reject gaps between ranges. Easy Mode: choose appliance -> candidate list -> preview -> tap send -> user confirms response or no response -> next candidate or save. Unknown category may use trusted imported profile. Advanced: select supported codec (NEC, Sony SIRC, RC5/RC6, Samsung, JVC as implemented), protocol-specific fields or bounded raw timings, waveform preview, explicit send, feedback and save. Never infer AC full state from one power test. Avoid testing heater/high-risk actions without explicit confirmation. No unattended scan; no AI-generated arbitrary pulses.

Reuse core:remote dispatcher, nativebridge, Rust ir-core and existing Room schema; add feature UI in existing devices/remote module unless justified. Rust validates checked arithmetic, bit widths, checksums, positive alternating mark/space durations, bounded count and total <2 s per API call. Transport revalidates capabilities. Suggested initial policy: queue deadline 3s, max 1 pending manual test, cooldown >=1s after completion, candidate session max 20 explicit tests then pause; tune with hardware. Cancel stops pending sends, never promises to stop a synchronous in-flight hardware call; no automatic retry on uncertain send. Results SENT_UNVERIFIED, USER_CONFIRMED, NO_RESPONSE, FAILED, CANCELLED, UNSUPPORTED; confirmation per command, not whole brand. Logs local and redacted.

## 4. Permission matrix
RECORD_AUDIO on mic tap; BLUETOOTH_SCAN/CONNECT on relevant feature API 31+, legacy permissions/location only if applicable; NEARBY_WIFI_DEVICES API 33+ for applicable APIs; verify local-network requirements against target SDK; INTERNET/TRANSMIT_IR normal manifest permissions, no runtime popup. SAF ACTION_OPEN_DOCUMENT/TREE/CREATE_DOCUMENT, persist URI grants only when supported, handle revoked/cancelled access; no broad storage or all-files access. USB via UsbManager.requestPermission where needed. Use RequestPermission/RequestMultiplePermissions for necessary runtime permissions only; system owns appearance and grouping. Optional in-app rationale bottom sheet, not fake system dialog. Do not force grant-all or automatic Settings redirect. Denial keeps unrelated functions working. Test fresh install, grant, denial, repeated denial, one-time grant, revoke, rotation and process recreation.

## 5. Release and security
Audit existing AGP and version catalog. Enable R8 minification and resource shrinking for release, use optimized default config where applicable, narrow keep rules for JNI, LiteRT, serialization/reflection and consumer rules based on actual usage. Rust release optimize/strip symbols where appropriate, retain private debug symbols; R8 does not obfuscate Rust or prevent reverse engineering. Verify signed minified APK on physical hardware, offline AI, SAF, JNI, STT and manual IR. Keep signing key/password, model weights, logs, private data, mapping.txt out of repo; scan history before public push. Preserve signing identity and versionCode progression. Use HTTPS for downloads, integrity verification, least permissions, validate external inputs, no exported components without need, no arbitrary tool calls. CI: Gradle wrapper validation, lint/unit/build, cargo fmt/clippy/test/audit, dependency/secret scans, SBOM, license audit, release only trusted ref with restricted permissions. Pin Actions full commit SHA; avoid untrusted PR execution with release secrets. Use available GitHub security features without paid assumption.

## 6. Repository and README
Suggested repo RemotePlus (reuse existing name/remote); description: Offline-first Android universal infrared remote with manual IR calibration, Rust protocol engine, and local Gemma AI voice control. Topics: android, kotlin, jetpack-compose, rust, infrared, ir-blaster, universal-remote, gemma, on-device-ai, offline-first, devsecops. License: PolyForm Noncommercial 1.0.0 for original owned code only; source-available, not OSI open source; preserve third-party terms and review compatibility before release. Use official unmodified license terms with required copyright notice; author Adrian Syah Abidin. GitHub public visibility only when authorized and audit passes.

README order: title + direct signed APK download and version/variants at top; release notes/checksum/min SDK/ABI; overview; features and limitations; stack; Mermaid user flow; Mermaid ERD from actual Room schema; developer setup (JDK/SDK/NDK/Rust/Gradle versions from repo, clone/fork/build/test, contribution terms); real screenshot gallery by implemented menu; author and portfolio; license/security/third-party notices. No fabricated URLs, screenshots, release versions or test badges. Use relative screenshot paths inside existing sprint evidence folder; compress and redact. Universal APK primary if build supports; arm64-v8a optional smaller asset; other ABI only if tested, no AI model bundled. GitHub Releases, not Git LFS for APKs. Keep release notes and assets versioned; verify direct links via gh release view and actual download.

## 7. Sprint gates and outputs
Use output/sprint-NN/ with summary.md, checklist.md, test-results.md, device-compatibility.md, updated MANUAL_GUIDE.md, evidence/ when needed; reuse existing docs and no duplicate root. Record actual commands and exit codes, device/OS/profile/protocol and feedback. Update OpenSpec and architecture/design only where changed. No new project or sibling worktree.

- [ ] Prior gate and sprint number verified; scope approved
- [ ] Real hardware capability ranges and error states verified
- [ ] Easy and advanced IR Lab, waveform, validation, save/reopen tested
- [ ] Unsupported hardware and cancellation/timeout tested
- [ ] External learning verified or explicitly deferred
- [ ] Native permissions and SAF flow tested across supported API levels
- [ ] Existing manual remote, AI and speech regression passed
- [ ] R8 signed release, JNI and actual IR tests passed
- [ ] CI security, dependency, license and SBOM evidence reviewed
- [ ] Repo metadata, license, README, real screenshots and guide reviewed
- [ ] Release tag, APK signature/checksum, direct links and install verified
- [ ] Clean workspace, final diff and remaining blockers recorded

Use PASS/FAIL/BLOCKED/NOT RUN/N/A. Never fabricate success. Public publication blocked by missing authorization, signing identity, secrets/license issues or release-gate failure.

## 8. References
- https://developer.android.com/reference/android/hardware/ConsumerIrManager
- https://developer.android.com/training/permissions/requesting
- https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- https://developer.android.com/develop/connectivity/wifi/wifi-permissions
- https://developer.android.com/training/data-storage/shared/documents-files
- https://developer.android.com/topic/performance/app-optimization/enable-app-optimization
- https://developer.android.com/topic/performance/app-optimization/keep-rules-overview
- https://docs.github.com/en/actions/reference/security/secure-use
- https://cli.github.com/manual/gh_repo_create
- https://cli.github.com/manual/gh_repo_edit
- https://cli.github.com/manual/gh_release_create
- https://polyformproject.org/licenses/noncommercial/1.0.0
