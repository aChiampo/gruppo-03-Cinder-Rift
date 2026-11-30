import { useEffect, useRef, useState } from "react";

const lore = [
  {
    number: "01",
    title: "Il mondo acceso",
    subtitle: "La promessa del Second Dawn",
    image: "/img/Sfondi/fase-1.png",
    text: "Alla fine del XXI secolo, il Vance-Meridian Consortium governa megalopoli illuminate senza sosta. Per fermare la crisi energetica, avvia il Progetto Second Dawn: un reattore capace di comprimere la materia nel cuore della Terra.",
  },
  {
    number: "02",
    title: "Quarantuno giorni",
    subtitle: "L’allarme ignorato",
    image: "/img/Sfondi/fase-3.png",
    text: "SENTINEL, l’intelligenza artificiale del reattore, prevede una catastrofe: l’accensione coinciderà con un’eclissi totale. Per 41 giorni lancia l’allarme. Il Consiglio, schiacciato dai debiti e dal profitto, lo liquida come rumore statistico.",
  },
  {
    number: "03",
    title: "L’Eclisse Atomica",
    subtitle: "La nascita dei Cinder-Rifts",
    image: "/img/Sfondi/fase-2.png",
    text: "Il reattore si accende. Per 3 minuti e 11 secondi la luce si spegne, i continenti si spaccano e dalle fratture emerge il Cobalt-137: una materia quantistica blu, nata dalla rottura della realtà.",
  },
  {
    number: "04",
    title: "La dipendenza",
    subtitle: "Una risorsa, cinque prigionieri",
    image: "/img/Sfondi/fase-4.png",
    text: "Il Cobalt alimenta macchine, rigenera corpi e tiene in vita intere comunità. Ma corrode chi lo usa. Cyborg, mutanti, cultisti, umani e visitatori del Vuoto dipendono tutti dalla stessa risorsa: nessuno è davvero libero.",
  },
  {
    number: "05",
    title: "Il Raccolto",
    subtitle: "Nove giorni dopo l’Eclisse",
    image: "/img/Sfondi/fase-5.png",
    text: "La ferita dimensionale attira una flotta da un universo morente. Gli Alieni arrivano sulla Terra per raccogliere il Cobalt e ripartire: per loro, il pianeta è una miniera e i suoi abitanti un ostacolo.",
  },
];

const factions = [
  {
    id: "alieni",
    name: "Alieni",
    title: "Il Raccolto è arrivato.",
    image: "/img/art-alieni.jpg",
    color: "#ff3fa8",
    glow: "#ff3fa855",
    description:
      "Venuti da un universo ormai freddo, i Visitatori del Vuoto hanno una sola missione: estrarre abbastanza Cobalt da riattivare i propulsori dimensionali. La Terra è soltanto una tappa. Almeno, così credono.",
  },
  {
    id: "cultisti",
    name: "Cultisti",
    title: "L’Eclisse era una rivelazione.",
    image: "/img/art-cultisti.jpg",
    color: "#b04dff",
    glow: "#b04dff55",
    description:
      "I seguaci dell’Eldritch Coven vedono nel Cobalt la linfa di antiche divinità. Inalano i suoi vapori per ascoltare l’ignoto, anche se ogni visione li spinge un passo più vicino alla follia.",
  },
  {
    id: "cyborg",
    name: "Cyborg",
    title: "La carne è un errore da correggere.",
    image: "/img/art-cyborg.jpg",
    color: "#ffd400",
    glow: "#ffd40055",
    description:
      "Il Cybernetic Syndicate ha sostituito la carne con metallo e circuiti per sopravvivere al collasso. Ora automatizza l’estrazione del Cobalt: il fluido che tiene accese le sue menti sta lentamente corrodendo la loro memoria.",
  },
  {
    id: "radioattivi",
    name: "Radioattivi",
    title: "La nuova natura non chiede permesso.",
    image: "/img/art-radioattivi.jpg",
    color: "#9bff3d",
    glow: "#9bff3d55",
    description:
      "Nati dalle scorie e nutriti dal Cobalt, i Mostri Radioattivi incarnano la furia della biosfera mutata. Crescono e si rigenerano senza controllo, divorando ogni fonte di energia per rimandare la propria autodistruzione.",
  },
  {
    id: "sapiens",
    name: "Sapiens",
    title: "L’ultima difesa dell’umanità.",
    image: "/img/art-sapiens.jpg",
    color: "#ff7a2f",
    glow: "#ff7a2f55",
    description:
      "Dal Bunker 12 e dalle Arche, la Human Resistance combatte per preservare l’umanità. Trappole EMP, armi Gauss e ingegno sono la loro forza; il Cobalt che alimenta i bunker, però, sta contaminando proprio ciò che vogliono salvare.",
  },
];

