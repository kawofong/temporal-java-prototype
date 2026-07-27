# Workflow spec: fleet monitoring for battery devices

## 1. Summary

The fleet monitoring and alerting systems detection-to-actioning pipeline. Telemetry from the company's global energy devices in ingested at scale into time-series DBs, the workflow engine runs signature queries to detect failures, then spawns downstream workflows to act on them.

## 2. Trigger & input

- **Started by:** a Temporal daily schedule
- **Business key:** `fleet-analysis/{uuid}`

## 3. State & query

- Fleet analysis status to highlight which step the workflow has completed.

## 4. Steps

1. Query battery site records
2. Execute telemetry query
3. Create a service ticket
4. Create an alarm

## 5. Signals / queries / updates

- **Queries:** getStatus() → return fleet analysis status

## 6. External dependencies (activities & Nexus)

- Battery database: stores battery site records
- Telemetry store: store telemetry from battery devices
- Service desk: store service ticket and alarm (flaky)

## 7. Timeouts & retries

- Set reasonable Activity start-to-close timeouts
- Use default Activity retry policy

## 8. Terminal states

- The workflow is done after all steps complete successfully. Returns the fleet analysis status.

## 9. Search attributes

None.

## 10. Implementation

Scaffolded into the `io.temporal.prototype.fleet` domain, wired through the API and app per the
*Workflow ⇄ app contract parity* standard in `CLAUDE.md`.

| Layer | Files |
|---|---|
| Workflow | `domain/…/fleet/FleetAnalysisWorkflow.java` (+ `Impl`) — 4 sequential steps, `getStatus()` query |
| Activities | `domain/…/fleet/FleetActivities.java` (+ `Impl`) — battery DB, telemetry store, flaky service desk |
| Models | `domain/…/fleet/models/` — `FleetAnalysisRequest`, `FleetAnalysisState`, `FleetAnalysisStatus`, `BatterySite`, `TelemetryResult`, `ServiceTicket`, `Alarm` |
| Task queue | `fleet-task-queue` (`fleet/TaskQueues.java`, registered in `workers/…/application.yml`) |
| API | `POST /api/v1/fleet` (start), `GET /api/v1/fleet/{id}` (getStatus) — `FleetController` / `FleetService` |
| App | `app/src/pages/FleetPage.jsx`, `fleet` in `app/src/api.js`, entry in `app/src/workflows.js` + route in `App.jsx` |

Business key `fleet-analysis/{uuid}`. No search attributes and no Nexus, so `mise.toml` and
`scripts/demo-setup.sh` are unchanged. The service desk is deliberately flaky; the default Activity
retry policy (§7) retries the ticket + alarm steps to success.

**Daily schedule trigger (§2).** The workflow is a plain workflow; the daily cadence is a Temporal
Schedule created out-of-band. After the worker is running, create it once:

```bash
temporal schedule create \
  --schedule-id fleet-analysis-daily \
  --interval 24h \
  --workflow-id fleet-analysis/daily \
  --task-queue fleet-task-queue \
  --type FleetAnalysisWorkflow \
  --input '{"region":"us-west"}'
```

The schedule appends each nominal fire time to the workflow id, so every daily run is a distinct
execution. Trigger one immediately with `temporal schedule trigger --schedule-id
fleet-analysis-daily`, or start an ad-hoc run from the app's **Fleet Analysis** page.
