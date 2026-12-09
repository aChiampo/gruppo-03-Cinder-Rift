import { useEffect, useRef, useState } from "react";
import { ArrowUp } from "lucide-react";

const lore = [
  {
    number: "01",
    title: "Il mondo acceso",
    subtitle: "La promessa del Second Dawn",
    image: "/img/Sfondi/fase-1.webp",
    text: "Alla fine del XXI secolo, il Vance-Meridian Consortium governa megalopoli illuminate senza sosta. Per fermare la crisi energetica, avvia il Progetto Second Dawn: un reattore capace di comprimere la materia nel cuore della Terra.",
  },
  {
    number: "02",
    title: "Quarantuno giorni",
    subtitle: "L’allarme ignorato",
    image: "/img/Sfondi/fase-3.webp",
    text: "SENTINEL, l’intelligenza artificiale del reattore, prevede una catastrofe: l’accensione coinciderà con un’eclissi totale. Per 41 giorni lancia l’allarme. Il Consiglio, schiacciato dai debiti e dal profitto, lo liquida come rumore statistico.",
  },
  {
    number: "03",
    title: "L’Eclisse Atomica",
    subtitle: "La nascita dei Cinder-Rifts",
    image: "/img/Sfondi/fase-2.webp",
    text: "Il reattore si accende. Per 3 minuti e 11 secondi la luce si spegne, i continenti si spaccano e dalle fratture emerge il Cobalt-137: una materia quantistica blu, nata dalla rottura della realtà.",
  },
  {
    number: "04",
    title: "La dipendenza",
    subtitle: "Una risorsa, cinque prigionieri",
    image: "/img/Sfondi/fase-4.webp",
    text: "Il Cobalt alimenta macchine, rigenera corpi e tiene in vita intere comunità. Ma corrode chi lo usa. Cyborg, mutanti, cultisti, umani e visitatori del Vuoto dipendono tutti dalla stessa risorsa: nessuno è davvero libero.",
  },
  {
    number: "05",
    title: "Il Raccolto",
    subtitle: "Nove giorni dopo l’Eclisse",
    image: "/img/Sfondi/fase-5.webp",
    text: "La ferita dimensionale attira una flotta da un universo morente. Gli Alieni arrivano sulla Terra per raccogliere il Cobalt e ripartire: per loro, il pianeta è una miniera e i suoi abitanti un ostacolo.",
  },
];

