# Temporal patterns in this template

A map from each Temporal primitive to the file that demonstrates it. The worked example is a
**trip booking** across two domains: `io.temporal.prototype.booking` (the app-facing orchestrator)
and `io.temporal.prototype.payment` (reached across a **Nexus** boundary). The booking flow is:

```
validate (sequential) → reserve flight ‖ reserve hotel (parallel) → await confirm/cancel (human)
  → charge via payment Nexus → issue itinerary (sequential) → CONFIRMED
  compensation (Saga): on cancel or a downstream failure, refund + release hotel + cancel flight
```

Copy these shapes when scaffolding a new workflow; delete the `booking` + `payment` domains once you
no longer need the reference.

| Pattern | Where | Notes |
|---|---|---|
| **Workflow interface + impl** | `booking/BookingWorkflow.java`, `BookingWorkflowImpl.java` | `@WorkflowInterface` / `@WorkflowImpl(taskQueues=…)`. |
| **`@WorkflowInit`** | `BookingWorkflowImpl` constructor | State ready before the first workflow task, so early queries work. |
| **Sequential activity** | `BookingWorkflowImpl.bookTrip` (validate, issueItinerary) | Plain `activities.x(...)` calls in order. |
| **Parallel activity** | `BookingWorkflowImpl.bookTrip` (reserve step) | `Async.function(...)` ×2 → `Promise.allOf(...).get()` (flight + hotel concurrently). |
| **Human-in-the-loop (await + signal)** | `BookingWorkflowImpl` `Workflow.await(...)` + `confirm()` / `cancel(...)` | Parks at `AWAITING_CONFIRMATION` until the traveler confirms or cancels. |
| **Update + validator** | `BookingWorkflow.updateItinerary` / `validateUpdateItinerary` | `@UpdateMethod` mutates + returns state; `@UpdateValidatorMethod` rejects late/blank edits. |
| **Query** | `BookingWorkflow.getTrip` / `booking/models/TripState.java` | Mutable POJO returned to observe progress. |
| **Search attributes (Visibility)** | `booking/BookingSearchAttributes.java` | `travelerId`, `tripStatus`, `destination`; must be registered in every environment. |
| **Saga / compensation** | `BookingWorkflowImpl` (`io.temporal.workflow.Saga`) | `addCompensation` after each reservation/charge; `saga.compensate()` on cancel or `TemporalFailure`. |
| **Nexus call (backed by a workflow)** | `payment/PaymentService*.java`, `ChargeWorkflow*.java`, `RefundWorkflow*.java` | `Workflow.newNexusServiceStub`; handlers via `WorkflowRunOperation.fromWorkflowMethod` keyed on the trip id. |
| **Flaky activity + default retries** | `payment/PaymentActivitiesImpl.java` | `chargeCard` fails early attempts; default retry policy drives it to success. |
| **Non-retryable failure** | `payment/PaymentActivitiesImpl` (decline), `booking/BookingActivitiesImpl` (itinerary) | `ApplicationFailure.newNonRetryableFailure(...)` — surfaces to the caller instead of retrying. |
| **Activity interface + impl** | `booking/BookingActivities*.java`, `payment/PaymentActivities*.java` | `@ActivityInterface` + `@Component @ActivityImpl`. |
| **Task-queue constants (domain-owned)** | `booking/TaskQueues.java`, `payment/PaymentNexus.java` | Each domain names its own queue; no domain imports another's constants. |
| **Worker bootstrap (auto-discovery)** | `workers/…/WorkersApplication.java` + `workers/…/application.yml` | Declarative; impls bind to queues via annotations. |
| **Client facade (start/signal/query/update)** | `api/…/BookingService.java`, `BookingController.java` | REST over `WorkflowClient`; business-keyed workflow id. |
| **Start + await result (no query)** | `api/…/PaymentApiService.java`, `PaymentController.java` | For a workflow that returns a value but has no query: block on the typed stub. |
| **App API client** | `app/src/api.js` | One function per workflow interaction; the single place the app mirrors the Java contracts. |
| **App workflow list + pages** | `app/src/workflows.js`, `app/src/pages/*.jsx`, `app/src/App.jsx` (hash router) | Home lists every workflow from the registry; each opens its own start/interact page. |
| **Workflow ⇄ app contract parity** | *standard in `CLAUDE.md`* | Every workflow must be startable + interactable from the app; contract changes propagate through all four layers in one change. |
| **`TestWorkflowEnvironment` harness** | `booking/BookingWorkflowTest.java` | Per-queue workers, in-process Nexus endpoint, time-skipping via `getResult`; covers the happy path + all three compensation paths. |
| **Worker wiring guard** | `WorkerWiringTest.java` | Fails if an `@ActivityImpl`/`@NexusServiceImpl` forgot `@Component`. |

## Primitives not shown here

The example intentionally stays focused. When a spec needs one of these, follow the Temporal Java
docs and the rules in `CLAUDE.md`: **child workflows**, **durable timers** (`Workflow.sleep` /
`Workflow.newTimer`), **continue-as-new** for unbounded histories, **schedules**, and **Visibility
list + paging / batch operations** (which cannot be exercised on `TestWorkflowEnvironment` — verify
against a real dev server).
