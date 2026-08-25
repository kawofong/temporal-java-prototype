# Workflow spec: RuleWorkflow

## 1. Summary

`RuleWorkflow` is an **entity workflow**: one long-lived run per business rule, holding that rule's
state as the source of truth for its whole lifecycle (create → edit → delete). It is durable because
every edit must be re-synced to two flaky stores (a database and a cache) without losing writes or
leaving the stores inconsistent, and because the rule outlives any single request.

A business rule comprises:

- `ruleId` (uuid) — immutable, the business key
- `condition` (string) — mutable
- `consequence` (string) — mutable
- `description` (string) — mutable
- `version` (string, `v1`/`v2`/…) — workflow-owned, auto-bumped; never set by a caller
- `status` (`ACTIVE` | `INACTIVE`) — workflow-owned; `ACTIVE` on create, `INACTIVE` on delete

## 2. Trigger & input

- **Started by:** REST call — `POST /api/v1/rules`
- **Business key:** `ruleId` (uuid, **supplied by the caller**) → workflow id `rule/{ruleId}`. A
  retried start with the same `ruleId` dedupes onto the existing run.
- **Input fields** (`RuleDefinition`):
  - `ruleId` : String — caller-generated uuid
  - `condition` : String — non-blank
  - `consequence` : String — non-blank
  - `description` : String — optional

`version` and `status` are **not** inputs: a new rule always starts at `v1` / `ACTIVE`.

## 3. State & query

- **Observable state** (`RuleState`, returned by `getRule()`): `ruleId`, `condition`, `consequence`,
  `description`, `version`, `status`, plus `pendingCommands` (queue depth, so the UI can show a
  re-sync in flight).
- **Phases / statuses:**
  - `ACTIVE` — created, and after every successful edit
  - `INACTIVE` — deleted; the run then completes
  - a validation failure is terminal and never reaches `ACTIVE` (see §8)

## 4. Steps

1. **Workflow code — `validate(RuleDefinition)`** (sequential, first step). Plain in-memory
   validation, not an activity: it touches no external system, so it runs directly on the workflow
   thread. Rejects a blank `condition` or `consequence`, or a malformed `ruleId`, by throwing
   `ApplicationFailure.newNonRetryableFailure` → the workflow fails without writing to any store.
2. **Parallel fan-out — initial sync at `v1`.** `Async.function(writeDb, …)` +
   `Async.function(writeCache, …)` → `Promise.allOf(…).get()`. Both are required; both retry with
   the default policy until they succeed. Mirrors the booking `reserve` step.
   - **Idempotency key:** `(ruleId, version)` — a retry after a partial success overwrites the same
     record rather than duplicating it.
3. **Wait — the command loop.** `Workflow.await(() -> queue.peek() != null)` over a
   `WorkflowQueue<Command>` (`Workflow.newWorkflowQueue(QUEUE_CAPACITY)`). Each update handler stamps
   its command with a unique `commandId` (`Workflow.randomUUID()` — deterministic in workflow code),
   `offer`s it onto the queue, and then waits. The loop drains the queue **one command at a time**, so
   the DB+cache writes are serialized and the version sequence is deterministic. (Update handlers can
   interleave at await points, which is exactly why the work happens in the loop rather than inside
   the handler.)

   Two deliberate choices about how the queue is used:
   - **`peek()`/`poll()`, not the blocking `take()`.** `take()` would park the loop on the queue
     alone, so the continue-as-new triggers in §4 step 6 could never wake it and an idle rule would
     never roll.
   - **`offer()`, not the blocking `put()`.** A handler parked inside `put()` on a full queue could
     still be waiting when a delete ends the run, stranding it on an outcome nobody will record. A
     full queue instead fails that edit with a non-retryable `RuleBusy`, so every handler's fate stays
     in the loop's hands. `QUEUE_CAPACITY` sits far above any real edit burst for one rule.

   `WorkflowQueue` exposes no `size()`, so the `pendingCommands` depth reported to callers is tracked
   in a counter beside the queue: incremented on a successful `offer`, decremented as each command is
   polled off.
