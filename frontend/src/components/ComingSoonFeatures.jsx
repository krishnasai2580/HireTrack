const upcomingFeatures = [
  {
    icon: '✦',
    name: 'AI Chat Assistant',
    description: 'Get guided help exploring career resources and making the most of HireTrack.',
    tone: 'assistant',
  },
  {
    icon: '▣',
    name: 'Video Interview Room',
    description: 'A dedicated space for candidates and hiring teams to meet for interviews.',
    tone: 'interview',
  },
]

export default function ComingSoonFeatures({ compact = false }) {
  return (
    <section className={`coming-soon-section${compact ? ' coming-soon-compact' : ''}`} aria-labelledby="coming-soon-title">
      <div className="coming-soon-heading">
        <div>
          <p className="eyebrow">ON THE HORIZON</p>
          <h2 id="coming-soon-title">More ways to move forward</h2>
        </div>
        <span className="coming-soon-note">Coming soon to HireTrack</span>
      </div>
      <div className="coming-soon-grid">
        {upcomingFeatures.map((feature) => (
          <article className={`coming-soon-card coming-soon-${feature.tone}`} key={feature.name}>
            <span className="coming-soon-icon" aria-hidden="true">{feature.icon}</span>
            <div className="coming-soon-copy">
              <div className="coming-soon-title-row">
                <h3>{feature.name}</h3>
                <span className="coming-soon-badge">Coming Soon</span>
              </div>
              <p>{feature.description}</p>
            </div>
          </article>
        ))}
      </div>
    </section>
  )
}
