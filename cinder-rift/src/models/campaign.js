export const CAMPAIGN_INTRO = [
  'Dopo l’Atomic Eclipse, il Cobalt-137 è diventato la risorsa più preziosa della Terra. Le cinque fazioni lo contendono per sopravvivere, alimentare le proprie tecnologie o perseguire i rispettivi obiettivi. Nel caos seguito all’Eclisse, gli Alieni del Raccolto hanno individuato un’opportunità: chi riuscirà a controllare il Cobalt terrestre potrà esercitare un potere decisivo sull’intero pianeta.',
  'THE COBALT SOVEREIGN è un’entità appartenente alla fazione Void Visitors. Non è il capo supremo degli Alieni, ma il suo vice e uno dei suoi ufficiali più fidati. Gli è stata affidata una missione precisa: organizzare e governare lo sfruttamento del Cobalt sulla Terra, assicurandosi che nessuna fazione possa controllarne autonomamente i giacimenti.',
  'Per riuscirci, il Sovereign non agisce apertamente. Ha stretto accordi con cinque individui potenti, uno per ciascuna fazione. A ognuno ha promesso ciò che desidera in cambio di obbedienza e supporto: energia, potere, protezione, conoscenza o accesso al Cobalt. I cinque miniboss controllano punti strategici della rete di estrazione e mantengono attivo il sistema che convoglia il Cobalt verso il Sovereign.',
]

export const CAMPAIGN_STAGES = [
  {
    id: '1',
    name: 'THE EXECUTOR',
    faction: 'Cyborg',
    role: 'Comandante industriale',
    area: 'Il Basso',
    lore: 'Gestisce gli impianti automatizzati e costruisce le apparecchiature che estraggono e convogliano il Cobalt. Il Sovereign gli ha promesso accesso a energia sufficiente per mantenere operative le unità del Syndicate.',
  },
  {
    id: '2',
    name: 'THE BEHEMOTH',
    faction: 'Irradiated',
    role: 'Predatore mutato',
    area: 'Il Pozzo',
    lore: 'Una creatura enorme che accumula Cobalt nel proprio organismo e difende un giacimento instabile. Il Sovereign sfrutta la sua fame incontrollabile, alimentandola in cambio della protezione del nucleo locale.',
  },
  {
    id: '3',
    name: 'THE PROPHET',
    faction: 'Eldritch Coven (Cultisti)',
    role: 'Sacerdote dell’Eclisse',
    area: 'Il Pozzo',
    lore: 'Ha convinto i suoi seguaci che il Sovereign sia un messaggero di una potenza superiore. Coordina rituali e attività che mantengono stabile il flusso di Cobalt verso la rete.',
  },
  {
    id: '4',
    name: 'THE WARDEN',
    faction: 'Human Resistance (Sapiens)',
    role: 'Comandante dei bunker',
    area: 'Pier 9',
    lore: 'Ha stretto un patto segreto con il Sovereign: fornisce accesso a depositi e infrastrutture in cambio di Cobalt per alimentare e proteggere il proprio insediamento. La sua scelta mette a rischio altri sopravvissuti.',
  },
  {
    id: '5',
    name: 'THE ARCHON',
    faction: 'Void Visitors (Alieni)',
    role: 'Ufficiale del Raccolto',
    area: 'Pier 9',
    lore: 'È un subordinato del Sovereign incaricato di sorvegliare il nucleo principale e coordinare la tecnologia di trasferimento aliena. È l’ultimo ostacolo prima che la rete venga disattivata.',
  },
  {
    id: '6',
    name: 'THE COBALT SOVEREIGN',
    faction: 'Void Visitors (Alieni)',
    role: 'Vice-comandante del Raccolto',
    area: 'Centro di accumulo',
    finalBoss: true,
    lore: 'Il Sovereign è un comandante alieno biomeccanico, dall’aspetto elegante e cristallino, diverso dall’estetica industriale dei Cyborg. È stato inviato sulla Terra dal comando del Raccolto per assumere il controllo operativo del Cobalt-137 e preparare il pianeta allo sfruttamento su larga scala.',
  },
]
