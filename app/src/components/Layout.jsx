// Shared page chrome: the retro header (title + subtitle) plus an optional back link to the
// workflow list. Every page renders its content as children below the header.

export default function Layout({ title, subtitle, back = true, children }) {
  return (
    <>
      <header className="header">
        <div>
          {back && <a className="back-link" href="#/">&lsaquo; WORKFLOWS</a>}
          <h1 className="header-title">{title}</h1>
          <p className="header-sub">{subtitle}</p>
        </div>
        <div className="header-stars">★ ✦ ★ ✦ ★</div>
      </header>
      {children}
    </>
  )
}
