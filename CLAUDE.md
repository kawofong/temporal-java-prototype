# Temporal Java Prototype — project conventions

A template for prototyping Temporal Workflows with the Java SDK. This file is the contract every
generated workflow must follow. When scaffolding new code, mirror the worked example — the
`booking` and `payment` domains under `io.temporal.prototype` (mapped in `reference/PATTERNS.md`).

## Architecture

- **Java 21 / Gradle multi-module**, Temporal SDK 1.36.0, `temporal-spring-boot-starter`
  (annotation-driven worker auto-discovery), plus a React (Vite) portal.
- **Workflow state is the source of truth.** There is no application database — expose state via
  queries and the Visibility API, not a separate store.
- Modules: `domain/` (workflows, activities, Nexus services, models, constants — plain Java, no
  `@SpringBootApplication`), `workers/` (headless worker), `api/` (Spring REST, Temporal client
  only — starts no workers), `app/` (portal).

## Temporal development — use the temporal-developer skill

For every Temporal primitive and SDK/how-to decision, use the **temporal-developer** skill
(https://github.com/temporalio/skill-temporal-developer) as the source of truth: workflows,
activities, signals, queries, updates (+ validators), `@WorkflowInit`, determinism, retries &
timeouts, Nexus, Saga / compensation, child workflows, timers, continue-as-new, versioning, and the
testing framework. Do **not** restate Temporal rules in this file — consult the skill when writing
or reviewing workflow code, then map its guidance onto the Java SDK by mirroring the `booking` /
`payment` example.

## Project conventions (this template)

Specifics of *this* project that the skill won't know — always apply them alongside the skill's
Temporal guidance:

1. **Spring Boot starter wiring.** Workflow impls are annotated `@WorkflowImpl(taskQueues = "...")`
   and must **not** be `@Component` (Temporal, not Spring, instantiates them). Activity impls are
   `@Component @ActivityImpl(taskQueues = "...")`; Nexus service impls are
   `@Component @ServiceImpl @NexusServiceImpl(taskQueues = "...")`. The `@Component` is **required**
   or the starter never registers the handler — `WorkerWiringTest` guards this.
2. **Task queues.** Each domain owns its own queue-name constants — do not reach into another
   domain's constants. A workflow-centric domain uses a `TaskQueues` holder (see
   `booking/TaskQueues.java`); a Nexus domain keeps its queue name alongside its endpoint (see
   `payment/PaymentNexus.java`). Register every queue in `workers/src/main/resources/application.yml`.
3. **Business-keyed workflow IDs.** Derive the workflow id from a business key (e.g.
   `booking/{tripId}`) so retries and idempotent starts dedupe onto one run.
4. **Register per-environment resources or workflows hang.** Custom **search attributes** must be
   registered in the `temporal:dev` mise task (`--search-attribute name=Type`),
   `scripts/demo-setup.sh` (`SEARCH_ATTRIBUTES`), and each test (`env.registerSearchAttribute(...)`).
   **Nexus endpoints** must be created in `scripts/demo-setup.sh` (local/cloud) and each test
   (`env.createNexusEndpoint(...)`). Endpoint **names** are prefixed via `common/ResourcePrefix`
   (the `RESOURCE_PREFIX` env var, default `temporal-java-prototype`) because they are account-scoped
   on Temporal Cloud — reference the Java constant (e.g. `PaymentNexus.ENDPOINT`), never a raw
   literal, and keep `demo-setup.sh`'s `RESOURCE_PREFIX` default in sync with `ResourcePrefix.DEFAULT`.
5. **Every workflow is reachable from the app.** Wire `api/` **and** `app/` for start + every
   signal/query/update in the same change — see the *Workflow ⇄ app contract parity* standard below.
   Applies to **every** `@WorkflowInterface`, including internal/Nexus-backed ones.

## Workflow ⇄ app contract parity (standard)

Every `@WorkflowInterface` in the project — with **no exemptions** (internal, Nexus-backed, and
child workflows included) — must be reachable from the app: the app can **start** it and
**interact** with it via every `@SignalMethod`, `@QueryMethod`, and `@UpdateMethod` it declares.

The contract lives in four layers that **must always agree and move together in a single change**:

```
@WorkflowInterface method
  ⇄ *Service facade method (WorkflowClient start/signal/query/update)   [api/…/<X>Service.java]
  ⇄ *Controller endpoint + request/response DTO                          [api/…/<X>Controller.java]
  ⇄ app API call (app/src/api.js) + a workflow page                      [app/src/pages/<X>Page.jsx]
  ⇄ registry entry so the home page lists it                             [app/src/workflows.js + App.jsx ROUTES]
```

**Fixed conventions (keep the mapping mechanical):**
- **Start:** `POST /api/v1/<domain>` — body = the workflow-input DTO; returns an id.
- **Query:** `GET /api/v1/<domain>/{id}` for the primary state query;
  `GET /api/v1/<domain>/{id}/<queryName>` for any additional query.
- **Signal:** `POST /api/v1/<domain>/{id}/<signalName>` — body = the signal DTO.
- **Update:** `POST /api/v1/<domain>/{id}/<updateName>` — body = the update DTO; returns the result.
- A workflow whose `@WorkflowMethod` returns a value but declares **no** `@QueryMethod` exposes that
  result via a blocking `GET /api/v1/<domain>/{id}` backed by `WorkflowStub.getResult` ("await
  result"). This is how a purely internal workflow (e.g. the payment `ChargeWorkflow`) still
  satisfies "interact".

**Propagation checklist — when a workflow contract changes, update in the *same* change:**
- workflow **input** type/fields → the start DTO (`Start<X>Request`) + the app start body
- **signal/update** input → that DTO + the app request body for that control
- **query / return `State`** fields → the app field reads + affected UI
- **enum** values used in state (e.g. `TripStatus`) → the JS copies in the app
- **added** workflow method → new facade method + endpoint + DTO + app control
- **removed/renamed** method → delete the now-dead endpoint + app control (no orphans)

On the app side: every call goes through `app/src/api.js` (one function per workflow interaction —
never inline `fetch`); each workflow has its own page under `app/src/pages/` that starts and
interacts with it; and every workflow is listed in the `app/src/workflows.js` registry (rendered by
the home page) and routed in `App.jsx`. Adding/removing a workflow means adding/removing its
`api.js` functions, its page, and its registry+route entry together.

## TDD

Write the test first, run it red, then implement to green. Use the temporal-developer skill for the
Temporal testing framework itself; follow this project's harness pattern in
`booking/BookingWorkflowTest.java` — register search attributes on the env, a worker per task queue,
stand up any Nexus dependency with its own worker + `env.createNexusEndpoint(...)`, then block on
`WorkflowStub.fromTyped(wf).getResult(...)` so the time-skipping server fast-forwards retry backoff.

Note: `TestWorkflowEnvironment` does **not** implement `ListWorkflowExecutions` — unit-test any
Visibility query-string builder in isolation and verify list flows against a real dev server.

## Code comments

Comments explain **WHY, not WHAT**. Remove comments that restate the code; keep/add comments that
capture rationale, non-obvious constraints, or "looks wrong but is intentional" notes — especially
Temporal-specific ones (child-workflow-vs-activity, Nexus routing, search-attribute registration).
**Every file opens with a brief 2-line header comment** describing what it does; that header is a
separate convention and is not subject to the WHY-not-WHAT rule. Keep comments evergreen (no "now",
"previously", ticket numbers).

## Build & test

`mise run test` runs everything and enforces the 80% aggregated coverage gate. The example runs
locally via the sequence in `README.md`.
