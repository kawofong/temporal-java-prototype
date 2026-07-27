// Home page: lists every workflow in the project (from the workflows registry). Clicking a card
// navigates to that workflow's page to start and interact with it.
import Layout from '../components/Layout.jsx'
import { WORKFLOWS } from '../workflows.js'

export default function Home() {
  return (
    <Layout title="TEMPORAL PROTOTYPE" subtitle="WORKFLOWS" back={false}>
      <main className="wf-grid">
        {WORKFLOWS.map((wf) => (
          <a key={wf.route} className="wf-card" href={`#${wf.route}`}>
            <div className="wf-card-head">
              <span className="wf-card-icon">{wf.icon}</span>
              <span className="wf-card-domain">{wf.domain}</span>
            </div>
            <h2 className="wf-card-title">{wf.title}</h2>
            <p className="wf-card-tagline">{wf.tagline}</p>
            <p className="wf-card-workflow">▸ {wf.workflow}</p>
          </a>
        ))}
      </main>
    </Layout>
  )
}