const factions = [
  {
    id: "alieni",
    name: "Alieni",
    title: "Il Raccolto è arrivato.",
    image: "/img/art-alieni.jpg",
    imageAlt: "Entità aliena dei Void Visitors",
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
    imageAlt: "Cultista della fazione Eldritch Coven",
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
    imageAlt: "Cyborg del Cybernetic Syndicate",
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
    imageAlt: "Creatura mutata della fazione Mostri Radioattivi",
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
    imageAlt: "Combattente della Human Resistance, fazione Sapiens",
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
    position: relative; min-height: 82px; height: auto; display: flex; flex-wrap: wrap; align-items: center;
    justify-content: space-between; gap: 0 24px; padding: 8px 0 12px;
    border-bottom: 1px solid #33445f;
  }
  .cr-logo { display: inline-flex; align-items: center; flex-shrink: 0; }
  .cr-logo img { display: block; width: auto; height: 62px; }
  .cr-nav { display: flex; flex: 1; min-width: 0; align-items: center; gap: 27px; color: #ccd7de; font-size: 16px; font-weight: 600; white-space: nowrap; }
  .cr-nav-primary { position: absolute; top: 39px; left: 50%; flex: 0 0 auto; justify-content: center; transform: translate(-50%, -50%); }
  .cr-nav a { transition: color .15s ease; }
  .cr-nav a:hover, .cr-nav a:focus-visible { color: #44c3f4; }
  .cr-nav-info {
    flex: 0 0 100%; justify-content: space-evenly; gap: 20px; margin-top: 8px;
    padding-top: 10px; border-top: 1px solid #33445f; color: #8e9db0; font-size: 14px;
  }
  .cr-nav-info a { padding: 3px 8px; border-radius: 5px; transition: color .15s ease, background .15s ease; }
  .cr-nav-info a:hover, .cr-nav-info a:focus-visible { color: #44c3f4; background: #44c3f410; }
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
  .cr-section[id] { scroll-margin-top: 24px; }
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
  #gioco .cr-grid-3, #lore .cr-lore-grid, #fazioni .cr-factions, #modalita .cr-modes { margin-left: auto; margin-right: auto; }
  #gioco .cr-grid-3 { max-width: 1050px; }
  #lore .cr-lore-grid { max-width: 1050px; }
  #fazioni .cr-factions { max-width: 1080px; }
  #modalita .cr-modes { max-width: 920px; }
  #gioco .cr-card, #lore .cr-lore-copy, #modalita .cr-mode-content { text-align: center; }
  #gioco .cr-card-icon { margin-left: auto; margin-right: auto; }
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
  #fazioni .cr-faction-detail-copy { text-align: center; }
  .cr-faction-detail-copy .cr-eyebrow { color: var(--faction-color); }
  .cr-faction-detail-copy h3 { color: #eef4fa; font-size: clamp(26px, 3vw, 38px); line-height: 1.05; margin: 10px 0 14px; }
  .cr-faction-detail-copy p { max-width: 680px; margin: 0 auto; color: #ccd7de; font-size: 18px; line-height: 1.5; }
  .cr-faction-close { margin-top: 22px; padding: 8px 14px; border: 1px solid var(--faction-color); border-radius: 7px; color: var(--faction-color); font-weight: 700; }
  .cr-faction-close:hover, .cr-faction-close:focus-visible { background: var(--faction-glow); color: #fff; }
  @keyframes cr-reveal { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: translateY(0); } }
  .cr-modes { display: grid; grid-template-columns: 1fr 1fr; gap: 22px; }
  .cr-mode { overflow: hidden; padding: 0; }
  .cr-mode img { display: block; width: 100%; height: 230px; object-fit: cover; color: #ccd7de; text-align: center; }
  .cr-mode-content { padding: 24px; }
  .cr-mode-content h3 { color: #eef4fa; margin: 0 0 9px; font-size: 22px; }
  .cr-mode-content p { margin: 0; color: #aab8c8; line-height: 1.45; }
  .cr-info-copy { max-width: 860px; margin: 0 auto; color: #ccd7de; font-size: 18px; line-height: 1.55; }
  .cr-info-copy p + p { margin-top: 16px; }
  .cr-text-links { display: flex; flex-wrap: wrap; gap: 8px 22px; margin-top: 22px; }
  .cr-text-links-center { justify-content: center; margin-top: 28px; }
  .cr-text-links a { color: #44c3f4; font-weight: 600; text-decoration: underline; text-underline-offset: 3px; }
  .cr-text-links a:hover, .cr-text-links a:focus-visible { color: #fff; }
  .cr-info-callout { margin-top: 24px; padding: 20px 24px; border-left: 3px solid #44c3f4; border-radius: 6px; background: #44c3f410; color: #aab8c8; line-height: 1.5; }
  .cr-contact-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 18px; margin-bottom: 28px; }
  .cr-contact-card { overflow-wrap: anywhere; }
  .cr-contact-card a { color: #44c3f4; text-decoration: underline; text-underline-offset: 3px; }
  .cr-contact-form { display: grid; gap: 16px; max-width: 860px; margin: 0 auto; }
  .cr-contact-success { max-width: 760px; margin: 0 auto; padding: 34px 28px; border: 1px solid #44c3f4; border-radius: 10px; background: linear-gradient(120deg, #202740, #165dd922); text-align: center; box-shadow: 0 0 28px #44c3f422; }
  .cr-contact-success h3 { margin: 12px 0 8px; color: #eef4fa; font-size: 26px; }
  .cr-contact-success p { margin: 0 auto 10px; color: #aab8c8; line-height: 1.5; }
  .cr-contact-success .cr-button { margin-top: 16px; }
  .cr-contact-success-icon { display: grid; place-items: center; width: 52px; height: 52px; margin: 0 auto; border: 1px solid #44c3f4; border-radius: 50%; color: #44c3f4; font-size: 30px; }
  .cr-form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
  .cr-form-field { display: grid; gap: 6px; color: #ccd7de; font-weight: 600; }
  .cr-form-field input, .cr-form-field select, .cr-form-field textarea {
    width: 100%; padding: 11px 13px; border: 1px solid #33445f; border-radius: 7px;
    background: #151925; color: #eef4fa; font: inherit;
  }
  .cr-form-field textarea { min-height: 140px; resize: vertical; }
  .cr-form-field input:focus, .cr-form-field select:focus, .cr-form-field textarea:focus { outline: 2px solid #44c3f4; outline-offset: 2px; }
  .cr-checkbox { display: flex; align-items: flex-start; gap: 10px; color: #aab8c8; line-height: 1.4; }
  .cr-checkbox input { margin-top: 4px; accent-color: #44c3f4; }
  .cr-faq-list { display: grid; gap: 12px; max-width: 920px; margin: 0 auto; }
  .cr-faq-group h3, .cr-glossary-group h3 { margin: 0 0 14px; color: #44c3f4; font-size: 22px; }
  .cr-faq-group + .cr-faq-group { margin-top: 22px; }
  .cr-faq-item { padding: 16px 18px; border: 1px solid #33445f; border-radius: 8px; background: #202740; }
  .cr-faq-item summary { color: #eef4fa; font-size: 18px; font-weight: 700; cursor: pointer; }
  .cr-faq-item p { margin: 12px 0 0; color: #aab8c8; line-height: 1.5; }
  .cr-privacy-copy { max-width: 920px; margin: 0 auto; }
  .cr-privacy-copy h3 { margin: 24px 0 8px; color: #eef4fa; font-size: 20px; }
  .cr-privacy-copy p, .cr-privacy-copy li { color: #aab8c8; line-height: 1.55; }
  .cr-privacy-copy ul { display: grid; gap: 8px; padding-left: 20px; list-style: disc; }
  .cr-glossary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 22px; }
  .cr-glossary-group { min-width: 0; }
  .cr-glossary-list { display: grid; gap: 12px; }
  .cr-glossary-item { padding: 16px 18px; border: 1px solid #33445f; border-radius: 8px; background: #202740; }
  .cr-glossary-item dt { color: #eef4fa; font-weight: 700; font-size: 17px; }
  .cr-glossary-item dd { margin-top: 5px; color: #aab8c8; line-height: 1.45; }
  .cr-cta { text-align: center; padding: 90px 20px; background: radial-gradient(ellipse at center, #165dd955, transparent 65%); }
  .cr-cta h2 { color: #eef4fa; font-size: clamp(30px, 5vw, 48px); margin: 0 0 14px; }
  .cr-cta p { color: #ccd7de; font-size: 18px; margin: 0 auto 28px; line-height: 1.5; }
  .cr-back-to-top {
    position: fixed; right: 24px; bottom: 24px; z-index: 20; display: inline-flex; align-items: center;
    justify-content: center; gap: 9px; min-width: 132px; height: 54px; padding: 0 18px;
    border: 1px solid #44c3f4; border-radius: 999px; background: linear-gradient(#1f6fe8, #165dd9);
    color: #fff; font: inherit; font-size: 16px; font-weight: 700; letter-spacing: .3px;
    box-shadow: 0 6px 24px #000b, 0 0 20px #44c3f455;
    cursor: pointer; transition: box-shadow .15s ease, transform .15s ease;
  }
  .cr-back-to-top:hover, .cr-back-to-top:focus-visible { box-shadow: 0 8px 30px #000c, 0 0 28px #44c3f499; transform: translateY(-2px); outline: 2px solid #44c3f4; outline-offset: 3px; }
  .cr-footer { border-top: 1px solid #33445f; padding: 28px 0; color: #8e9db0; font-size: 14px; }
  .cr-footer-inner { display: flex; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
  @media (max-width: 850px) {
    .cr-nav { gap: 14px; }
    .cr-nav-primary { position: static; flex: 1; transform: none; }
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
    .cr-nav-primary { justify-content: center; }
    .cr-nav-info { width: 100%; order: 4; justify-content: flex-start; gap: 18px; margin-top: 0; overflow-x: auto; }
    .cr-login { margin-left: auto; }
    .cr-hero { padding-top: 45px; gap: 30px; }
    .cr-grid-3, .cr-modes { grid-template-columns: 1fr; }
    .cr-contact-grid, .cr-glossary { grid-template-columns: 1fr; }
    .cr-form-row { grid-template-columns: 1fr; }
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
    .cr-back-to-top { right: 16px; bottom: 16px; min-width: 120px; height: 48px; }
  }
`;

export default function LandingPage({ onLogin }) {
  const [selectedFaction, setSelectedFaction] = useState(null);
  const [showBackToTop, setShowBackToTop] = useState(false);
  const [contactSubmitted, setContactSubmitted] = useState(false);
  const detailRef = useRef(null);
  const activeFaction = factions.find((faction) => faction.id === selectedFaction);

  useEffect(() => {
    if (activeFaction) detailRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }, [activeFaction]);

  useEffect(() => {
    const updateBackToTopVisibility = () => setShowBackToTop(window.scrollY > 320);
    updateBackToTopVisibility();
    window.addEventListener("scroll", updateBackToTopVisibility, { passive: true });
    return () => window.removeEventListener("scroll", updateBackToTopVisibility);
  }, []);

  const handleContactSubmit = (event) => {
    event.preventDefault();
    setContactSubmitted(true);
  };

  return (
    <div className="cr-landing">
      <style>{styles}</style>

      <header className="cr-container cr-header">
        <a className="cr-logo" href="#home" aria-label="Cinder Rift home">
          <img src="/img/logo-horizontal.webp" alt="CINDER-RIFT" width="695" height="248" />
        </a>

        <nav className="cr-nav cr-nav-primary" aria-label="Navigazione principale">
          <a href="#gioco">Il gioco</a>
          <a href="#lore">La lore</a>
          <a href="#fazioni">Fazioni</a>
          <a href="#modalita">Modalità</a>
        </nav>

        <button className="cr-login" type="button" onClick={onLogin}>Accedi</button>

        <nav className="cr-nav cr-nav-info" aria-label="Informazioni">
          <a href="#chi-siamo">Chi siamo</a>
          <a href="#contatti">Contatti</a>
          <a href="#faq">FAQ</a>
          <a href="#privacy-policy">Privacy</a>
          <a href="#glossario">Glossario</a>
        </nav>
      </header>

      <main>
        <section className="cr-container cr-hero" id="home">
          <div>
            <div className="cr-eyebrow">Il gioco di carte strategico</div>
            <h1>COSTRUISCI IL TUO MAZZO.{" "}<br /><span>DOMINA IL RIFT.</span></h1>
            <p>
              Colleziona creature, scegli i tuoi equipaggiamenti e prepara la tua
              strategia. Entra in Cinder Rift e affronta giocatori da tutto il mondo.
            </p>
            <button className="cr-button cr-button-large" type="button" onClick={onLogin}>GIOCA</button>
            <div className="cr-text-links">
              <a href="#faq">Leggi le FAQ</a>
              <a href="#fazioni">Scopri le fazioni</a>
            </div>
          </div>

          <div className="cr-hero-image">
            <img src="/img/schermata_campagne.webp" alt="Frattura luminosa di Cobalt-137 tra le rovine di CINDER-RIFT" width="1672" height="941" fetchpriority="high" />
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
              <h2>La vittoria si prepara prima dell’arena</h2>
              <p>Progetta un mazzo da 30 carte e lascia che il server risolva automaticamente i cinque round.</p>
            </div>
            <div className="cr-grid-3">
              <article className="cr-card">
                <div className="cr-card-icon">01</div>
                <h3>Costruisci il mazzo</h3>
                <p>Schiera 25 creature in cinque gruppi da cinque e scegli cinque equipaggiamenti. Rispetta 65 PT per le creature, 10 PT per l’equipaggiamento e un massimo di 14 PT per round.</p>
              </article>
              <article className="cr-card">
                <div className="cr-card-icon">02</div>
                <h3>Pianifica le sinergie</h3>
                <p>Studia fazioni, rarità e composizione dei gruppi: puoi schierare al massimo una carta Epica o Leggendaria per round.</p>
              </article>
              <article className="cr-card">
                <div className="cr-card-icon">03</div>
                <h3>Osserva la simulazione</h3>
                <p>Una volta avviata la partita non servono azioni manuali: il server mescola l’ordine dei round e simula gli scontri al meglio dei cinque.</p>
              </article>
            </div>
          </div>
        </section>

        <section className="cr-section cr-section-alt" id="chi-siamo">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">La nostra visione</div>
              <h2>La frattura e il progetto CINDER-RIFT</h2>
              <p>3 minuti e 11 secondi di Eclisse Atomica hanno spezzato la Terra. Dalle fratture è emerso il Cobalt-137, l’energia che alimenta ciò che resta della civiltà.</p>
            </div>
            <div className="cr-info-copy">
              <p>CINDER-RIFT nasce per riportare i giochi di carte collezionabili alla pura ingegneria strategica: la vittoria si costruisce in laboratorio, prima di entrare nell’arena. Eliminando attese e micro-azioni durante lo scontro, ogni scelta si concentra sulla solidità del mazzo e sulle sinergie tra le carte.</p>
              <p>Crediamo in una competizione accessibile: le carte che incidono sul gameplay si ottengono giocando, con un sistema di crafting trasparente. Il risultato deve dipendere dall’intuito tattico, non dal portafoglio.</p>
              <div className="cr-info-callout">Siamo un team indipendente di sviluppatori, game designer e illustratori appassionati di deck-building matematico e fantascienza distopica. Lavoriamo a stretto contatto con la community e usiamo playtest continui per bilanciare le fazioni della Frattura.</div>
              <div className="cr-text-links">
                <a href="#home">Scopri CINDER-RIFT</a>
              </div>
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
                  <img src={faction.image} alt="" loading="lazy" decoding="async" />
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
                <img src={activeFaction.image} alt={activeFaction.imageAlt} />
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

        <section className="cr-section cr-section-alt" id="contatti">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Comando della Frattura</div>
              <h2>Entra in contatto con noi</h2>
              <p>Domande sul bilanciamento, segnalazioni tecniche, proposte di collaborazione o richieste stampa: scegli il canale più adatto.</p>
            </div>
            <div className="cr-contact-grid">
              <article className="cr-card cr-contact-card">
                <h3>Supporto e bug</h3>
                <p><a href="mailto:cinder.rift@support.it">cinder.rift@support.it</a></p>
                <p>Tempo medio di risposta: 24–48 ore lavorative.</p>
              </article>
              <article className="cr-card cr-contact-card">
                <h3>Stampa e partnership</h3>
                <p><a href="mailto:cinder.rift@support.it">cinder.rift@support.it</a></p>
                <p>Per richiedere il Press Kit con loghi, artwork delle fazioni e schede tecniche.</p>
              </article>
              <article className="cr-card cr-contact-card">
                <h3>Community e playtest</h3>
                <p>Unisciti al server Discord ufficiale per confrontarti sui mazzi, segnalare problemi e partecipare ai playtest.</p>
              </article>
            </div>
            {contactSubmitted ? (
              <div className="cr-contact-success" role="status" aria-live="polite">
                <span className="cr-contact-success-icon" aria-hidden="true">✓</span>
                <h3>Messaggio inviato!</h3>
                <p>Grazie per aver contattato il Comando della Frattura. Ti risponderemo appena possibile.</p>
                <p><small>Invio simulato: il messaggio non è stato trasmesso via email.</small></p>
                <button className="cr-button" type="button" onClick={() => setContactSubmitted(false)}>Invia un altro messaggio</button>
              </div>
            ) : (
              <form className="cr-contact-form" onSubmit={handleContactSubmit}>
                <div className="cr-form-row">
                  <label className="cr-form-field">Nome / Tag giocatore (opzionale)
                    <input name="name" autoComplete="name" />
                  </label>
                  <label className="cr-form-field">Indirizzo email (obbligatorio)
                    <input name="email" type="email" autoComplete="email" required />
                  </label>
                </div>
                <label className="cr-form-field">Argomento
                  <select name="topic" defaultValue="Supporto Tecnico">
                    <option>Supporto Tecnico</option>
                    <option>Feedback Bilanciamento</option>
                    <option>Stampa &amp; Creator</option>
                    <option>Altro</option>
                  </select>
                </label>
                <label className="cr-form-field">Messaggio (obbligatorio)
                  <textarea name="message" required />
                </label>
                <label className="cr-checkbox">
                  <input type="checkbox" required />
                  <span>Ho letto e accetto l’<a href="#privacy-policy">Informativa sulla Privacy</a>.</span>
                </label>
                <button className="cr-button" type="submit">Invia messaggio</button>
              </form>
            )}
            <div className="cr-text-links cr-text-links-center">
              <a href="#faq">Consulta le FAQ</a>
            </div>
          </div>
        </section>

        <section className="cr-section" id="faq">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Risposte rapide</div>
              <h2>Domande frequenti</h2>
              <p>Le regole essenziali per orientarti nella Frattura.</p>
            </div>
            <div className="cr-faq-list">
              <div className="cr-faq-group">
                <h3>Gameplay e regole</h3>
                <details className="cr-faq-item">
                  <summary>Come funziona una partita?</summary>
                  <p>Prima della sfida prepari cinque gruppi di creature, per un totale di 25, e un pool di cinque equipaggiamenti. Avviata la partita, il server mescola l’ordine dei round e risolve automaticamente gli scontri al meglio dei cinque: non sono necessarie azioni manuali durante il combattimento.</p>
                </details>
                <details className="cr-faq-item">
                  <summary>Quali sono i limiti di potenza del mazzo?</summary>
                  <p>Il mazzo da 30 carte può avere al massimo 65 Punti Potenza (PT) complessivi per le creature, con un limite di 14 PT per round, e 10 PT complessivi per i cinque equipaggiamenti. Puoi inserire al massimo una carta Epica o Leggendaria in ciascun round.</p>
                </details>
                <details className="cr-faq-item">
                  <summary>Cos’è la Ruota delle Fazioni?</summary>
                  <p>È il sistema tattico che mette in relazione le cinque fazioni. Ogni fazione ottiene +2 ATT contro due fazioni rivali; conoscere questi incroci aiuta a prevedere e contrastare il meta.</p>
                </details>
              </div>
              <div className="cr-faq-group">
                <h3>Economia e progressione</h3>
                <details className="cr-faq-item">
                  <summary>CINDER-RIFT è pay-to-win?</summary>
                  <p>No. Tutte le carte con impatto sul gameplay sono sbloccabili gratuitamente giocando. Gli acquisti in-game sono destinati a elementi cosmetici o acceleratori non competitivi.</p>
                </details>
                <details className="cr-faq-item">
                  <summary>Quali risorse esistono nel gioco?</summary>
                  <p>Le Scaglie di Cobalt sono una valuta gratuita ottenuta giocando e completando contratti, utilizzata per ottenere pacchetti. I Nuclei Rift sono una valuta premium acquistabile. Le due risorse non sono convertibili tra loro.</p>
                </details>
              </div>
              <div className="cr-faq-group">
                <h3>Requisiti e accesso</h3>
                <details className="cr-faq-item">
                  <summary>Su quali piattaforme è disponibile?</summary>
                  <p>CINDER-RIFT è progettato per un’interfaccia ad alto contrasto, leggibile su PC e browser.</p>
                </details>
                <details className="cr-faq-item">
                  <summary>Come posso partecipare ai test?</summary>
                  <p>Registrati dalla homepage o unisciti al Discord ufficiale per ricevere notifiche sull’apertura delle finestre di test.</p>
                </details>
              </div>
            </div>
            <div className="cr-text-links cr-text-links-center">
              <a href="#contatti">Contatta il team</a>
            </div>
          </div>
        </section>

        <section className="cr-section cr-section-alt" id="privacy-policy">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Informativa</div>
              <h2>Privacy Policy</h2>
            </div>
            <div className="cr-privacy-copy">
              <h3>1. Titolare del trattamento</h3>
              <p>Il titolare del trattamento dei dati personali raccolti tramite questo sito e il gioco CINDER-RIFT è CinderRift. Per richieste relative alla privacy puoi scrivere a <a href="mailto:cinder.rift@support.it">cinder.rift@support.it</a>.</p>
              <h3>2. Tipologie di dati raccolti</h3>
              <ul>
                <li>Dati di navigazione: indirizzo IP, tipo di browser, sistema operativo e log tecnici necessari al funzionamento e alla sicurezza dei server di gioco.</li>
                <li>Dati forniti volontariamente: email e nickname associati all’account o all’iscrizione a newsletter e playtest. Il modulo Contatti presente in questa landing è una simulazione: i dati inseriti non vengono inviati né memorizzati.</li>
                <li>Dati di telemetria di gioco, anonimizzati: statistiche sui mazzi, esiti dei round e utilizzo delle fazioni, raccolti per bilanciare le meccaniche di gioco.</li>
              </ul>
              <h3>3. Finalità e base giuridica</h3>
              <ul>
                <li>Erogare i servizi richiesti (account, accesso ai test e supporto): esecuzione di un contratto o misure precontrattuali, art. 6.1.b GDPR.</li>
                <li>Proteggere l’infrastruttura e prevenire frodi o alterazioni delle simulazioni lato server: legittimo interesse del titolare, art. 6.1.f GDPR.</li>
                <li>Inviare aggiornamenti sullo sviluppo e notifiche di lancio, previo consenso esplicito: consenso, art. 6.1.a GDPR.</li>
              </ul>
              <h3>4. Conservazione e condivisione</h3>
              <p>I dati sono conservati su server situati nello Spazio Economico Europeo (SEE) per il tempo necessario alle finalità indicate. Non vendiamo né cediamo i dati personali a terzi per scopi commerciali.</p>
              <h3>5. Diritti dell’interessato</h3>
              <p>Puoi esercitare i diritti previsti dagli artt. 15–22 del Regolamento (UE) 2016/679, tra cui accesso, rettifica, cancellazione, limitazione, portabilità e opposizione, scrivendo a <a href="mailto:cinder.rift@support.it">cinder.rift@support.it</a>. Puoi inoltre proporre reclamo all’Autorità Garante per la protezione dei dati personali.</p>
            </div>
          </div>
        </section>

        <section className="cr-section" id="glossario">
          <div className="cr-container">
            <div className="cr-section-heading">
              <div className="cr-eyebrow">Guida rapida</div>
              <h2>Glossario del Rift</h2>
              <p>I termini tattici, le fazioni e le risorse di CINDER-RIFT.</p>
            </div>
            <div className="cr-glossary">
              <section className="cr-glossary-group">
                <h3>Meccaniche di gioco</h3>
                <dl className="cr-glossary-list">
                  <div className="cr-glossary-item"><dt>ATT / DIF</dt><dd>Attacco e difesa di una creatura durante lo scambio automatico nel round.</dd></div>
                  <div className="cr-glossary-item"><dt>Budget di mazzo (65 + 10 PT)</dt><dd>Il limite per le 25 creature (65 PT complessivi) e i cinque equipaggiamenti (10 PT complessivi).</dd></div>
                  <div className="cr-glossary-item"><dt>Equipaggiamento</dt><dd>Carta di supporto: massimo cinque nel mazzo, con budget totale di 10 PT. Viene estratta casualmente e assegnata automaticamente alle unità durante il combattimento.</dd></div>
                  <div className="cr-glossary-item"><dt>Gruppo di ingaggio (round)</dt><dd>Uno dei cinque sotto-mazzi da cinque creature preparati dal giocatore; non può superare 14 PT.</dd></div>
                  <div className="cr-glossary-item"><dt>Punti Potenza (PT)</dt><dd>Costo strategico delle carte, usato per verificare i limiti del mazzo e dei singoli round.</dd></div>
                  <div className="cr-glossary-item"><dt>Risoluzione automatica</dt><dd>Il sistema lato server che calcola l’esito dei cinque round senza input manuale durante la partita.</dd></div>
                  <div className="cr-glossary-item"><dt>Ruota delle Fazioni</dt><dd>Schema dei vantaggi tattici tra le cinque fazioni: garantisce +2 ATT contro due rivali specifiche.</dd></div>
                </dl>
              </section>
              <section className="cr-glossary-group">
                <h3>Lore e fazioni</h3>
                <dl className="cr-glossary-list">
                  <div className="cr-glossary-item"><dt>Cobalt-137</dt><dd>Minerale energetico luminescente emerso dopo l’Eclisse Atomica, conteso dai sopravvissuti.</dd></div>
                  <div className="cr-glossary-item"><dt>Eclisse Atomica</dt><dd>Evento catastrofico durato 3 minuti e 11 secondi, che ha spezzato il pianeta e dato origine all’era della Frattura.</dd></div>
                  <div className="cr-glossary-item"><dt>Cybernetic Syndicate</dt><dd>Fazione industriale di efficienza meccanica, ordine e controllo; ottiene +2 ATT contro The Irradiated e The Eldritch Coven.</dd></div>
                  <div className="cr-glossary-item"><dt>The Eldritch Coven</dt><dd>Congrega di rituali e trance psionica; ottiene +2 ATT contro Human Resistance e Void Visitors.</dd></div>
                  <div className="cr-glossary-item"><dt>Human Resistance (Sapiens)</dt><dd>Guerriglia tattica che difende l’umanità; ottiene +2 ATT contro Cybernetic Syndicate e Void Visitors.</dd></div>
                  <div className="cr-glossary-item"><dt>The Irradiated</dt><dd>Mutanti guidati dall’adattamento al Cobalt; ottengono +2 ATT contro The Eldritch Coven e Human Resistance.</dd></div>
                  <div className="cr-glossary-item"><dt>Void Visitors</dt><dd>Entità aliene giunte per drenare l’energia del pianeta; ottengono +2 ATT contro Cybernetic Syndicate e The Irradiated.</dd></div>
                </dl>
              </section>
              <section className="cr-glossary-group">
                <h3>Economia</h3>
                <dl className="cr-glossary-list">
                  <div className="cr-glossary-item"><dt>Scaglie di Cobalt</dt><dd>Valuta gratuita ottenuta giocando partite e completando obiettivi.</dd></div>
                  <div className="cr-glossary-item"><dt>Nuclei Rift</dt><dd>Valuta premium acquistabile, non convertibile in Scaglie di Cobalt.</dd></div>
                </dl>
              </section>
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
          <nav aria-label="Link informativi">
            <a href="#chi-siamo">Chi siamo</a>{" · "}
            <a href="#contatti">Contatti</a>{" · "}
            <a href="#faq">FAQ</a>{" · "}
            <a href="#privacy-policy">Privacy Policy</a>{" · "}
            <a href="#glossario">Glossario</a>
          </nav>
        </div>
      </footer>
      {showBackToTop && (
        <button
          className="cr-back-to-top"
          type="button"
          aria-label="Torna all'inizio della pagina"
          title="Torna all'inizio"
          onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })}
        >
          <ArrowUp size={22} />
          <span>Torna su</span>
        </button>
      )}
    </div>
  );
}
