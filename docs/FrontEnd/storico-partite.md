# Consultazione dello storico

ID: F08 · Perimetro: confermato; storico Ranked/Friendly/PvE integrato nel client.
Implementazione: Home, PVP e profilo leggono lo storico backend; il profilo calcola statistiche dai record e consente di aprire i dettagli nel visualizzatore condiviso. Responsabile: DA DEFINIRE (Web Developer).
Ultimo aggiornamento significativo: **2026-12-10**, allineamento documentale ai sorgenti locali.

## Comportamento frontend implementato

Il [servizio PvP](../../cinder-rift/src/services/pvpService.js) legge lo storico con il Bearer JWT F01. [Home](../../cinder-rift/src/screens/HomeScreen.jsx), [PVP](../../cinder-rift/src/screens/GameScreen.jsx) e [profilo](../../cinder-rift/src/screens/ProfileScreen.jsx) presentano dati reali dell’account, con caricamento, elenco vuoto ed errori. Il profilo ricava vittorie, sconfitte e pareggi dai record disponibili e mostra i premi restituiti; i profili pubblici arricchiscono i dati degli avversari quando disponibili. Un nuovo account non mostra partite inventate.

La consultazione dei dettagli converte il record in un risultato per `BattleResultScreen`, condivisa con PvE/PvP. Il log resta autorevole; dati mancanti o non riconosciuti non sono ricostruiti arbitrariamente. Il replay è locale e non avvia una nuova partita. Lo storico non contiene titolo o ID dello stage PvE: la voce usa «Campagna», salvo l’associazione con l’ultima risposta PvE ancora disponibile nella sessione descritta in [F07](sfide-simulazione.md#risultati-e-replay).

Ordinamento, filtro server, modalità, campi, premi e delta ranking sono definiti esclusivamente nel [contratto canonico BackEnd F08](../BackEnd/storico-partite.md). Non è disponibile una leaderboard. Il risultato in memoria si perde al ricaricamento; le partite archiviate restano leggibili dalle API.

## Verifiche e limiti

Il **2026-12-10** sono stati confrontati servizi e schermate con il contratto F08. Questa revisione documentale non esegue test dedicati allo storico, prove browser o chiamate live al backend. Le evidenze backend conservano date e limiti nella pagina canonica; non costituiscono una nuova verifica integrata del client.

## Collegamenti

- [Servizio storico F08](../BackEnd/storico-partite.md)
- [Sfide F07](sfide-simulazione.md)
- [Indice FrontEnd](README.md)
