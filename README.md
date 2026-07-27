# Temporal Java Prototype

A reusable template for prototyping **Temporal Workflows with the Java SDK**.

## What's in the box

- **Tech stack:** 3-module Temporal Spring Boot project - `domain/`, `workers/`, `api/` — plus a React (Vite) app.
- **End-to-end example:** a **trip-booking** application across two domains — `booking` (orchestrator)
  and `payment` (reached over **Nexus**) — that supports local dev and Temporal Cloud. It showcases
  sequential + parallel activities, human-in-the-loop (await + signal), update (+validator), query,
  search attributes, and **compensation via the Temporal Saga**. See `reference/PATTERNS.md`.
- **Claude tooling:** `/spec-workflow` writes a spec; `/scaffold-workflow` turns it into workflow, activity, and test code.

## Prerequisites

- [`mise`](https://mise.jdev/)

## Installation

1. Run `mise` to install the pinned toolchain from `mise.toml`:

    ```bash
    mise install
    ```

1. Install the `app` dependencies:

    ```bash
    mise run app:install
    ```

## Run it locally

1. Each command in its own terminal, in order:

    ```bash
    mise run temporal:dev     # local Temporal dev server (registers the search attribute)
    mise run demo:setup       # create the search attributes and Nexus endpoint
    mise run temporal:worker  # the worker
    mise run api              # the REST API on :8080
    mise run app:dev          # the React portal
    ```

Then drive the example from the app. Open the portal at the URL printed by `mise run app:dev` — the
home page lists every workflow; click one to open its page and start + interact with it.

Watch the workflow history in the Temporal UI (linked from the `temporal:dev` output) to see the
parallel reservations, the human-in-the-loop wait, the cross-domain Nexus charge with retries, and —
on a cancel or forced failure — the Saga compensations fire.

## Build a prototype from your own process

In Claude Code, run:

```
/spec-workflow
```

Answer the interview questions about your business process. Claude writes a spec to
`docs/specs/<your-process>.md`. Review it, then run:

```
/scaffold-workflow docs/specs/<your-process>.md
```

Claude generates the workflow, activities, models, constants, a `TestWorkflowEnvironment` test, and
the API + app wiring, following the conventions in `CLAUDE.md` and mirroring the booking/payment
example. Delete the `booking` and `payment` domains once you no longer need the reference.

## Tests

```bash
mise run test
```

## Temporal Cloud

Copy `.env.cloud.example` to `.env.cloud` and fill it in, then:

```bash
mise run temporal:cloud:setup    # provision the namespace (search attribute + Nexus endpoint)
MISE_ENV=cloud mise run temporal:worker
MISE_ENV=cloud mise run api
```

**`RESOURCE_PREFIX`** — Nexus endpoints are shared across a Temporal Cloud account, so their names
are prefixed with `RESOURCE_PREFIX` (default `temporal-java-prototype`) to keep deployments from
colliding. Override it to give your deployment unique endpoint names — set it in `.env.cloud` for
cloud, or `export RESOURCE_PREFIX=<your-prefix>` in your shell for local. The app and
`demo-setup.sh` read the same variable, so they always agree.
