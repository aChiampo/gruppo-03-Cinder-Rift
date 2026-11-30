import React from "react";

const styles = `
  * { box-sizing: border-box; }
  .cr-landing {
    min-height: 100vh;
    background: #0d1b2a;
    color: #f4f6fb;
    font-family: Inter, Arial, sans-serif;
    overflow: hidden;
  }
  .cr-landing a { color: inherit; text-decoration: none; }
  .cr-container { width: min(1180px, calc(100% - 40px)); margin: 0 auto; }
  .cr-header {
    height: 82px; display: flex; align-items: center; justify-content: space-between;
    border-bottom: 1px solid rgba(255,255,255,.09);
  }
  .cr-logo { font-size: 23px; font-weight: 900; letter-spacing: 2px; }
  .cr-logo span { color: #60a5fa; }
  .cr-nav { display: flex; align-items: center; gap: 27px; color: #c4ccda; font-size: 14px; }
  .cr-nav a:hover { color: #fff; }
  .cr-login { border: 1px solid #53647b; border-radius: 8px; padding: 10px 17px; background: transparent; color: inherit; font: inherit; cursor: pointer; }
  .cr-button {
    display: inline-flex; align-items: center; justify-content: center; border: 0;
    border-radius: 9px; background: #2563eb; color: white; font: inherit; font-weight: 800;
    letter-spacing: .7px; padding: 15px 25px; cursor: pointer;
    box-shadow: 0 8px 25px rgba(37,99,235,.25); transition: .2s ease;
  }
  .cr-button:hover { background: #3b82f6; transform: translateY(-2px); }
  .cr-button-large { min-width: 220px; min-height: 58px; font-size: 18px; }
  .cr-hero {
    min-height: 590px; display: grid; grid-template-columns: 1.05fr .95fr;
    align-items: center; gap: 45px; padding-top: 55px; padding-bottom: 65px;
  }
  .cr-eyebrow { color: #60a5fa; font-size: 12px; font-weight: 800; letter-spacing: 3px; text-transform: uppercase; }
  .cr-hero h1 { font-size: clamp(42px, 6vw, 72px); line-height: .99; margin: 18px 0; letter-spacing: -2px; }
  .cr-hero h1 span { color: #60a5fa; }
  .cr-hero p { max-width: 520px; color: #b8c2d1; font-size: 17px; line-height: 1.7; margin: 0 0 30px; }
  .cr-hero-image {
    min-height: 420px; border: 1px solid rgba(96,165,250,.35); border-radius: 18px;
    background: #142235; display: flex; align-items: center; justify-content: center;
    overflow: hidden; box-shadow: 0 20px 70px rgba(0,0,0,.3);
  }
  .cr-hero-image img { width: 100%; height: 420px; object-fit: cover; color: #b8c2d1; text-align: center; }
  .cr-section { padding: 82px 0; }
  .cr-section-alt { background: #111f31; border-top: 1px solid rgba(255,255,255,.06); border-bottom: 1px solid rgba(255,255,255,.06); }
  .cr-section-heading { text-align: center; max-width: 690px; margin: 0 auto 42px; }
  .cr-section-heading h2 { font-size: clamp(28px, 4vw, 42px); margin: 10px 0 12px; }
  .cr-section-heading p { color: #aeb9c9; line-height: 1.7; margin: 0; }
  .cr-grid-3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 20px; }
  .cr-card { background: #1b2a3e; border: 1px solid rgba(255,255,255,.08); border-radius: 14px; padding: 27px; }
  .cr-card-icon { width: 48px; height: 48px; border-radius: 12px; display: grid; place-items: center; background: rgba(37,99,235,.18); color: #79aaff; font-size: 23px; margin-bottom: 20px; }
  .cr-card h3 { margin: 0 0 10px; font-size: 20px; }
  .cr-card p { color: #aeb9c9; line-height: 1.65; margin: 0; }
  .cr-factions { display: grid; grid-template-columns: repeat(5, 1fr); gap: 14px; }
  .cr-faction { background: #1b2a3e; border: 1px solid rgba(255,255,255,.08); border-radius: 12px; overflow: hidden; }
  .cr-faction img { display: block; width: 100%; height: 175px; object-fit: cover; color: #b8c2d1; text-align: center; }
  .cr-faction strong { display: block; padding: 15px 10px; text-align: center; font-size: 14px; }
  .cr-modes { display: grid; grid-template-columns: 1fr 1fr; gap: 22px; }
  .cr-mode { overflow: hidden; padding: 0; }
  .cr-mode img { display: block; width: 100%; height: 230px; object-fit: cover; color: #b8c2d1; text-align: center; }
  .cr-mode-content { padding: 24px; }
  .cr-mode-content h3 { margin: 0 0 9px; font-size: 22px; }
  .cr-mode-content p { margin: 0; color: #aeb9c9; line-height: 1.65; }
  .cr-cta { text-align: center; padding: 90px 20px; background: radial-gradient(ellipse at center, rgba(37,99,235,.2), transparent 65%); }
  .cr-cta h2 { font-size: clamp(30px, 5vw, 48px); margin: 0 0 14px; }
  .cr-cta p { color: #b8c2d1; margin: 0 auto 28px; line-height: 1.6; }
  .cr-footer { border-top: 1px solid rgba(255,255,255,.09); padding: 28px 0; color: #8997aa; font-size: 13px; }
  .cr-footer-inner { display: flex; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
  .cr-footer-links { display: flex; gap: 20px; }
  @media (max-width: 850px) {
    .cr-nav { gap: 14px; }
    .cr-hero { grid-template-columns: 1fr; min-height: auto; }
    .cr-hero-image { min-height: 300px; }
    .cr-hero-image img { height: 300px; }
    .cr-factions { grid-template-columns: repeat(3, 1fr); }
  }
  @media (max-width: 600px) {
    .cr-container { width: min(100% - 28px, 1180px); }
    .cr-header { height: auto; min-height: 75px; flex-wrap: wrap; gap: 12px; padding: 15px 0; }
    .cr-nav { width: 100%; order: 3; overflow-x: auto; padding-bottom: 5px; }
    .cr-login { margin-left: auto; }
    .cr-hero { padding-top: 55px; gap: 30px; }
    .cr-grid-3, .cr-modes { grid-template-columns: 1fr; }
    .cr-factions { grid-template-columns: repeat(2, 1fr); }
    .cr-section { padding: 60px 0; }
    .cr-faction img { height: 145px; }
    .cr-footer-inner { flex-direction: column; }
  }
`;

