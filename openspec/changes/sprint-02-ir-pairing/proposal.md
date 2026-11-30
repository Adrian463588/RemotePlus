## Why

Users need a verified path from an offline candidate profile to a pairing test on compatible hardware. Sprint 01's physical detection gate is deferred by the user. Real TV transmission remains the Sprint 02 exit gate.

## What Changes

- Encode NEC and NECext and parse bounded Flipper v1 parsed/raw files in Rust.
- Add a small offline TV catalog with individually reviewed and pinned profile provenance.
- Browse and search brand/model, test power through Android IR, require explicit confirmation, and save a paired profile in Room.
- Open a paired TV remote and send only the supported commands exposed by its profile.
- Use typed outcomes and bounded waits for dispatch, pairing confirmation and interactive database save.

## Capabilities

### New Capabilities

- `tv-pairing`

## Impact

FR02 is in scope. Sprint 02 establishes the TV subset of FR03, FR05 and FR06 and the local parser portion of FR07. It shows session receipts as groundwork for FR11. AC full state, extended controls, user-facing SAF import/export and durable history follow their PRD sprints. AI and voice require later gates.
