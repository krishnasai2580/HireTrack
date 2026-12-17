export default function MetricCard({ label, value, detail, tone = 'violet', icon }) {
  return (
    <article className="metric-card">
      <div className={'metric-icon ' + tone}>{icon}</div>
      <div className="metric-copy"><span>{label}</span><strong>{value}</strong><small>{detail}</small></div>
    </article>
  )
}