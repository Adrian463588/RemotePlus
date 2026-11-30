# RemotePlus — Product Requirements Document
Status: proposal v1 | 30 November 2026

## 1. Objective
Universal infrared remote Android offline-first, inspired by Mi Remote and Lean Universal Remote. Distinguishing feature: local Gemma 4 E2B IT agent with Indonesian/English voice and text control. No account, backend or subscription required. Manual remote works without model. Target users: household users with compatible IR-enabled phones or supported accessories.

## 2. Requirements
| ID | Priority | Requirement | Acceptance |
|---|---|---|---|
| FR01 | P0 | Detect IR emitter and supported carrier ranges | No emitter shows honest unavailable state; no fake success |
| FR02 | P0 | Search device category, brand, model, code profile | Offline search; user tests a selected profile before saving |
| FR03 | P0 | TV, AC, fan, STB, projector remotes | Validated commands transmit on real hardware |
| FR04 | P0 | AC power, temperature, mode, speed, swing | Full-state protocols encoded with checksum; unsupported controls disabled |
| FR05 | P0 | TV power, volume, mute, channel, input, D-pad, numeric keypad | Repeat behavior per protocol and bounded release |
| FR06 | P0 | Saved devices, room, alias, favorites, rename, delete | Persist across restart; aliases resolve deterministically |
| FR07 | P0 | Import Flipper IR and raw timings; export own JSON | Validate schema, size, timings, frequencies and provenance |
| FR08 | P0 | Local model manager via SAF | Import compatible .litertlm, validate, show progress, cancel, remove, load offline |
| FR09 | P0 | AI chat with actual remote tool execution | Typed ID/EN requests invoke same dispatcher as manual buttons |
| FR10 | P0 | Push-to-talk offline ID/EN STT | Transcript editable; final recognized command executes once if unambiguous |
| FR11 | P0 | Command result and history | Report signal sent, failure, or clarification, never invent physical state |
| FR12 | P1 | DVD/Blu-ray, AVR, soundbar, home theater, HDMI switch, camera, smart box, lighting, purifier, satellite receiver, heater | Enable only where a known compatible IR profile exists; heater activation requires explicit confirmation |
| FR13 | P1 | Custom remote buttons, Pronto Hex, LIRC, IRPlus import | Supported subsets documented, malformed files rejected |
| FR14 | P1 | Widget and shortcuts, multi-device macros | User-configured sequence, bounded delays, cancel and per-step results |
| FR15 | P2 | Supported USB IR adapter, optional learning receiver | Explicit hardware compatibility list and real-device tests |
| FR16 | P2 | Scheduled routines and local-network remotes | Only opt-in verified hardware/protocol; background timing best effort, no cloud dependency |

## 3. User journeys
Add device → category → brand → exact model or candidate profile → manually test power → confirm device reacted → name/room → remote. No blanket brute force. For AC test relevant state controls, not just power. A brand alone does not establish compatibility.
Chat → type or tap mic → final transcript → resolve saved device and capabilities → validate → transmit → show receipt. If multiple LG ACs, ask which room. If no LG profile, offer pairing. Philips AC is an example, not a guaranteed supported model. If only toggle is supported and actual power unknown, ask user whether to send toggle instead of promising ON. Manual physical remote changes invalidate assumed state.

## 4. AI and voice
Primary model: https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm ; upstream https://huggingface.co/google/gemma-4-E2B-it . Use pinned compatible LiteRT-LM version, text-only tool schema. No model in APK; download externally or explicit in-app foreground download (later), then SAF folder/file selection. User consents to size/license before download. No automatic network inference. Android on-device SpeechRecognizer if API >=31 and language packs work; fallback multilingual whisper.cpp tiny/base benchmarked for id/en (or sherpa-onnx compatible multilingual model, not both). Mic permission only on tap; no background listening. Optional readback via local TTS if voice installed. Voice command only executes after final transcript; ambiguous or uncertain requests require clarification. No raw pulse generation by LLM.

