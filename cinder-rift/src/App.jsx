import { useCallback, useEffect, useRef, useState } from "react";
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
import BackofficeScreen from "./screens/BackofficeScreen.jsx";
import PlaceholderScreen from "./screens/PlaceholderScreen.jsx";
import { useToast } from "./hooks/useToast.js";
import { useAuth } from "./context/AuthContext.jsx";
import { useChallenges } from "./hooks/useChallenges.js";
import { getPlayerInventory } from "./services/shopService.js";
import { canAccessBackoffice } from "./utils/adminAccess.js";
import LandingScreen from "./screens/LandingScreen.jsx";
import { ChevronRight } from "lucide-react";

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
  "backoffice",
];
const ROUTABLE_PAGES = new Set(KNOWN_PAGES);

function pageFromHash(user = null) {
  const hash = window.location.hash.slice(1).split("?")[0];
  if (!ROUTABLE_PAGES.has(hash)) return "home";
  if (hash === "backoffice" && !canAccessBackoffice(user)) return "home";
  return hash;
}

export default function App() {
  const { user, token, checking, sessionError, restore } = useAuth(); // user null = non autenticato
  const [page, setPage] = useState(() => pageFromHash(user));
  const [pageParams, setPageParams] = useState(null); // es. { open: idSfida } per aprire un resoconto
  const [authMode, setAuthMode] = useState("login"); // 'login' | 'register'
  const [showLanding, setShowLanding] = useState(true); // true all'avvio: prima si vede la landing
  const [showWelcome, setShowWelcome] = useState(false);
  const [battle, setBattle] = useState(null); // ultimo risultato della campagna PvE (solo sessione)
  const [activeDeck, setActiveDeck] = useState("principale"); // mazzo "in uso" nelle sfide di Gioca
  const [shopBalance, setShopBalance] = useState(null);
  const [balanceError, setBalanceError] = useState(null);
  const balanceRequest = useRef(0);
  const [message, toast] = useToast();
  const { earned } = useChallenges();

  const refreshBalance = useCallback(async (signal) => {
    if (!token) return;
    const requestId = ++balanceRequest.current;
    try {
      const inventory = await getPlayerInventory(token, signal);
      if (signal?.aborted || requestId !== balanceRequest.current) return;
      setShopBalance(inventory.cobaltShards);
      setBalanceError(null);
    } catch (error) {
      if (signal?.aborted || requestId !== balanceRequest.current) return;
      setBalanceError(error);
    }
  }, [token, user]);

  const handleBalanceUpdate = useCallback((balance) => {
    setShopBalance(balance);
    setBalanceError(null);
  }, []);

  const handleBattleResult = (result) => {
    setBattle(result);
    go("risultato-battaglia");
    void refreshBalance();
  };

  useEffect(() => {
    if (!user || !token) {
      balanceRequest.current++;
      setShopBalance(null);
      setBalanceError(null);
      return;
    }

    const controller = new AbortController();
    void refreshBalance(controller.signal);
    return () => controller.abort();
  }, [user, token, refreshBalance]);

  // Navigazione con parametri opzionali: go('gioca', { open: 3 })
  const go = (target, params = null) => {
    const safeTarget = target === "backoffice" && !canAccessBackoffice(user) ? "home" : target;
    setPageParams(safeTarget === target ? params : null);
    setPage(safeTarget);
    const url = `${window.location.pathname}${window.location.search}#${safeTarget}`;
    const state = { page: safeTarget, pageParams: safeTarget === target ? params : null };
    if (window.location.hash === `#${safeTarget}`) {
      window.history.replaceState(state, "", url);
    } else {
      window.history.pushState(state, "", url);
    }
    window.scrollTo(0, 0);
  };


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
      const target = pageFromHash(user);
      setPage(target);
      setPageParams(target === "home" && !canAccessBackoffice(user) ? null : (event?.state?.pageParams ?? null));
      if (window.location.hash.slice(1).split("?")[0] !== target) {
        const url = `${window.location.pathname}${window.location.search}#${target}`;
        window.history.replaceState({ page: target, pageParams: null }, "", url);
      }
      window.scrollTo(0, 0);
    };

    const initialTarget = pageFromHash(user);
    setPage(initialTarget);
    if (window.location.hash.slice(1).split("?")[0] !== initialTarget) {
      const url = `${window.location.pathname}${window.location.search}#${initialTarget}`;
      window.history.replaceState({ page: initialTarget, pageParams: null }, "", url);
    }
    window.addEventListener("popstate", syncPageFromHistory);
    window.addEventListener("hashchange", syncPageFromHistory);
    return () => {
      window.removeEventListener("popstate", syncPageFromHistory);
      window.removeEventListener("hashchange", syncPageFromHistory);
    };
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
    return (
      <LoginScreen
        key={authMode}
        mode={authMode}
        onMode={setAuthMode}
        onRegistered={() => {
          setShowWelcome(true);
          go("home");
        }}
      />
    );
  }

  // Evidenziazione nella barra: le pagine "figlie" accendono la voce del menu da cui si raggiungono
  const navPage = { campagna: "home", "risultato-battaglia": "home", catalogo: "collezione" }[page] ?? page;
  const known = KNOWN_PAGES;

  return (
    <div className={`app ${page === "gioca" ? "game-page" : page === "campagna" ? "campaign-page" : ""}`}>
      {showWelcome ? (
        <div className="welcome-overlay">
          <section className="welcome-modal" role="dialog" aria-modal="true" aria-labelledby="welcome-title">
            <img className="welcome-logo" src="/img/logo-cinder-rift-bianco.png" alt="Cinder-Rift" />
            <h1 id="welcome-title">BENVENUTO IN CINDER-RIFT, SOPRAVVISSUTO!</h1>
            <div className="login-divider"><i /></div>
            <p>Il mondo che conoscevi non esiste più. Dalle ceneri dell'Eclisse Atomica ha inizio la tua storia.</p>
            <p className="welcome-lead">Per affrontare le prime sfide, hai ricevuto gratuitamente:</p>
            <ul className="welcome-rewards">
              <li><strong>500 Scaglie di Cobalt</strong> per aprire i tuoi primi pacchetti e arricchire la tua collezione.</li>
              <li><strong>Uno Starter Deck</strong> pronto all'uso per iniziare la campagna e mettere alla prova le tue abilità strategiche.</li>
            </ul>
            <p>Raccogli risorse, potenzia il tuo mazzo e dimostra di saper sopravvivere in un mondo in rovina.</p>
            <p className="welcome-goodluck"><em>Buona fortuna, Sopravvissuto. Il tuo destino è nelle tue carte.</em></p>
            <button className="btn-primary welcome-continue" type="button" autoFocus onClick={() => {
              setShowWelcome(false);
              go("home");
            }}>
              <span>Inizia la tua avventura !</span><ChevronRight size={22} />
            </button>
          </section>
        </div>
      ) : (
        <>
          <Header
            page={navPage}
            setPage={(p) => go(p)}
            credits={shopBalance}
            balanceError={balanceError}
            onRefreshBalance={() => { void refreshBalance(); }}
          />
          {sessionError && <RequestState status="error" error={sessionError} retry={restore} />}
          {page === "home" && <HomeScreen go={go} toast={toast} activeDeck={activeDeck} setActiveDeck={setActiveDeck} recentBattle={battle} onResult={handleBattleResult} />}
          {(page === "collezione" || page === "catalogo") && <CollectionScreen key={page} go={go} catalog={page === "catalogo"} />}
          {page === "deck" && <DeckScreen key={JSON.stringify(pageParams)} initial={pageParams} toast={toast} />}
          {page === "gioca" && (
            <GameScreen
              key={JSON.stringify(pageParams)}
              user={user}
              initial={pageParams}
              go={go}
              toast={toast}
              onResult={handleBattleResult}
            />
          )}
          {page === "campagna" && (
            <BattleScreen
              result={battle}
              onResult={handleBattleResult}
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
              onResult={handleBattleResult}
            />
          )}
          {page === "negozio" && <ShopScreen onBalance={handleBalanceUpdate} />}
          {page === "backoffice" && canAccessBackoffice(user) && <BackofficeScreen toast={toast} />}
          {!known.includes(page) && <PlaceholderScreen id={page} back={() => go("home")} />}
        </>
      )}
      <Toast message={message} />
    </div>
  );
}
