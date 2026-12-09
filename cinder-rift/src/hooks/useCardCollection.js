import { useEffect, useMemo, useState } from "react";
import { defaultFilters } from "../models/cards.js";
import { fromApiCard, toApiFilters, SORT_PARAM, defaultDirection } from "../models/cardApi.js";
import {
  buildCollectionParams, getCollection, getCatalog, updateCollectionTradability,
} from "../services/cardService.js";
import { useAuth } from "../context/AuthContext.jsx";
import { useDebouncedValue } from "./useDebouncedValue.js";

/**
 * Stato della Collezione (o del Catalogo con `catalog: true`).
 * Filtri, ordinamento e pagina vengono mandati al backend (GET /api/users/me/collections, GET /api/cards).
 *   status: 'loading' | 'ready' | 'error'   (durante un nuovo caricamento `visible` mostra ancora i risultati precedenti)
 */
export function useCardCollection({ catalog = false } = {}) {
  const { token } = useAuth();
  const [filters, setFilters] = useState(defaultFilters);
  const [sort, setSort] = useState("rarita");
  const [direction, setDirection] = useState("desc");
  const [page, setPage] = useState(1);
  const [reload, setReload] = useState(0);
  const [result, setResult] = useState({ status: "loading", data: null, error: null });

  // Ogni cambio di filtro riporta alla prima pagina.
  const patch = (changes) => {
    setFilters((f) => ({ ...f, ...changes }));
    setPage(1);
  };
  // Il backend accetta una sola fazione / rarità alla volta: ogni scelta sostituisce la precedente, cliccarla di nuovo la toglie.
  const toggle = (key, value) => patch({ [key]: filters[key].includes(value) ? [] : [value] });
  const reset = () => {
    setFilters(defaultFilters);
    setPage(1);
  };
  const changeSort = (value) => {
    setSort(value);
    setDirection(defaultDirection(value));
    setPage(1);
  };
  const changeDirection = (value) => {
    setDirection(value);
    setPage(1);
  };
  const retry = () => setReload((n) => n + 1);
  const updateTradableCopies = async (card, tradableReplica) => {
    const raw = await updateCollectionTradability(card.cardId, card.cardArtId, tradableReplica, { token });
    const updated = fromApiCard(raw);
    setResult((current) => {
      if (!current.data) return current;
      return {
        ...current,
        data: {
          ...current.data,
          items: current.data.items.map((item) => item.id === updated.id ? updated : item),
        },
      };
    });
    return updated;
  };

  // Parametri della richiesta, ritardati un attimo: slider e ricerca non devono fare una chiamata a ogni movimento.
  const params = useMemo(
    () => buildCollectionParams({ filters: toApiFilters(filters), sort: SORT_PARAM[sort], direction, page }),
    [filters, sort, direction, page],
  );
  const settled = useDebouncedValue(params, 200);

  useEffect(() => {
    const controller = new AbortController();
    setResult((r) => ({ ...r, status: "loading", error: null }));
    (catalog ? getCatalog : getCollection)(settled, { token, signal: controller.signal })
      .then((raw) =>
        setResult({
          status: "ready",
          error: null,
          data: {
            items: raw.items.map(fromApiCard),
            page: raw.page + 1, // il backend conta le pagine da 0
            pageCount: Math.max(1, raw.totalPages),
            total: raw.totalElements,
          },
        }),
      )
      .catch((error) => {
        if (controller.signal.aborted) return; // richiesta superata da una più recente
        setResult((r) => ({ ...r, status: "error", error }));
      });
    return () => controller.abort();
  }, [settled, token, reload, catalog]);

  const { status, data, error } = result;

  // Se il backend risponde con una pagina vuota ma ci sono risultati (es. si sono ridotti i filtri), si torna alla prima.
  useEffect(() => {
    if (status === "ready" && data && data.items.length === 0 && data.total > 0 && page > 1) setPage(1);
  }, [status, data, page]);

  const isFiltered = JSON.stringify(filters) !== JSON.stringify(defaultFilters);

  return {
    filters, patch, toggle, reset, isFiltered,
    sort, changeSort, direction, changeDirection,
    status, error, retry,
    updateTradableCopies: catalog ? undefined : updateTradableCopies,
    loaded: data !== null,
    visible: data?.items ?? [],
    total: data?.total ?? 0,
    counts: null, // il backend non fornisce i totali per tipo: le schede mostrano solo il nome
    page: data?.page ?? page,
    pageCount: data?.pageCount ?? 1,
    setPage,
  };
}
