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
