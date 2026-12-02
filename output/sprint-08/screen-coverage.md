# Sprint 08 Screen & State Verification Coverage

| Screen / Component | Clean Crayon Updates | Dark / Light & Scaling | Verification Status |
| :--- | :--- | :--- | :--- |
| `AcRemoteScreen` (`feature/remote`) | Compact `[ - ] [Power] [ + ]`, `[Mode] [Fan] [Swing]`, `[Eco] [More]` layout; 2-col `More controls` sheet + Energy Control (`80%/60%/40%/Off`) + variant switcher; zero protocol jargon | Unit VM tests + Compose unit render verified (`task-8794`); `200%` Dark UI test compiled | `PASS` (JVM + Baseline); `BLOCKED` (Post-fix live screen capture) |
| `TvRemoteScreen` & `UniversalIotControlScreen` | Removed technical protocol/checksum labels from everyday remote view | Module `:feature:remote:lintDebug` + `:feature:remote:testDebugUnitTest` | `PASS` (JVM + Lint) |
| `AssistantScreen` (`Asisten`) | Clean status badge (`● Siap · Lokal`), `ID | EN` toggle, overflow `⋮` menu, grounded `ScheduleProposalCard` (`Buat jadwal` / `Simpan jadwal`), `ActionFeedbackCard`, IME-anchored composer | Unit VM (`AssistantSprint08Test`) + Dark `id-ID` Compose test compiled | `PASS` (JVM + Lint); `BLOCKED` (Post-fix live screen capture) |
| `ToolsSettingsScreen` | Added `Latest Signal Encoded` and `Local AI Runtime & Token Budget` diagnostics rows inside Hardware & Native Engine Diagnostics | `:feature:settings:testDebugUnitTest` + `:feature:settings:lintDebug` | `PASS` (JVM + Lint) |
