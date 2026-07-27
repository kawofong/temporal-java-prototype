// Registry of every workflow the app can start + interact with. The home page renders this list
// and the router (App.jsx) maps each `route` to a page. Keep this in sync with the project's
// @WorkflowInterface types — one entry per workflow — per the "Workflow <-> app contract parity"
// standard in CLAUDE.md. To surface a newly scaffolded workflow: add an entry here, add its calls
// to api.js, and add a page under pages/ wired into App.jsx's ROUTES.
export const WORKFLOWS = [
  {
    route: '/fleet',
    icon: '🔋',
    title: 'Fleet Analysis',
    domain: 'fleet',
    workflow: 'FleetAnalysisWorkflow',
    tagline: 'Query battery sites, run the telemetry signature query, then open a ticket + alarm on the flaky service desk.',
  },
  {
    route: '/booking',
    icon: '✈',
    title: 'Trip Booking',
    domain: 'booking',
    workflow: 'BookingWorkflow',
    tagline: 'Reserve flight + hotel in parallel, confirm the price, pay over Nexus — with Saga compensation.',
  },
  {
    route: '/charge',
    icon: '⚙',
    title: 'Payment Charge',
    domain: 'payment',
    workflow: 'ChargeWorkflow',
    tagline: 'Charge a card. The flaky gateway is retried to success by Temporal.',
  },
  {
    route: '/refund',
    icon: '↩',
    title: 'Payment Refund',
    domain: 'payment',
    workflow: 'RefundWorkflow',
    tagline: 'Reverse a prior charge (the compensation the booking saga uses).',
  },
]