## 5. Quality targets (proposed, not measured)
Manual tap to dispatcher start p95 <150 ms warm; IR frame duration excluded. Cold launch target <2 s on reference midrange device; base APK target <50 MB excluding optional models/DB packs, revise after profiling. AI latency measured separately cold/warm, RAM/thermal/TTFT on 4/6/8 GB class devices; target warm simple intent <=5 s on supported reference hardware, no guarantee. 100% valid device/action/parameter gating on test corpus; zero unintended sends on malformed/ambiguous inputs. At least 100 bilingual utterances including negatives, noise, mixed language, aliases; target >=95% correct intent for clear utterances; report WER, intent accuracy, false executions and failures. Accessibility 48dp touch targets, scalable text, contrast >=4.5:1 normal text. Offline airplane-mode test after model import. No audio storage by default.

## 6. Sprint roadmap
| Sprint | Epic | Exit gate |
|---|---|---|
| 01 | Bootstrap, design tokens, architecture contracts, hardware spike | build + Rust JNI smoke + physical IR detection |
| 02 | Rust codecs, data importer, catalog, pairing | golden frames, malformed inputs, real TV send |
| 03 | AC full-state, TV and other core controls, favorites | real TV and AC verified, no false ON status |
| 04 | SAF, model lifecycle, local Gemma chat | compatible file loaded, airplane-mode inference, cancel/errors |
| 05 | Tool execution, bilingual STT | end-to-end voice/text on actual AC/TV, ambiguous cases no send |
| 06 | Extended categories, imports, macros, widget | supported profile matrix, macro cancellation, regression |
| 07 | Optional USB learning/LAN feasibility | ship only tested adapters; unsupported marked deferred |
| 08 | Hardening, performance, release | signed release candidate, licenses, QA matrix and reproducible reports |

## 7. Scope exclusions
No custom cloud, accounts, universal Wi-Fi compatibility claims, automatic device state sensing through one-way IR, arbitrary AI shell/network tools, always-listening mic, or speculative hardware drivers. No proprietary Mi Remote database extraction. Only owned/authorized devices.

## 8. Definition of done (copy into each sprint report)
- [ ] OpenSpec requirements/scenarios accepted, tasks mapped to FR IDs
- [ ] Modules and ownership respected; scope changes documented
- [ ] Rust and Kotlin tests/lint/build executed, results attached
- [ ] Physical device tests recorded (model, protocol, OS, observed response)
- [ ] AI/STT privacy and offline regression where applicable
- [ ] UI/accessibility/error states checked
- [ ] No unrelated folder, model binary, secret or generated junk committed
- [ ] Sources/licenses and risks updated; unchecked items explicitly blocked/deferred
- [ ] Sprint output written in designated numbered directory; git diff reviewed

## 9. References — ranked by implementation fit, not stars
1. https://github.com/iodn/android-ir-blaster — Android IR transport and imports.
2. https://github.com/CoriumCake/SimpleRemote — Android remotes, AC and widgets.
3. https://github.com/crankyoldgit/IRremoteESP8266 — AC protocol/state reference, not Android runtime.
4. https://github.com/Lucaslhm/Flipper-IRDB — community IR data; verify dataset license and quality at pinned revision.
5. https://github.com/flipperdevices/IRDB — structured device catalog.
6. https://github.com/regulad/SupIR — Android catalog/IR UX.
7. https://github.com/google-ai-edge/LiteRT-LM — native local LLM and tool calls.
8. https://github.com/google-ai-edge/gallery — Android on-device AI integration reference.
9. https://github.com/ggml-org/whisper.cpp — multilingual offline STT.
10. https://github.com/k2-fsa/sherpa-onnx — alternative offline speech stack.

Official Android: https://developer.android.com/reference/android/hardware/ConsumerIrManager ; https://developer.android.com/training/data-storage/shared/documents-files ; https://developer.android.com/reference/android/speech/SpeechRecognizer ; https://developer.android.com/topic/modularization ; https://developers.google.com/edge/litert-lm/overview . Check licenses separately for code and data; copyleft references are not automatically safe to copy into any license.
