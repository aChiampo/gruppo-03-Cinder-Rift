// Traduzione tra i dati del backend (carte/collezione) e il modello usato dall'interfaccia.
// Il backend accetta UN solo valore per fazione, rarità e tipo; sort/direction e filtri numerici sono lato server.
import { ENERGY_RANGE, STAT_RANGE, isNarrowed } from './cards.js'

const invert = (obj) => Object.fromEntries(Object.entries(obj).map(([k, v]) => [v, k]))

const FACTION_ID = { CYB: 'cyborg', RAD: 'radioattivi', SAP: 'sapiens', CLT: 'cultisti', ALN: 'alieni' }
const FACTION_CODE = invert(FACTION_ID)
const RARITY_ID = { COMMON: 'comune', RARE: 'rara', EPIC: 'epica', LEGENDARY: 'leggendaria' }
const RARITY_CODE = invert(RARITY_ID)

// Etichette usate dal Deck builder
export const FACTION_LABEL = { CYB: 'Cyborg', RAD: 'Mutante', SAP: 'Sapiens', CLT: 'Cultista', ALN: 'Alieno' }
export const RARITY_LABEL = { COMMON: 'Comune', RARE: 'Rara', EPIC: 'Epica', LEGENDARY: 'Leggendaria' }

export const SORT_PARAM = { rarita: 'rarity', nome: 'name', energia: 'energy', attacco: 'attack', difesa: 'defense', fazione: 'faction' }
/** Nome e fazione dalla A alla Z, tutto il resto dal valore più alto. */
export const defaultDirection = (sort) => (sort === 'nome' || sort === 'fazione' ? 'asc' : 'desc');

/** Filtri dell'interfaccia -> filtri del backend. Gli intervalli completi non vengono inviati. */
export function toApiFilters(f) {
  const out = {};
  if (f.query?.trim()) out.name = f.query.trim();
  if (f.type !== 'all') out.type = f.type.toUpperCase(); // CREATURE | EQUIPMENT
  if (f.factions[0]) out.faction = FACTION_CODE[f.factions[0]];
  if (f.rarities[0]) out.rarity = RARITY_CODE[f.rarities[0]];
  if (isNarrowed(f.energy, ENERGY_RANGE)) Object.assign(out, { energyMin: f.energy[0], energyMax: f.energy[1] });
  if (isNarrowed(f.attack, STAT_RANGE)) Object.assign(out, { attackMin: f.attack[0], attackMax: f.attack[1] });
  if (isNarrowed(f.defense, STAT_RANGE)) Object.assign(out, { defenseMin: f.defense[0], defenseMax: f.defense[1] });
  return out;
}

const firstArt = (item) => item.imageUrl ?? item.artworks?.find((a) => a.imageUrl)?.imageUrl ?? null;

/** Carta del backend -> carta della Collezione. Campi che il backend non fornisce restano vuoti. */
export function fromApiCard(item) {
  const equipment = item.type?.code === 'EQUIPMENT';
  const owned = item.ownedReplica !== undefined;
  return {
    id: owned ? `${item.cardId}:${item.cardArtId}` : String(item.id),
    cardId: item.cardId ?? item.id,
    cardArtId: item.cardArtId,
    owned: owned ? item.ownedReplica : undefined,
    tradable: owned ? item.tradableReplica : undefined,
    type: equipment ? 'equipment' : 'creature',
    name: item.name ?? '',
    rarity: RARITY_ID[item.rarity?.code] ?? 'comune',
    faction: equipment ? null : (FACTION_ID[item.faction?.code] ?? null),
    energy: item.energyCost ?? 0,
    power: item.power ?? 0,
    attack: item.attack ?? 0,
    defense: item.defense ?? 0,
    duration: 'Round', // regolamento: l'equipaggiamento resta attivo per il round
    effect: '',
    flavor: '',
    accent: '#44C3F4',
    art: { src: firstArt(item) },
  };
}

/** Riga di collezione del backend -> carta nella forma usata dai componenti del Deck builder. */
export function toBuilderCard(row) {
  const equipment = row.type?.code === 'EQUIPMENT';
  return {
    id: `${row.cardId}:${row.cardArtId}`,
    type: equipment ? 'equipment' : 'creature',
    name: row.name,
    faction: equipment ? undefined : (FACTION_LABEL[row.faction?.code] ?? row.faction?.name),
    rarity: RARITY_LABEL[row.rarity?.code] ?? row.rarity?.name,
    energy: row.energyCost ?? 0,
    attack: row.attack ?? 0,
    defense: row.defense ?? 0,
    power: row.power ?? 0,
    image: row.imageUrl || undefined,
  };
}