4. **Per command:** bump `version` (`v1` → `v2` → …), apply the field change to in-memory state,
   re-run the parallel DB+cache write at the new version, then record the outcome in a
   `Map<String, CommandOutcome> outcomes` keyed by `commandId`.
5. **Per-command completion — required.** A handler must wait for **its own** command only:

   ```java
   String commandId = Workflow.randomUUID().toString();
   if (!queue.offer(new Command(commandId, field, value))) throw /* RuleBusy */;
   Workflow.await(() -> outcomes.containsKey(commandId));
   CommandOutcome outcome = outcomes.remove(commandId);   // remove: keeps state bounded
   if (outcome.failure() != null) throw outcome.failure();
   return outcome.state();
   ```

   It must **not** await `queue.isEmpty()` or a shared "last processed" marker — either would block a
   handler behind unrelated commands enqueued after it, so a fast update would inherit the latency of
   a slow one queued behind it. Removing the entry once read keeps `outcomes` from growing with the
   run. If a command's writes fail permanently, its outcome carries the failure and only *that*
   handler throws; the loop continues.
6. **Continue-as-new.** A single predicate, `shouldContinueAsNew()`, is true when **any** of three
   things holds:
   - a **7-day timer** started once per run has completed (`Workflow.newTimer(CONTINUE_AS_NEW_INTERVAL)`),
   - the **`forceContinueAsNew` signal** has been received (§5), or
   - `Workflow.getInfo().isContinueAsNewSuggested()` — the server's history-size hint.

   The predicate is read inside the command loop's `Workflow.await`, so each trigger also *wakes* the
   loop: a timer completing is a workflow event, which is why an idle rule still rolls on schedule.
   The roll only happens with the queue empty **and** `Workflow.isEveryHandlerFinished()` — both
   evaluated as part of the `await` **condition**, never awaited on their own — then continue-as-new
   carrying `RuleState`.

   That distinction is load-bearing. A handler only finishes once the loop records its outcome, so a
   blocking `Workflow.await(Workflow::isEveryHandlerFinished)` before the roll would deadlock against
   any edit arriving in that window: the loop waits for the handler, the handler waits for the loop.
   As a condition it merely re-evaluates — the loop wakes on the queued edit, drains it, and rolls on
   the next pass.

   Why a fixed cadence and not just the server hint: a rule can sit idle for months, so history size
   alone would leave one run — and the workflow build it is pinned to — alive indefinitely. The timer
   is restarted per run, so every continued run gets a full interval.
7. **Delete.** `deleteRule` enqueues a `DELETE` command and waits on its own `commandId` like any
   other handler. Processing it sets `status = INACTIVE`, bumps the version, and syncs both stores a
   final time; the loop then exits. Anything still queued behind the delete can never be applied, so
   before returning each is settled with a non-retryable `RuleDeleted` failure raised at its own
   caller — leaving them unsettled would strand those handlers on an outcome the loop will never
   record. Only then is `Workflow.await(Workflow::isEveryHandlerFinished)` safe here (unlike before a
   roll): the delete validator already rejects every new edit, so nothing more can enqueue.
8. **Copy Rule — API-level, not a workflow.** `POST /api/v1/rules/{ruleId}/copy` queries the source
   rule via the client, mints a new uuid, and starts a second `RuleWorkflow` with the same
   `condition`/`consequence`/`description` at `v1` / `ACTIVE`. **Not durable between the two calls** —
   if the start fails, nothing retries it. Accepted for the prototype.

## 5. Signals / queries / updates

- **Signals:**
  - `forceContinueAsNew()` — rolls the entity onto a fresh run at the next safe point (queue drained,
    handlers finished), so a long-lived rule can be moved onto a newer workflow build on demand
    instead of waiting out the 7-day cadence. Fire-and-forget and idempotent: it only sets a flag,
    the rule's state and `version` carry over untouched, and re-sending it while a roll is pending
    changes nothing.
- **Queries:**
  - `getRule() → RuleState`
