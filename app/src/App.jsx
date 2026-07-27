// App shell: a tiny hash router (no dependency) that shows the workflow list (home) or a single
// workflow's page. Each workflow page lets the user start and interact with that workflow.
import { useEffect, useState } from 'react'
import './App.css'
import Home from './pages/Home.jsx'
import BookingPage from './pages/BookingPage.jsx'
import ChargePage from './pages/ChargePage.jsx'
import RefundPage from './pages/RefundPage.jsx'
import FleetPage from './pages/FleetPage.jsx'

// route -> page component. Keep in sync with app/src/workflows.js.
const ROUTES = {
  '/fleet': FleetPage,
  '/booking': BookingPage,
  '/charge': ChargePage,
  '/refund': RefundPage,
}

function useHashRoute() {
  const [route, setRoute] = useState(() => window.location.hash.slice(1) || '/')
  useEffect(() => {
    const onHash = () => setRoute(window.location.hash.slice(1) || '/')
    window.addEventListener('hashchange', onHash)
    return () => window.removeEventListener('hashchange', onHash)
  }, [])
  return route
}

export default function App() {
  const route = useHashRoute()
  const Page = ROUTES[route] ?? Home
  return (
    <div className="page">
      <Page />
    </div>
  )
}