export default function LandingPage({ onLogin }) {
  return (
    <div className="cr-landing">
      <style>{styles}</style>

      <header className="cr-container cr-header">
        <a className="cr-logo" href="#home" aria-label="Cinder Rift home">
          CINDER <span>RIFT</span>
        </a>

        <nav className="cr-nav" aria-label="Navigazione principale">
          <a href="#gioco">Il gioco</a>
          <a href="#fazioni">Fazioni</a>
          <a href="#modalita">Modalità</a>
        </nav>

        <button className="cr-login" type="button" onClick={onLogin}>Accedi</button>
      </header>

      <main>
        <section className="cr-container cr-hero" id="home">
          <div>
            <div className="cr-eyebrow">Il gioco di carte strategico</div>
            <h1>COSTRUISCI IL TUO MAZZO.<br /><span>DOMINA IL RIFT.</span></h1>
            <p>
              Colleziona creature, scegli i tuoi equipaggiamenti e prepara la tua
              strategia. Entra in Cinder Rift e affronta giocatori da tutto il mondo.
            </p>
            <button className="cr-button cr-button-large" type="button" onClick={onLogin}>GIOCA</button>
          </div>

          <div className="cr-hero-image">
            <img src="/img/schermata_campagne.png" alt="Schermata di Cinder Rift" />
          </div>
        </section>

        <section className="cr-section cr-section-alt" id="gioco">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Strategia e collezione</div>
              <h2>Ogni carta puo cambiare la partita</h2>
              <p>Costruisci il tuo mazzo, scegli la tua tattica e affronta le sfide del Rift.</p>
            </div>
            <div className="cr-grid-3">
              <article className="cr-card">
                <div className="cr-card-icon">01</div>
                <h3>Costruisci il mazzo</h3>
                <p>Combina creature ed equipaggiamenti per creare la tua strategia.</p>
              </article>
              <article className="cr-card">
                <div className="cr-card-icon">02</div>
                <h3>Colleziona carte</h3>
                <p>Scopri carte e fazioni diverse e amplia le tue possibilita di gioco.</p>
              </article>
              <article className="cr-card">
                <div className="cr-card-icon">03</div>
                <h3>Affronta le sfide</h3>
                <p>Metti alla prova il tuo mazzo e prepara la tua prossima vittoria.</p>
              </article>
            </div>
          </div>
        </section>

        <section className="cr-section" id="fazioni">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Cinque fazioni</div>
              <h2>Scegli da che parte stare</h2>
              <p>Ogni fazione porta sul campo uno stile e una visione diversi.</p>
            </div>
            <div className="cr-factions">
              {["Alieni", "Cultisti", "Cyborg", "Radioattivi", "Sapiens"].map((name) => (
                <article className="cr-faction" key={name}>
                  <strong>{name}</strong>
                </article>
              ))}
            </div>
          </div>
        </section>

        <section className="cr-section cr-section-alt" id="modalita">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Entra nel Rift</div>
              <h2>Pronto a giocare?</h2>
              <p>Accedi per gestire la tua collezione, preparare i mazzi e giocare.</p>
            </div>
            <div className="cr-modes">
              <article className="cr-card cr-mode">
                <div className="cr-mode-content">
                  <h3>La tua collezione</h3>
                  <p>Consulta le carte disponibili e crea un mazzo adatto al tuo stile.</p>
                </div>
              </article>
              <article className="cr-card cr-mode">
                <div className="cr-mode-content">
                  <h3>La partita</h3>
                  <p>Entra in gioco e dimostra la forza della tua strategia.</p>
                </div>
              </article>
            </div>
          </div>
        </section>

        <section className="cr-cta">
          <h2>Il Rift ti aspetta</h2>
          <p>Accedi e preparati alla prossima sfida.</p>
          <button className="cr-button cr-button-large" type="button" onClick={onLogin}>ACCEDI</button>
        </section>
      </main>

      <footer className="cr-footer">
        <div className="cr-container cr-footer-inner">
          <span>CINDER RIFT</span>
          <span>Il gioco di carte strategico</span>
        </div>
      </footer>
    </div>
  );
}