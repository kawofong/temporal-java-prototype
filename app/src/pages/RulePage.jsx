// Rule entity workflow page: create a rule, list rules (Visibility), watch one (query, polled), edit
// its fields / delete it (updates), roll it onto a new run (signal), and copy it (API-level). Drives
// RuleWorkflow through app/src/api.js. Each edit returns the post-sync state, so the version bumps
// as writes commit.
import { useEffect, useRef, useState } from 'react'
import Layout from '../components/Layout.jsx'
import { rule } from '../api.js'

const STATUS_CLASS = {
  ACTIVE: 'badge--success',
  INACTIVE: 'badge--danger',
}

function newRuleId() {
  // Caller-supplied uuid business key; the workflow id becomes rule/{ruleId}.
  return crypto.randomUUID()
}

export default function RulePage() {
  const [form, setForm] = useState({
    ruleId: newRuleId(),
    condition: 'temperature > 100',
    consequence: 'raise alarm',
    description: 'overheating guard',
  })
  const [ruleId, setRuleId] = useState(null)
  const [state, setState] = useState(null)
  const [error, setError] = useState(null)
  const [rules, setRules] = useState([])
  const [filter, setFilter] = useState('')
  const [edit, setEdit] = useState({ condition: '', consequence: '', description: '' })
  const pollRef = useRef(null)

  // Query the selected rule on an interval until it is deleted (INACTIVE).
  useEffect(() => {
    if (!ruleId) return undefined
    const tick = async () => {
      try {
        const s = await rule.getRule(ruleId)
        setState(s)
        if (s.status === 'INACTIVE') clearInterval(pollRef.current)
      } catch (e) {
        setError(e.message)
      }
    }
    tick()
    pollRef.current = setInterval(tick, 1000)
    return () => clearInterval(pollRef.current)
  }, [ruleId])

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const setEditField = (k) => (e) => setEdit({ ...edit, [k]: e.target.value })

  const call = (fn) => async () => {
    setError(null)
    try {
      await fn()
    } catch (e) {
      setError(e.message)
    }
  }

  const create = async () => {
    setError(null)
    setState(null)
    try {
      const res = await rule.start(form)
      setRuleId(res.ruleId)
    } catch (e) {
      setError(e.message)
    }
  }

  const refreshList = async () => {
    setError(null)
    try {
      setRules(await rule.list(filter || undefined))
    } catch (e) {
      setError(e.message)
    }
  }

  const copy = async () => {
    setError(null)
    try {
      const res = await rule.copy(ruleId)
      setRuleId(res.ruleId)
    } catch (e) {
      setError(e.message)
    }
  }

  const active = state && state.status === 'ACTIVE'

  return (
    <Layout title="RULE ENTITY" subtitle="ENTITY WORKFLOW &rsaquo; DB + CACHE SYNC &rsaquo; VISIBILITY">
      <main className="grid">
        {/* START — POST /api/v1/rules */}
        <section className="panel">
          <h2 className="panel-title">NEW RULE</h2>
          <label className="field-label" htmlFor="ruleId">RULE ID (uuid)</label>
          <input id="ruleId" className="input" value={form.ruleId} onChange={set('ruleId')} />
          <button className="btn btn--gold" onClick={() => setForm({ ...form, ruleId: newRuleId() })}>
            ↻ NEW ID
          </button>
          {[
            ['condition', 'CONDITION'],
            ['consequence', 'CONSEQUENCE'],
            ['description', 'DESCRIPTION'],
          ].map(([k, label]) => (
            <div key={k}>
              <label className="field-label" htmlFor={k}>{label}</label>
              <input id={k} className="input" value={form[k]} onChange={set(k)} />
            </div>
          ))}
          <button className="btn btn--primary" onClick={create}>▶ CREATE RULE</button>
        </section>

        {/* LIST — GET /api/v1/rules (Visibility) */}
        <section className="panel">
          <div className="panel-head">
            <h2 className="panel-title">RULES</h2>
            <button className="btn btn--gold" onClick={refreshList}>↻ REFRESH</button>
          </div>
          <label className="field-label" htmlFor="filter">STATUS FILTER</label>
          <select id="filter" className="input" value={filter} onChange={(e) => setFilter(e.target.value)}>
            <option value="">all</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="INACTIVE">INACTIVE</option>
          </select>
          {rules.length === 0 && <p className="hint">No rules loaded. Refresh to query Visibility.</p>}
          {rules.map((r) => (
            <div key={r.ruleId} className="detail">
              <span>
                <a href="#/rules" onClick={(e) => { e.preventDefault(); setState(null); setRuleId(r.ruleId) }}>
                  {r.ruleId}
                </a>
              </span>
              <span className={`badge ${STATUS_CLASS[r.status] ?? ''}`}>{r.status}</span>
            </div>
          ))}
        </section>

        {/* QUERY — GET /api/v1/rules/{ruleId} (polled) */}
        {ruleId && (
          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">RULE {ruleId}</h2>
              <span className={`badge ${STATUS_CLASS[state?.status] ?? ''}`}>{state?.status ?? '…'}</span>
            </div>
            <div className="detail"><span>version</span><span>{state?.version ?? '…'}</span></div>
            <div className="detail"><span>condition</span><span>{state?.condition ?? '…'}</span></div>
            <div className="detail"><span>consequence</span><span>{state?.consequence ?? '…'}</span></div>
            <div className="detail"><span>description</span><span>{state?.description || '—'}</span></div>
            <div className="detail"><span>pending syncs</span><span>{state?.pendingCommands ?? 0}</span></div>
          </section>
        )}

        {/* UPDATES — edits + delete + copy */}
        {ruleId && (
          <section className="panel">
            <h2 className="panel-title">INTERACT</h2>

            <div className="action">
              <label className="field-label">
                EDIT FIELDS <span className="tag tag--update">update</span>
              </label>
              <input className="input" value={edit.condition} onChange={setEditField('condition')} placeholder="new condition" />
              <button
                className="btn btn--gold"
                disabled={!active}
                onClick={call(() => rule.updateCondition(ruleId, edit.condition))}
              >
                ✎ CONDITION
              </button>
              <input className="input" value={edit.consequence} onChange={setEditField('consequence')} placeholder="new consequence" />
              <button
                className="btn btn--gold"
                disabled={!active}
                onClick={call(() => rule.updateConsequence(ruleId, edit.consequence))}
              >
                ✎ CONSEQUENCE
              </button>
              <input className="input" value={edit.description} onChange={setEditField('description')} placeholder="new description (blank clears)" />
              <button
                className="btn btn--gold"
                disabled={!active}
                onClick={call(() => rule.updateDescription(ruleId, edit.description))}
              >
                ✎ DESCRIPTION
              </button>
            </div>

            <hr className="divider" />

            <div className="action">
              <label className="field-label">
                ROLL ONTO A NEW RUN <span className="tag tag--signal">signal</span>
              </label>
              <p className="hint">
                Continue-as-new on demand, to move the rule onto a newer worker build. State and
                version carry over; happens on its own every 7 days.
              </p>
              <button
                className="btn btn--gold"
                disabled={!active}
                onClick={call(() => rule.forceContinueAsNew(ruleId))}
              >
                ⟳ FORCE CONTINUE-AS-NEW
              </button>
            </div>

            <hr className="divider" />

            <div className="action">
              <label className="field-label">
                LIFECYCLE <span className="tag tag--update">update</span>
              </label>
              <button className="btn btn--primary" onClick={copy}>⧉ COPY RULE</button>
              <button className="btn btn--gold" disabled={!active} onClick={call(() => rule.deleteRule(ruleId))}>
                ✗ DELETE
              </button>
              {!active && state && <p className="hint">Rule is {state.status}; edits and delete are disabled.</p>}
            </div>
          </section>
        )}

        {error && <p className="error">⚠ {error}</p>}
      </main>
    </Layout>
  )
}
