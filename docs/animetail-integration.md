# Integrazione Animetail

L'upstream diretto di Nyanime è [Animetail](https://github.com/Animetailapp/Animetail).
Per la 0.84.0.0 la base ufficiale è la [revisione `471f7ed5`](https://github.com/Animetailapp/Animetail/commit/471f7ed5f80b342795059fc9882d82f82c832163).
Lo storico conserva le correzioni riprese da AnimeNY e le rispettive attribuzioni.
I crediti dei progetti sono in [Crediti e licenze](credits.md).

L'integrazione usa Metro per il grafo dell'app, Navigation 3 per le destinazioni
e SQLDelight asincrono con AndroidX Bundled SQLite per i database delle librerie.
Le estensioni APK esistenti accedono ai propri contratti tramite il ponte Injekt.
Percorsi dei database, migrazioni e presentazione seguono i dati e l'interfaccia
di Nyanime.

## Integrare un aggiornamento

1. Aggiorna il riferimento all'upstream con `git fetch --no-tags animetail master`.
   Se il remoto manca, aggiungilo con
   `git remote add animetail https://github.com/Animetailapp/Animetail.git`.
2. Parti da `dev` in un branch di integrazione. Usa `git merge-base HEAD animetail/master`
   per individuare l'antenato comune e rivedi le modifiche successive nell'upstream.
   Integra l'aggiornamento conservando l'ascendenza Git e verifica i conflitti
   rispetto a schema, navigazione, player e ABI delle estensioni.
3. Esegui le verifiche delle migrazioni SQLDelight e i test mirati. Installa il
   candidato sopra l'ultima versione supportata con dati di prova. Verifica stato e
   preferenze di libreria, APK installati e importati, backup, player e lettore.
4. Registra la revisione Animetail effettivamente integrata e aggiorna le
   attribuzioni dei componenti aggiunti. Sul commit destinato alla distribuzione
   esegui le [verifiche della modifica](../CONTRIBUTING.md#verificare-una-modifica)
   e controlla i [requisiti di pubblicazione e compatibilità OTA](versioning.md#publication-and-permanent-compatibility).

## Provenienza di AnimeNY

L'integrazione storica di AnimeNY è registrata nel commit Nyanime
`26817a839ea18187848f910369fdc7cfc2a78227`. Il primo genitore,
`9f618c5119c81e6f02286ab0eefbe24c248720b8`, conserva l'ascendenza
AnimeNY con gli autori, gli avvisi e la licenza Apache-2.0.
