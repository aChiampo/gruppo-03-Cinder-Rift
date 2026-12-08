import { useEffect, useState } from "react";
import Header from "./components/layout/Header.jsx";
import Toast from "./components/ui/Toast.jsx";
import RequestState from "./components/ui/RequestState.jsx";
import LoginScreen from "./screens/LoginScreen.jsx";
import HomeScreen from "./screens/HomeScreen.jsx";
import CollectionScreen from "./screens/CollectionScreen.jsx";
import DeckScreen from "./screens/DeckScreen.jsx";
import GameScreen from "./screens/GameScreen.jsx";
import BattleScreen from "./screens/BattleScreen.jsx";
import BattleResultScreen from "./screens/BattleResultScreen.jsx";
import ProfileScreen from "./screens/ProfileScreen.jsx";
import ShopScreen from "./screens/ShopScreen.jsx";
import PlaceholderScreen from "./screens/PlaceholderScreen.jsx";
import { useToast } from "./hooks/useToast.js";
import { useAuth } from "./context/AuthContext.jsx";
import { useChallenges } from "./hooks/useChallenges.js";
import { processDue } from "./services/challengeStore.js";
import LandingScreen from "./screens/LandingScreen.jsx";

const OUTCOME_TXT = { win: "hai vinto", loss: "hai perso", draw: "pareggio" };
const KNOWN_PAGES = [
  "home",
  "collezione",
  "catalogo",
  "deck",
  "gioca",
  "campagna",
  "risultato-battaglia",
  "profilo",
  "impostazioni",
  "negozio",
];
const ROUTABLE_PAGES = new Set(KNOWN_PAGES);

function pageFromHash() {
  const hash = window.location.hash.slice(1);
  return ROUTABLE_PAGES.has(hash) ? hash : "home";
}

export default function App() {
  const { user, checking, sessionError, restore } = useAuth(); // user null = non autenticato
  const [page, setPage] = useState(pageFromHash);
  const [pageParams, setPageParams] = useState(null); // es. { open: idSfida } per aprire un resoconto
  const [authMode, setAuthMode] = useState("login"); // 'login' | 'register'
  const [showLanding, setShowLanding] = useState(true); // true all'avvio: prima si vede la landing
  const [battle, setBattle] = useState(null); // ultimo risultato della campagna PvE (solo sessione)
  const [activeDeck, setActiveDeck] = useState("principale"); // mazzo "in uso" nelle sfide di Gioca
  const [shopBalance, setShopBalance] = useState(null);
  const [message, toast] = useToast();
  const { earned } = useChallenges();

  // Navigazione con parametri opzionali: go('gioca', { open: 3 })
  const go = (target, params = null) => {
    setPageParams(params);
    setPage(target);
    const url = `${window.location.pathname}${window.location.search}#${target}`;
    const state = { page: target, pageParams: params };
    if (window.location.hash === `#${target}`) {
      window.history.replaceState(state, "", url);
    } else {
      window.history.pushState(state, "", url);
    }
    window.scrollTo(0, 0);
  };

  // Gli avversari rispondono alle sfide inviate (anche mentre sei in un'altra pagina)
  useEffect(() => {
    if (!user) return;
    const t = setInterval(() => {
      processDue().forEach((e) =>
        toast(
          e.type === "accepted"
            ? `${e.name} ha accettato la sfida: ${OUTCOME_TXT[e.outcome]}! Vedi lo Storico.`
            : e.type === "unavailable"
              ? `La sfida con ${e.name} è stata annullata: seleziona un mazzo sfidabile e inviala di nuovo.`
              : `${e.name} ha rifiutato la tua sfida.`,
        ),
      );
    }, 1000);
    return () => clearInterval(t);
  }, [user, toast]);

  // Dopo il logout (o a sessione scaduta) al prossimo accesso si riparte dalla Home
  useEffect(() => {
    if (!user) {
      setPage("home");
      setPageParams(null);
      setBattle(null);
      setAuthMode("login"); // dopo un logout si torna all'accesso, non alla registrazione
      setShowLanding(true); // dopo un logout si torna alla landing
    }
  }, [user]);

  useEffect(() => {
    if (!user) return;

    const syncPageFromHistory = (event) => {
      const target = pageFromHash();
      setPage(target);
      setPageParams(event.state?.pageParams ?? null);
      if (window.location.hash !== `#${target}`) {
        const url = `${window.location.pathname}${window.location.search}#${target}`;
        window.history.replaceState({ page: target, pageParams: null }, "", url);
      }
      window.scrollTo(0, 0);
    };

    const initialTarget = pageFromHash();
    setPage(initialTarget);
    if (window.location.hash !== `#${initialTarget}`) {
      const url = `${window.location.pathname}${window.location.search}#${initialTarget}`;
      window.history.replaceState({ page: initialTarget, pageParams: null }, "", url);
    }
    window.addEventListener("popstate", syncPageFromHistory);
    return () => window.removeEventListener("popstate", syncPageFromHistory);
  }, [user]);

  // Ricaricamento della pagina: la sessione si ripristina col cookie di rinnovo (POST /api/auth/session-renewals)
  if (checking)
    return (
      <div className="session-check" role="status">
        Verifica sessione…
      </div>
    );

  // Utente non autenticato: prima la landing, poi il login/registrazione
  if (!user) {
    if (showLanding) {
      return (
        <LandingScreen
          onLogin={() => {
            setAuthMode("login");
            setShowLanding(false);
          }}
          onRegister={() => {
            setAuthMode("register");
            setShowLanding(false);
          }}
        />
      );
    }
    return <LoginScreen key={authMode} mode={authMode} onMode={setAuthMode} />;
  }

  // Evidenziazione nella barra: le pagine "figlie" accendono la voce del menu da cui si raggiungono
  const navPage = { campagna: "home", "risultato-battaglia": "home", catalogo: "collezione" }[page] ?? page;
  const known = KNOWN_PAGES;

  return (
    <div className={`app ${page === "gioca" ? "game-page" : ""}`}>
      <Header page={navPage} setPage={(p) => go(p)} credits={shopBalance ?? ((user.credits ?? 0) + earned.credits)} />
      {sessionError && <RequestState status="error" error={sessionError} retry={restore} />}
      {page === "home" && <HomeScreen go={go} toast={toast} activeDeck={activeDeck} setActiveDeck={setActiveDeck} />}
      {(page === "collezione" || page === "catalogo") && <CollectionScreen key={page} go={go} catalog={page === "catalogo"} />}
      {page === "deck" && <DeckScreen key={JSON.stringify(pageParams)} initial={pageParams} toast={toast} />}
      {page === "gioca" && (
        <GameScreen
          key={JSON.stringify(pageParams)}
          user={user}
          initial={pageParams}
          go={go}
          toast={toast}
        />
      )}
      {page === "campagna" && (
        <BattleScreen
          result={battle}
          onResult={(result) => {
            setBattle(result);
            go("risultato-battaglia");
          }}
          go={go}
        />
      )}
      {page === "risultato-battaglia" && <BattleResultScreen result={battle} go={go} />}
      {(page === "profilo" || page === "impostazioni") && (
        <ProfileScreen
          key={page}
          settings={page === "impostazioni"}
          go={go}
          credits={shopBalance ?? ((user.credits ?? 0) + earned.credits)}
        />
      )}
      {page === "negozio" && <ShopScreen onBalance={setShopBalance} />}
      {!known.includes(page) && <PlaceholderScreen id={page} back={() => go("home")} />}
      <Toast message={message} />
    </div>
  );
}