- **Updates** (each returns the post-sync `RuleState`, so the caller sees the new version):
  - `updateCondition(FieldUpdate) → RuleState` — validator rejects a blank value, or any update once
    deletion has been requested
  - `updateConsequence(FieldUpdate) → RuleState` — same validation
  - `updateDescription(FieldUpdate) → RuleState` — blank allowed (clears the description); rejected
    after deletion
  - `deleteRule() → RuleState` — idempotent; a second call on an already-deleting rule is rejected
    by the validator. An edit that loses the race and is still queued when the delete commits fails
    with `RuleDeleted` rather than hanging (§4 step 7)

Each update blocks until **its own** command is processed (§4 step 5) — never until the queue
drains — so the response reflects committed state without inheriting the latency of commands queued
behind it.

## 6. External dependencies (activities & Nexus)

| Activity | Stands in for | In → out | Flaky? |
|---|---|---|---|
| `writeDb` | the rules database | `(ruleId, version, RuleState)` → void | **yes** — fails early attempts |
| `writeCache` | the rules cache | `(ruleId, version, RuleState)` → void | **yes** — fails early attempts |

Both writes are mocked for the prototype and keyed on `(ruleId, version)` so infinite retries are
safe. They are the workflow's **only** activities — validation is in-workflow code (§4). No Nexus
dependency.

## 7. Timeouts & retries

- Activity **start-to-close timeout:** 10s for `writeDb` / `writeCache`.
- **Retry policy:** the default (infinite exponential backoff) for the store writes.
- **Consequence to accept:** with infinite retries, a sick store blocks the update handler, and the
  client's update call times out on the caller's side while the workflow keeps retrying. The UI
  should surface `pendingCommands > 0` rather than treat a client timeout as failure.

## 8. Terminal states

- **Success:** `deleteRule` → `status = INACTIVE`, both stores synced, all handlers finished. The
  `@WorkflowMethod` returns the final `RuleState`. The run stays queryable for the retention period,
  so Copy Rule still works against a deleted rule.
- **Failure:** in-workflow validation throws a non-retryable `ApplicationFailure` → the run fails on
  its first workflow task, before any store write. The REST caller already holds the `ruleId`, so the
  error surfaces on `GET /api/v1/rules/{ruleId}` (workflow failed), not on the start call.

## 9. Search attributes

| Name | Type | Upserted when |
|---|---|---|
| `ruleStatus` | Keyword | at start (`ACTIVE`) and on delete (`INACTIVE`) |

One custom attribute only. `ruleId` needs none — the workflow id is `rule/{ruleId}`, so the built-in
`WorkflowId` already indexes it, and the list flow recovers the `ruleId` by stripping the `rule/`
prefix.

Backs `GET /api/v1/rules` (Visibility list), e.g.:

```
WorkflowType = 'RuleWorkflow' AND ruleStatus = 'ACTIVE'
```

Register `ruleStatus` in the `temporal:dev` mise task, `SEARCH_ATTRIBUTES` in
`scripts/demo-setup.sh`, and each test via `env.registerSearchAttribute(...)`.

Note: `TestWorkflowEnvironment` does not implement `ListWorkflowExecutions` — unit-test the query
-string builder in isolation and verify the list flow against a real dev server.

## 10. App surface (parity)

Derived mechanically from §2/§5 per the *Workflow ⇄ app contract parity* standard:

| Interaction | REST |
|---|---|
| start | `POST /api/v1/rules` |
| `getRule` | `GET /api/v1/rules/{ruleId}` |
| `updateCondition` | `POST /api/v1/rules/{ruleId}/updateCondition` |
| `updateConsequence` | `POST /api/v1/rules/{ruleId}/updateConsequence` |
| `updateDescription` | `POST /api/v1/rules/{ruleId}/updateDescription` |
| `deleteRule` | `POST /api/v1/rules/{ruleId}/deleteRule` |
| `forceContinueAsNew` | `POST /api/v1/rules/{ruleId}/forceContinueAsNew` — 202, no body (signal) |
| list (Visibility) | `GET /api/v1/rules` — beyond the fixed conventions; backed by §9 |
| copy | `POST /api/v1/rules/{ruleId}/copy` — beyond the fixed conventions; API-level, no workflow |
