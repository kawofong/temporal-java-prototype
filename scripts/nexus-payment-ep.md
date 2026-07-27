# payment-ep

Nexus endpoint for the **payment** domain (registered as `<RESOURCE_PREFIX>-payment-ep`, default
`temporal-java-prototype-payment-ep`). The booking domain calls it across the Nexus boundary to
charge and refund travelers instead of owning payment logic itself.

Backing service: `PaymentService`, hosted on task queue `payment-task-queue`.

## Operations

### `charge`

Charges the traveler for a trip, backed by a workflow that drives a (mocked, deliberately flaky)
payment gateway to success through Temporal's retries — or declines non-retryably.

- **Request:** `ChargeRequest`
- **Response:** `ChargeResult`

### `refund`

Reverses a prior charge — the compensation the booking saga invokes when a later step fails.

- **Request:** `RefundRequest`
- **Response:** `RefundResult`
