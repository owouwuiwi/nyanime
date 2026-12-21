# Documentazione Nyanime

Le guide descrivono il codice presente nel repository. Alcune funzioni dipendono
da un'estensione compatibile, da un servizio esterno o dalle capacità del dispositivo.
I documenti tecnici in inglese conservano i nomi delle API e dei componenti.

Per installare Nyanime parti dai [primi passi](getting-started.md). Consulta il
[changelog](../CHANGELOG.md) per le novità di ogni versione e la
[guida agli aggiornamenti](update-history.md) per le note mostrate nell'app.

## Per chi usa l'app

| Guida | Contenuto |
| --- | --- |
| [Interessi e consigli](interests.md) | Riga Per te, preferenze dalle copertine, esclusioni e azzeramento degli interessi. |
| [Ricerca nelle impostazioni](interests.md#ricerca-nelle-impostazioni) | Ricerca per testo e modello locale facoltativo per i processi a 64 bit. |
| [Pannello di tracking](tracking-panel.md) | Stati, progresso, voti reali, dati personali senza account, salvataggio e Annulla. |
| [Invii ai tracker](tracking-outbox.md) | Coda persistente, limiti dei servizi, conflitti e Annulla per campo. |
| [Notifiche per titolo](release-alert-controls.md) | Silenziare singoli titoli, filtro Segui e controlli Android. |
| [Condivisione in Nyanime](content-sharing.md) | Schede, episodi con minutaggio e capitoli con pagina, senza logica specifica delle fonti. |
| [Primi passi e FAQ](getting-started.md) | Installazione, aggiornamenti, estensioni, preferenze e problemi comuni. |
| [Guida di benvenuto](welcome.md) | Primo avvio, scelta dello stile al secondo passo, permessi, aggiornamenti e ripristino. |
| [Versioni e aggiornamenti](versioning.md) | Numerazione a quattro componenti, scelta dei canali e compatibilità OTA. |
| [Aggiornamenti e storico](update-history.md) | Versioni intermedie, note suddivise per categoria e cronologia completa anche offline. |
| [Trasferimento del repository](repository-migration.md) | Nuovo proprietario, continuità degli aggiornamenti e dei collegamenti. |
| [Aiuto](support.md) | Archiviazione, migrazione, tracker e risoluzione dei problemi. |
| [Privacy](privacy.md) | Dati locali, connessioni esterne e controlli disponibili. |
| [Tutte le funzionalità](features.md) | Catalogo delle funzioni video, manga, librerie, rete e dati. |
| [Interfaccia](nyanime-ui.md) | Tema, stili Flat e Liquid Glass, Home Cinema o classica e azioni sulle copertine. |
| [Lettore Romanzi](novel-reader.md) | Apertura di EPUB e TXT, posizione di lettura e fonti compatibili. |
| [Compatibilità Syncplay](syncplay-compatibility.md) | Connessione a una stanza Syncplay. |
| [Attenzione alla visione](viewing-attention.md) | Funzione facoltativa, impostazioni e limiti. |
| [Smart e timer](player-startup-and-sleep.md) | Avvio di Anime4K, timer, autoplay e stanze. |
| [Manga a due pagine](two-page-reading.md) | Coppie in verticale e orizzontale, offset per capitolo, zoom e backup. |
| [AniSkip](aniskip.md) | Attivazione, associazione del titolo e segmenti disponibili. |
| [Guide episodi](episode-guides.md) | Classificazioni facoltative, associazione, numerazione, filtri e salto filler. |
| [Novità Nyanime](../CHANGELOG.md) | Modifiche del fork e collegamento allo storico upstream. |

## Funzioni e architettura

Il nuovo codice segue la [migrazione graduale verso `it.lorelore.*`](package-migration.md),
preservando aggiornamenti, dati e attribuzioni.

La [guida alle estensioni](https://owouwuiwi.github.io/example/guide/) descrive API,
esempi, Home, compilazione, firma, installazione e verifica.
Il progetto segue il modello [bring your own content](responsible-use.md).

| Guida | Contenuto |
| --- | --- |
| [AnimeSchedule facoltativo](animeschedule.md) | Collegamento guidato, RAW/SUB/DUB, limiti e widget. |
| [Uscite e calendario](release-monitor.md) | Segui, avvisi, controlli mirati, date annunciate e recupero. |
| [Schede anime e manga](title-details.md) | Ripresa, gestione di episodi e capitoli e transizioni. |
| [Aggiornamento delle schede](detail-freshness.md) | Verifiche mirate, revisioni delle fonti, cache e protezione dalle risposte obsolete. |
| [Informazioni sulle opere](work-information.md) | Approfondimenti facoltativi senza account, cataloghi, persone e associazioni. |
| [Ricerca unificata](unified-search.md) | Categorie, fonti, filtri, navigazione e limiti condivisi. |
| [Ricerca intelligente](smart-title-search.md) | Motore comune, suggerimenti, limiti, privacy e licenza SymSpellKt. |
| [Home e scoperta](discovery-home.md) | Cataloghi, associazione alle fonti, calendario, cache e ripresa. |
| [Home Cinema](home-discovery.md) | Titoli in primo piano, ripresa, consigli locali e caricamento delle sezioni. |
| [Fluidità](ui-fluidity.md) | Rendering, immagini, aggiornamenti locali e prove di scorrimento su dispositivo. |
| [Store](extension-store.md) | Inventario, Installa o Importa, fiducia e aggiornamenti delle estensioni. |
| [Controllo estensioni con VirusTotal](extension-safety.md) | Attivazione facoltativa, ricerca per impronta, invio di un APK, lettura del rapporto ed eliminazione della chiave. |
| [Importazione manuale](apk-manual-import.md) | APK firmati, con catalogo opzionale. |
| [Interoperabilità delle estensioni](extension-interoperability.md) | Contratti, capacità facoltative, SDK, identità e verifiche. |
| [Estensioni Notizie](news-extensions.md) | Fonti separate, lettore nativo, articoli salvati e avvisi facoltativi. |
| [Addon opzionali](addons.md) | Modalità installabili, logo e attivazione dichiarati, isolamento, tema e aggiornamenti. |
| [API Home anime](extension-home-api.md) | Contratto dichiarativo generico delle estensioni. |
| [API Home manga](manga-home-api.md) | Sezioni manga, capitoli, classifiche e identità degli elementi. |
| [ID per il tracking](extension-tracking-metadata.md) | Contratto facoltativo e generico per identificare titoli senza indovinare la stagione. |
| [Dall'anime al manga](anime-manga-continuity.md) | Relazioni per ID, copie verificate, archi e limiti dei checkpoint. |
| [Anime4K Smart](anime4k-smart.md) | Misure di rendering, preset, fallback e shader. |
| [Guarda insieme](watch-together.md) | Stanze cifrate, sincronizzazione, inviti e verifiche. |
| [Protezione laterale del display](privacy-display.md) | Architettura, requisiti hardware e verifica fisica. |
| [Cast](casting.md) | Google Cast, UPnP/DLNA, telecomando, relay locale e limiti. |
| [TV in diretta](live-tv.md) | Home TV, guida, player live, ricerca, stanze e contratto generico delle estensioni. |
| [Affidabilità](app-reliability.md) | Ricerca, download, backup, copertine e prestazioni. |
| [Ripartenza dopo un crash](crash-recovery.md) | Riapertura, dettagli locali e condivisione volontaria del rapporto. |
| [Motore di download](download-components.md) | Accelerazione adattiva, ripresa verificata, esecuzione Android e componenti riutilizzati. |
| [Aggiornamenti delle estensioni](extension-update-alerts.md) | Frequenza dei controlli e deduplicazione delle notifiche. |
| [Cataloghi delle estensioni](extension-catalogues.md) | Importazione e collegamento esplicito degli APK locali agli aggiornamenti. |
| [Regressioni del player](stability-regressions.md) | Verifiche native e del ciclo di vita del player. |
| [Verifica del 6 ottobre](regression-audit-2026-10-06.md) | Correzioni di Home, tracking e notifiche, controlli eseguiti e limiti della prova. |

## Sviluppo e provenienza

- [Contribuire e compilare](../CONTRIBUTING.md).
- [Tema e stile](modern-theme.md). Preferenze, conferme al primo avvio, aggiornamenti e icona Android.
- [Traduzioni](../i18n/README.md).
- [Benchmark](../macrobenchmark/README.md): misurazioni dedicate.
- [Dipendenze conservate localmente](../vendor/README.md).
- [Librerie native e sorgenti](../tools/native/README.md). Player, archivi di ricompilazione, pagine da 16 KiB e LiteRT-LM.
- [Crediti e licenze](credits.md).
- [Integrazione Animetail](animetail-integration.md): upstream ufficiale, aggiornamenti e verifiche.
- [Integrazione Mihon](mihon-integration.md): riferimento stabile, adattamenti, compatibilità e verifiche.
- [Presentazione del player e attribuzioni](player-presentation.md).
- [Contratto opzionale delle fonti Romanzi](novel-sources.md).
- [Migrazione dalla prova NyanimeB](normal-migration.md).
- [Licenza e copyright Nyanime](licensing.md).
- [Verifica delle attribuzioni del 16 ottobre 2026](license-audit-2026-10-16.md): inventario, testi offline, sorgenti pubblicati e limiti dei controlli.
- [Changelog storico AniYomi](history/aniyomi-changelog.md): archivio upstream,
  non elenco delle release Nyanime.

- [Distribuzioni e aggiornamenti delle estensioni](extension-distributions.md)
