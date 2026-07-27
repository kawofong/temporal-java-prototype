---
description: Interview the user about a business process and write a Temporal workflow spec
argument-hint: "[optional: one-line description of the process]"
---

You are helping turn a business process into a **Temporal workflow spec** for this Java SDK
prototype. The spec you produce will later be handed to `/scaffold-workflow` to generate code, so
it must be concrete and unambiguous.

Process description from the user (may be empty): $ARGUMENTS

## How to run this

1. Read `docs/specs/TEMPLATE.md` — it defines the exact spec structure you must fill in. Also skim
   `reference/PATTERNS.md` and `CLAUDE.md` so your questions map to primitives this template
   supports (parallel activities, signals/queries/updates, timers, child workflows, Nexus calls,
   search attributes).

2. **Interview the user one question at a time.** Ask the single most important open question,
   wait for the answer, then ask the next. Keep it conversational and short. Cover, in roughly this
   order, only what is still unknown:
   - what the process does and what triggers it; the business key (→ workflow id)
   - the ordered steps, and for each whether it is real work (activity), a parallel fan-out, a
     wait (signal/timer/condition), a call to another domain (child workflow / Nexus), or a branch
   - what a caller needs to observe while it runs (query state + phases)
   - external systems each activity stands in for, and which are expected to be flaky
   - timeouts/retries, terminal states, and any Visibility search attributes
   - Prefer proposing a sensible default and asking the user to confirm over asking open-ended
     questions. Do not ask about things the answers already imply.

3. **Do not write code.** When you have enough to fill every section of the template, stop
   interviewing.

4. Write the completed spec to `docs/specs/<kebab-case-process-name>.md`, following
   `TEMPLATE.md` exactly. Replace every placeholder with concrete values.

5. Show the user the spec path and a short summary, and tell them to review it and then run
   `/scaffold-workflow docs/specs/<name>.md` to generate the prototype. Note anything you assumed
   so they can correct it before scaffolding. Remind them that **every** signal, query, and update
   in the spec will become a REST endpoint and an app control (per the CLAUDE.md *Workflow ⇄ app
   contract parity* standard), so the app surface is derived directly from the contract they define.
