# Workflow spec: <process name>

> Fill this in via `/spec-workflow` (Claude interviews you) or by hand. `/scaffold-workflow` reads
> a completed copy of this form to generate code. One spec = one workflow.

## 1. Summary

One or two sentences: what business process this workflow orchestrates and why it is durable.

## 2. Trigger & input

- **Started by:** (e.g. REST call, another workflow, a schedule)
- **Business key:** the field that makes each run unique → becomes the workflow id (`<prefix>/{key}`)
- **Input fields:** name : type — description

## 3. State & query

- **Observable state:** the fields callers need to see while it runs (returned by the query)
- **Phases / statuses:** the lifecycle values the run moves through

## 4. Steps

Ordered list. For each step, note the type:

- **Activity** (does I/O / external work) — name, inputs, output, idempotency key
- **Parallel fan-out** — which activities run concurrently and how results are aggregated
- **Wait** — what it waits for (a signal, a timer, a condition)
- **Child workflow / Nexus call** — which domain it calls and the business id it keys on
- **Decision / branch** — the condition and each branch's outcome

## 5. Signals / queries / updates

- **Signals:** name(payload) — what it changes; is it idempotent?
- **Queries:** name() → return type
- **Updates:** name(payload) → return type — validation rules

## 6. External dependencies (activities & Nexus)

For each: what real system it stands in for (mock for the prototype), inputs/outputs, and whether it
is expected to be flaky (drives retries).

## 7. Timeouts & retries

- Set reasonable Activity start-to-close timeouts
- Use the default Activity retry policy (infinite exponential backoff)

## 8. Terminal states

What "done" looks like (success and failure) and what the workflow returns.

- The workflow is "done" after all steps complete successfully.

## 9. Search attributes

Any custom attributes to upsert for Visibility (name : Keyword/Int/… ). Remember: register them in
`temporal:dev`, `demo-setup.sh`, and each test.