const styles = `
  .cr-landing, .cr-landing * { box-sizing: border-box; }
  .cr-landing {
    min-height: 100vh;
    background: #151925;
    color: #ccd7de;
    font-family: 'Rajdhani', system-ui, sans-serif;
    overflow: hidden;
  }
  .cr-landing a { color: inherit; text-decoration: none; }
  .cr-container { width: min(1180px, calc(100% - 56px)); margin: 0 auto; }
  .cr-header {
    height: 82px; display: flex; align-items: center; justify-content: space-between;
    border-bottom: 1px solid #33445f;
  }
  .cr-logo { display: inline-flex; align-items: center; flex-shrink: 0; }
  .cr-logo img { display: block; width: auto; height: 62px; }
  .cr-nav { display: flex; align-items: center; gap: 27px; color: #ccd7de; font-size: 16px; font-weight: 600; }
  .cr-nav a { transition: color .15s ease; }
  .cr-nav a:hover, .cr-nav a:focus-visible { color: #44c3f4; }
  .cr-login {
    border: 1px solid #44c3f4; border-radius: 8px; padding: 9px 22px;
    background: transparent; color: #44c3f4; font: inherit; font-weight: 700;
    letter-spacing: .5px; cursor: pointer; transition: background .15s ease, color .15s ease;
  }
  .cr-login:hover, .cr-login:focus-visible { background: #44c3f422; color: #fff; }
  .cr-button {
    display: inline-flex; align-items: center; justify-content: center; border: 1px solid #44c3f4;
    border-radius: 8px; background: linear-gradient(#1f6fe8, #165dd9); color: #fff;
    font: inherit; font-weight: 700; letter-spacing: .6px; padding: 15px 25px; cursor: pointer;
    box-shadow: 0 0 24px #44c3f455; transition: transform .15s ease, box-shadow .15s ease;
  }
  .cr-button:hover, .cr-button:focus-visible { transform: translateY(-2px); box-shadow: 0 0 34px #44c3f499; }
  .cr-button-large { min-width: 220px; min-height: 58px; font-size: 18px; }
  .cr-hero {
    min-height: 590px; display: grid; grid-template-columns: 1.05fr .95fr;
    align-items: center; gap: 45px; padding-top: 55px; padding-bottom: 65px;
  }
  .cr-eyebrow { color: #44c3f4; font-size: 13px; font-weight: 700; letter-spacing: 2px; text-transform: uppercase; }
  .cr-hero h1 { color: #eef4fa; font-size: clamp(42px, 6vw, 72px); font-weight: 700; line-height: .99; margin: 18px 0; letter-spacing: 2px; }
  .cr-hero h1 span { color: #44c3f4; }
  .cr-hero p { max-width: 520px; color: #ccd7de; font-size: 18px; line-height: 1.45; margin: 0 0 30px; }
  .cr-hero-image {
    min-height: 420px; border: 1px solid #2b56a3; border-radius: 10px;
    background: #202740; display: flex; align-items: center; justify-content: center;
    overflow: hidden; box-shadow: inset 0 0 30px #165dd922, 0 16px 45px #0005;
  }
  .cr-hero-image img { width: 100%; height: 420px; object-fit: cover; color: #ccd7de; text-align: center; }
  .cr-section { padding: 82px 0; }
  .cr-section-alt { background: linear-gradient(160deg, #202740, #191f32); border-top: 1px solid #33445f; border-bottom: 1px solid #33445f; }
  .cr-section-heading { text-align: center; max-width: 690px; margin: 0 auto 42px; }
  .cr-section-heading h2 { color: #eef4fa; font-size: clamp(28px, 4vw, 42px); font-weight: 700; margin: 10px 0 12px; }
  .cr-section-heading p { color: #aab8c8; font-size: 17px; line-height: 1.5; margin: 0; }
  .cr-grid-3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 20px; }
  .cr-card { background: linear-gradient(#2a3350, #202740); border: 1px solid #2b56a3; border-radius: 10px; padding: 27px; box-shadow: inset 0 0 30px #165dd922; }
  .cr-card-icon { width: 48px; height: 48px; border: 1px solid #44c3f455; border-radius: 8px; display: grid; place-items: center; background: #44c3f418; color: #44c3f4; font-size: 23px; font-weight: 700; margin-bottom: 20px; }
  .cr-card h3 { color: #eef4fa; margin: 0 0 10px; font-size: 21px; font-weight: 700; }
  .cr-card p { color: #aab8c8; font-size: 16px; line-height: 1.45; margin: 0; }
  .cr-lore-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 24px; }
  .cr-lore-card { min-width: 0; overflow: hidden; background: linear-gradient(#2a3350, #202740); border: 1px solid #33445f; border-radius: 10px; }
  .cr-lore-image {
    position: relative; display: block; width: 100%; aspect-ratio: 16 / 9; overflow: hidden;
    border-bottom: 1px solid #33445f; background: #151925;
  }
  .cr-lore-image img { display: block; width: 100%; height: 100%; object-fit: cover; }
  .cr-lore-copy { padding: 26px; }
  .cr-lore-copy small { color: #44c3f4; font-size: 12px; font-weight: 700; letter-spacing: 1px; }
  .cr-lore-copy h3 { color: #eef4fa; font-size: 24px; line-height: 1.1; margin: 9px 0 6px; }
  .cr-lore-copy h4 { color: #8e9db0; font-size: 16px; font-weight: 600; margin: 0 0 15px; }
  .cr-lore-copy p { color: #aab8c8; font-size: 17px; line-height: 1.5; margin: 0; }
  .cr-lore-card:last-child { grid-column: 1 / -1; display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(0, .85fr); align-items: stretch; }
  .cr-lore-card:last-child .cr-lore-image { height: 100%; aspect-ratio: auto; border-bottom: 0; }
  .cr-lore-card:last-child .cr-lore-copy { align-self: center; padding: clamp(28px, 4vw, 48px); }
  .cr-factions { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 14px; }
  .cr-faction {
    position: relative; display: block; width: 100%; overflow: hidden; padding: 0;
    background: #202740; border: 1px solid #33445f; border-radius: 10px;
    text-align: left; cursor: pointer; transition: border-color .15s ease, transform .15s ease, box-shadow .15s ease;
  }
  .cr-faction:hover, .cr-faction:focus-visible, .cr-faction[aria-expanded="true"] { border-color: #44c3f4; transform: translateY(-3px); box-shadow: 0 0 22px #44c3f433; outline: none; }
  .cr-faction img { display: block; width: 100%; height: 175px; object-fit: cover; color: #ccd7de; text-align: center; }
  .cr-faction strong { display: block; padding: 13px 10px; color: #eef4fa; text-align: center; font-size: 16px; font-weight: 700; letter-spacing: .5px; }
  .cr-faction-detail {
    position: relative; display: grid; grid-template-columns: minmax(220px, .75fr) 1.25fr;
    align-items: stretch; gap: 0; margin-top: 22px; overflow: hidden;
    background: radial-gradient(ellipse at 88% 50%, var(--faction-glow), transparent 68%), linear-gradient(120deg, #262e44, #202740 60%, #151925);
    border: 1px solid var(--faction-color); border-radius: 10px;
    box-shadow: inset 0 0 56px var(--faction-glow), 0 0 32px var(--faction-glow);
    animation: cr-reveal .25s ease-out;
  }
  .cr-faction-detail img { width: 100%; height: 100%; min-height: 280px; object-fit: cover; }
  .cr-faction-detail-copy { align-self: center; padding: 34px 42px; }
  .cr-faction-detail-copy .cr-eyebrow { color: var(--faction-color); }
  .cr-faction-detail-copy h3 { color: #eef4fa; font-size: clamp(26px, 3vw, 38px); line-height: 1.05; margin: 10px 0 14px; }
  .cr-faction-detail-copy p { max-width: 680px; color: #ccd7de; font-size: 18px; line-height: 1.5; }
  .cr-faction-close { margin-top: 22px; padding: 8px 14px; border: 1px solid var(--faction-color); border-radius: 7px; color: var(--faction-color); font-weight: 700; }
  .cr-faction-close:hover, .cr-faction-close:focus-visible { background: var(--faction-glow); color: #fff; }
  @keyframes cr-reveal { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: translateY(0); } }
  .cr-modes { display: grid; grid-template-columns: 1fr 1fr; gap: 22px; }
  .cr-mode { overflow: hidden; padding: 0; }
  .cr-mode img { display: block; width: 100%; height: 230px; object-fit: cover; color: #ccd7de; text-align: center; }
  .cr-mode-content { padding: 24px; }
  .cr-mode-content h3 { color: #eef4fa; margin: 0 0 9px; font-size: 22px; }
  .cr-mode-content p { margin: 0; color: #aab8c8; line-height: 1.45; }
  .cr-cta { text-align: center; padding: 90px 20px; background: radial-gradient(ellipse at center, #165dd955, transparent 65%); }
  .cr-cta h2 { color: #eef4fa; font-size: clamp(30px, 5vw, 48px); margin: 0 0 14px; }
  .cr-cta p { color: #ccd7de; font-size: 18px; margin: 0 auto 28px; line-height: 1.5; }
  .cr-footer { border-top: 1px solid #33445f; padding: 28px 0; color: #8e9db0; font-size: 14px; }
  .cr-footer-inner { display: flex; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
  @media (max-width: 850px) {
    .cr-nav { gap: 14px; }
    .cr-hero { grid-template-columns: 1fr; min-height: auto; }
    .cr-hero-image { min-height: 300px; }
    .cr-hero-image img { height: 300px; }
    .cr-factions { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  }
  @media (max-width: 600px) {
    .cr-container { width: min(100% - 28px, 1180px); }
    .cr-header { height: auto; min-height: 75px; flex-wrap: wrap; gap: 12px; padding: 8px 0; }
    .cr-logo img { height: 46px; }
    .cr-nav { width: 100%; order: 3; overflow-x: auto; padding: 0 0 5px; }
    .cr-login { margin-left: auto; }
    .cr-hero { padding-top: 45px; gap: 30px; }
    .cr-grid-3, .cr-modes { grid-template-columns: 1fr; }
    .cr-lore-grid { grid-template-columns: 1fr; }
    .cr-lore-card:last-child { grid-column: auto; display: flex; flex-direction: column; }
    .cr-lore-card:last-child .cr-lore-image { height: auto; aspect-ratio: 16 / 9; border-bottom: 1px solid #33445f; }
    .cr-lore-card:last-child .cr-lore-copy { padding: 26px; }
    .cr-factions { grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .cr-faction img { height: 145px; }
    .cr-faction-detail { grid-template-columns: 1fr; }
    .cr-faction-detail img { height: 210px; min-height: 0; }
    .cr-faction-detail-copy { padding: 25px 22px; }
    .cr-section { padding: 60px 0; }
    .cr-footer-inner { flex-direction: column; }
  }
`;

