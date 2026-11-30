# AGENTS.md — RemotePlus engineering constitution

## Mission and precedence
Read PRD.md, architecture.md, design.md and this file before edits. Existing approved OpenSpec requirements are canonical for behavior; reconcile conflicts explicitly before implementation. Work only inside the designated repository root. Preserve existing user changes. KISS, YAGNI, DRY, SOLID, clean MVVM, secure-by-default and evidence-based completion. No speculative framework, duplicated protocol implementation, unrelated refactor or placeholder success.

## Spec-driven workflow
Use OpenSpec (https://github.com/Fission-AI/OpenSpec) as sole canonical change tracker. Superpowers (https://github.com/obra/superpowers) for brainstorming, small plans, test-driven implementation, debugging, independent review and verification. Adopt Spec Kit (https://github.com/github/spec-kit) constitution/specify/plan/tasks/analyze principles within OpenSpec; do not initialize a parallel .specify tree. If existing repo uses Spec Kit instead, retain it as canonical and do not duplicate. Inspect installed version/help before running CLI commands; never invent slash commands. Typical OpenSpec flow: propose → scenarios/design/tasks → apply → verify → archive after evidence. Requirements use Given/When/Then with negative cases and FR IDs.

Ponytail approach: smallest useful change, remove needless wrappers and dependencies. Craftsman approach: meaningful names, small functions, explicit invariants and reproducible tests. Exact named Ponytail/Craftsman skill packages are not assumed installed or verified; inspect local skill registry, use reviewed equivalent if unavailable. RTK (https://github.com/rtk-ai/rtk) optional token-saving CLI for verbose commands; verify binary and `rtk --help`; do not hide failing output, preserve full logs for failures. Never install unreviewed skills from random URLs. Do not confuse RTK with app runtime.

## Tooling and MCP
Android Studio, Gradle wrapper, JDK/NDK compatible with AGP, Rust stable pinned toolchain, cargo-ndk, adb, Git, GitHub CLI (`gh`), Python only for build-time catalog conversion, emulator and physical IR Android phone. Optional dev MCP: filesystem scoped to repo; GitHub read-only for issues/PRs until authorized; Context7 for current SDK docs; Android/ADB MCP only if trusted and explicitly scoped, otherwise native adb; no unrestricted shell MCP or production secrets. Reference servers: https://github.com/modelcontextprotocol/servers ; https://github.com/github/github-mcp-server ; https://github.com/upstash/context7 . Review permissions, pin versions, use least privilege, don't commit tokens. Never install all tools blindly; use only needed per sprint. No MCP server embedded in Android app; local tool calling uses typed internal APIs.

## Multi-agent ownership
Lead owns specs, app wiring, dependency graph, shared contracts, final integration. Rust agent owns native/ir-core + ir-jni; transport agent owns core/remote + nativebridge (bridge ABI coordinated with Rust agent); device agent owns feature/devices and core/database; UI agent owns feature/remote and designsystem; AI agent owns core/ai and feature/assistant; speech agent owns core/speech; QA agent reviews and runs tests, owns current sprint evidence. Single writer per file, shared changes via lead, no parallel root Gradle changes. Use branches only when supported by current workspace; do not create sibling worktrees or projects. Merge sequentially through reviewed patches. Never reset user changes or push without explicit permission. Read git status before edits; no destructive cleanup.

## Sprint execution prompt
Implement only approved sprint from PRD. Inspect current code and installed skills; identify minimal gap and write acceptance scenarios. Allocate disjoint module ownership. Add failing tests for behavior, implement smallest working solution, run module tests then integration, inspect real hardware evidence, review security and accessibility. Record commands, results and unresolved issues. Do not advance to next sprint until gate passes or user explicitly accepts deferral. Do not report unsupported hardware as verified.

## Clean output contract
Use exactly `output/sprint-NN/` inside repo, leading zero and monotonic numbering. Existing sprint revisions go in `output/sprint-NN/revision-01/`, `revision-02/`, only when necessary; never create sibling project folders. Each completed sprint contains `summary.md` (scope, FR IDs, decisions, git diff), `checklist.md` (actual status), `test-results.md` (commands, exit codes, environment, physical device observations), `evidence/` only if needed (screenshots/logs, redacted). Canonical proposal/spec/tasks stay under openspec, link to them rather than copying. Do not create empty future directories. Build artifacts stay in standard ignored build directories, release APK only copied into sprint evidence if needed. Keep models and user data outside git. Do not delete unrelated folders to enforce cleanliness.

## Mandatory checks
- [ ] Requirements and acceptance scenarios reviewed
- [ ] No out-of-scope changes, duplicated modules or unmanaged directories
- [ ] Kotlin/Rust unit tests, lint and build executed with actual exit codes
- [ ] JNI and physical IR integration verified for changed protocols or marked blocked
- [ ] AI tool validation, ambiguity, offline and privacy tested when applicable
- [ ] UI state, accessibility, language and error cases tested
- [ ] License/provenance, dependencies, model artifacts and permissions audited
- [ ] No secrets, audio, model weights, caches or private logs committed
- [ ] Final diff independently reviewed, output folder completed
- [ ] Git status and remaining blockers recorded; no fabricated check marks

Use PASS / FAIL / BLOCKED / NOT RUN / N/A with rationale. A checklist is not proof; attach evidence. Commit only if authorized and after checks. Never claim all tests passed if hardware, model, tooling or permissions unavailable.
