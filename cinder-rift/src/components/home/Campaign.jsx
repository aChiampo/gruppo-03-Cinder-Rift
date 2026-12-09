import { Play, ArrowRight } from 'lucide-react'

export default function Campaign({ onStart }) {
  return (
    <section className="cta-banner">
      <img className="cta-l" src="/img/schermata_campagne.webp" alt="" />
      <div className="hero-shade" />
      <div className="cta-body">
        <h2>CAMPAGNA</h2>
        <p>Affronta la storia di Cinder-Rift in modalità single player. Scopri i segreti del mondo, colleziona nuove carte e migliora il tuo mazzo.</p>
      </div>
      <button className="btn-primary" onClick={onStart}>
        <Play size={18} fill="currentColor" /> INIZIA CAMPAGNA <ArrowRight size={18} />
      </button>
    </section>
  )
}