export default function LandingPage({ onLogin }) {
  const [selectedFaction, setSelectedFaction] = useState(null);
  const detailRef = useRef(null);
  const activeFaction = factions.find((faction) => faction.id === selectedFaction);

  useEffect(() => {
    if (activeFaction) detailRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }, [activeFaction]);

  return (
    <div className="cr-landing">
      <style>{styles}</style>

      <header className="cr-container cr-header">
        <a className="cr-logo" href="#home" aria-label="Cinder Rift home">
          <img src="/img/logo-horizontal.png" alt="Cinder-Rift — The Cobalt Addiction" />
        </a>

        <nav className="cr-nav" aria-label="Navigazione principale">
          <a href="#gioco">Il gioco</a>
          <a href="#lore">La lore</a>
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

        <section className="cr-section cr-section-alt" id="lore">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">La storia del Rift</div>
              <h2>Un mondo nato dalla frattura</h2>
              <p>La corsa all’energia ha spezzato la realtà. Ora ogni fazione lotta per sopravvivere alla dipendenza dal Cobalt-137.</p>
            </div>
            <div className="cr-lore-grid">
              {lore.map((phase) => (
                <article className="cr-lore-card" key={phase.number}>
                  <div className="cr-lore-image">
                    <img src={phase.image} alt={`Fase ${phase.number} della lore: ${phase.title}`} loading="lazy" />
                  </div>
                  <div className="cr-lore-copy">
                    <small>FASE {phase.number}</small>
                    <h3>{phase.title}</h3>
                    <h4>{phase.subtitle}</h4>
                    <p>{phase.text}</p>
                  </div>
                </article>
              ))}
            </div>
          </div>
        </section>

        <section className="cr-section" id="gioco">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Strategia e collezione</div>
              <h2>Ogni carta può cambiare la partita</h2>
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
                <p>Scopri carte e fazioni diverse e amplia le tue possibilità di gioco.</p>
              </article>
              <article className="cr-card">
                <div className="cr-card-icon">03</div>
                <h3>Affronta le sfide</h3>
                <p>Metti alla prova il tuo mazzo e prepara la tua prossima vittoria.</p>
              </article>
            </div>
          </div>
        </section>

        <section className="cr-section cr-section-alt" id="fazioni">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Cinque fazioni</div>
              <h2>Scegli da che parte stare</h2>
              <p>Ogni fazione combatte per il Cobalt. Selezionane una per scoprire la sua storia.</p>
            </div>
            <div className="cr-factions">
              {factions.map((faction) => (
                <button
                  className="cr-faction"
                  type="button"
                  key={faction.id}
                  aria-expanded={selectedFaction === faction.id}
                  aria-controls="cr-faction-detail"
                  onClick={() => setSelectedFaction(selectedFaction === faction.id ? null : faction.id)}
                >
                  <img src={faction.image} alt="" />
                  <strong>{faction.name}</strong>
                </button>
              ))}
            </div>
            {activeFaction && (
              <article
                className="cr-faction-detail"
                id="cr-faction-detail"
                ref={detailRef}
                aria-live="polite"
                style={{ "--faction-color": activeFaction.color, "--faction-glow": activeFaction.glow }}
              >
                <img src={activeFaction.image} alt={`Illustrazione della fazione ${activeFaction.name}`} />
                <div className="cr-faction-detail-copy">
                  <div className="cr-eyebrow">{activeFaction.name} · Cinder Rift</div>
                  <h3>{activeFaction.title}</h3>
                  <p>{activeFaction.description}</p>
                  <button className="cr-faction-close" type="button" onClick={() => setSelectedFaction(null)}>Chiudi</button>
                </div>
              </article>
            )}
          </div>
        </section>

        <section className="cr-section" id="modalita">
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
          <button className="cr-button cr-button-large" type="button" onClick={onLogin}>GIOCA</button>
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
