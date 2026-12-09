import { Swords, ArrowRight } from 'lucide-react'

export default function NewChallengeBanner({ onClick }) {
  return (
    <section className="hero">
      <img className="hero-bg" src="/img/Sfondi/schermata_sfide.jpg" alt="" />
      <div className="hero-shade" />
      <div className="hero-body">
        <span className="badge-offline"><Swords size={14} /> SFIDE</span>
        <h1>NUOVA SFIDA</h1>
        <p>Metti alla prova il tuo mazzo contro altri giocatori e scala la classifica!</p>
        <button className="btn-primary" onClick={onClick}>
          <Swords size={18} /> NUOVA SFIDA <ArrowRight size={18} />
        </button>
      </div>
    </section>
  )
}
