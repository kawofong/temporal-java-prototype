---
description: Generate a Temporal workflow prototype (code + test + wiring) from an approved spec
argument-hint: "docs/specs/<name>.md"
---

Generate a runnable Temporal workflow prototype from an approved spec, following this project's
conventions exactly.

Spec file: $ARGUMENTS

## Steps

1. **Read the spec** at the path above. If no path was given, list `docs/specs/*.md` (excluding
   `TEMPLATE.md`) and ask which one. Then read `CLAUDE.md` (project conventions) and
   `reference/PATTERNS.md`, use the **temporal-developer** skill
   (https://github.com/temporalio/skill-temporal-developer) for the Temporal primitives you'll
   need, and open the matching example files under
   `domain/src/main/java/io/temporal/prototype/booking/` and `.../payment/` to mirror their
   structure (the booking + payment domains are the worked example).

2. **Confirm the plan.** Briefly list the files you will create and the task queue / workflow-id /
   search-attribute names you will use, so the user can catch naming issues before you write code.
   Choose a new package `io.temporal.prototype.<domain>` — do not modify the `booking`/`payment`
   example domains.

3. **Write the test first (TDD).** Create a `TestWorkflowEnvironment` test that encodes the spec's
   happy path and key branches, modeled on `booking/BookingWorkflowTest.java` (register search
   attributes, a worker per task queue, any Nexus dependency + `createNexusEndpoint`, drive
   signals, block on `getResult`). Run it and confirm it fails for the right reason.

4. **Implement to green.** Create, mirroring the example and obeying every rule in `CLAUDE.md`:
   - the `@WorkflowInterface` + `@WorkflowImpl` (with `@WorkflowInit`), signals/queries/updates
   - `@ActivityInterface` + `@Component @ActivityImpl`
   - model records / a mutable state POJO for the query
   - a `TaskQueues` constant and, if used, a `SearchAttributes` helper and Nexus service + backing
     workflow keyed on the business id
   Only write enough to pass the test; refactor while keeping it green.

5. **Wire it up** so it runs end-to-end:
   - add each new task queue to `workers/src/main/resources/application.yml`
   - add any new search attribute to the `temporal:dev` task in `mise.toml` and to
     `SEARCH_ATTRIBUTES` in `scripts/demo-setup.sh`; add any new Nexus endpoint to
     `create_nexus_endpoints` in `demo-setup.sh` (+ a `scripts/nexus-<name>-ep.md`)
   - **Wire `api/`** — add a `WorkflowClient` service facade + REST controller mirroring
     `BookingController` / `BookingService`, following the fixed path/DTO conventions in the CLAUDE.md
     *Workflow ⇄ app contract parity* standard: a start endpoint, a query endpoint for each
     `@QueryMethod`, and a `POST /{id}/<name>` endpoint for each `@SignalMethod`/`@UpdateMethod`. A
     workflow that returns a value but has no query gets a blocking "await result" `GET`.
   - **Wire `app/`** (required — this is part of the contract, not optional): add one function per
     workflow interaction to `app/src/api.js`; add a page `app/src/pages/<X>Page.jsx` with a control
     per interaction (start + each signal/query/update), mirroring `BookingPage.jsx` /
     `ChargePage.jsx` and using the shared `components/Layout.jsx`; register the workflow in
     `app/src/workflows.js` (so the home page lists it) and add its route to `ROUTES` in
     `app/src/App.jsx`. Do **not** inline `fetch` — go through `api.js`.
   - This applies to **every** workflow you create, including internal/Nexus-backed ones.

6. **Verify.** Run `mise run test` (must pass + hold the 80% coverage gate) and `npm run build` in
   `app/`. Confirm parity: every `@WorkflowInterface` method has an `api/` endpoint and an `app/`
   control. Then tell the user how to exercise it locally (the `mise run temporal:dev / demo:setup /
   temporal:worker / api / app:dev` sequence) and that they can delete the `booking`/`payment`
   example domains once they no longer need the reference.

## Modifying an existing workflow

If instead of scaffolding a new workflow you are **changing an existing workflow's contract**
(inputs, a signal/query/update signature, adding or removing a method), you must still hold the
parity standard: walk the **propagation checklist** in CLAUDE.md and update all four layers
(`@WorkflowInterface` → `*Service` → `*Controller` + DTO → `app/src/api.js` + the workflow's page in
`app/src/pages/`) in the same
change. Remove endpoints and app controls for any method you delete — leave no orphans.

Never use `--no-verify`. Do not rewrite the existing booking/payment example or unrelated code.
