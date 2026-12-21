# Tutte le funzionalità di Nyanime

Questa guida descrive Nyanime 0.90.0.0, comprese le funzioni ereditate dai
progetti di origine. I nomi dei comandi seguono la traduzione italiana.
Le funzioni disponibili dipendono anche dalle estensioni installate.

## Interfaccia e navigazione

La [guida di benvenuto](welcome.md) prepara lo spazio per i file. Al secondo
passaggio scegli il tema e lo stile, poi tocca **Continua**. Seguono i permessi
facoltativi, il canale di aggiornamento e l'eventuale ripristino di un backup.
Puoi rivedere la guida in **Altro → Impostazioni → Avanzate → Guida di benvenuto**.

In **Altro → Impostazioni → Aspetto** puoi cambiare separatamente le tre scelte
che determinano l'[aspetto di Nyanime](nyanime-ui.md).

- **Tema** permette di seguire il sistema o scegliere Chiaro o Scuro anche in Home Cinema.
  L'opzione AMOLED si applica al tema scuro.
- **Liquid Glass** estende i controlli traslucidi della Home Cinema al resto
  dell'app e alla barra di navigazione. Sulle nuove installazioni il comando è
  spento e lo stile è Flat.
- **Home classica** ripristina la disposizione precedente dei contenuti della
  Home. La disposizione iniziale è Cinema.

La barra predefinita comprende **Home**, **Libreria**, **Cerca**, **Uscite** e
**Altro**. In **Altro** trovi anche lo **Store** per gestire le estensioni.

Puoi attivare i [controlli manuali con VirusTotal](extension-safety.md)
da **Impostazioni → Sicurezza e privacy**. Sono spenti all’inizio. Puoi controllare
l’impronta di un APK nello Store o nell’anteprima di importazione.

L'animazione di avvio scompare dopo 19 visualizzazioni, salvo scelta esplicita
di mostrarla sempre. La riduzione del movimento ha la precedenza.

## Notizie facoltative

Puoi gestire le estensioni Notizie da **Altro → Store → Notizie**.
La categoria compare nella Home quando abiliti un'estensione compatibile.
L'installazione richiede la tua conferma.

**Ultime**, **Per te** e **Salvati** offrono articoli compatti, filtri e un lettore
nativo con dimensione del testo, immagini ingrandibili e collegamento all'originale.
Da questa Home, **Cerca** cerca articoli; le fonti prive di ricerca usano gli
articoli già disponibili. Il testo salvato funziona offline, le immagini dipendono
dalla cache. Backup completi includono preferenze e articoli salvati.

Gli interessi partono dalla libreria e dai titoli seguiti: gli abbinamenti automatici
usano ID verificati, quelli incerti richiedono una scelta. Gli avvisi sono spenti
inizialmente e configurabili per fonte; quando attivi, il controllo è ogni ora e
Android può ritardarlo. Le notizie restano separate dagli avvisi di episodi/capitoli.
[Contratto e limiti](news-extensions.md).

## Catalogo video e ricerca

Le estensioni TV compatibili aggiungono una Home **TV** con canali, preferiti,
programmi in onda e guida a lista o griglia. La diretta usa un player esplicito,
senza episodi fittizi; ricerca, condivisione, backup delle preferenze e stanze
riutilizzano i motori dell’app. Cataloghi e regole rimangono nelle estensioni.
[Funzioni, capacità e limiti della TV](live-tv.md).

| Area | Funzioni |
| --- | --- |
| Scoperta | Tendenze, stagioni, classifiche, ricerca, dettagli, immagini e collegamenti ai titoli. |
| Calendario | Uscite nel fuso orario locale, selezione delle date e navigazione dei giorni. La messa in onda non garantisce disponibilità nella fonte. |
| Cataloghi | AniList come catalogo principale; Kitsu per i feed supportati quando il principale non è disponibile. Il calendario dettagliato non ha un equivalente Kitsu. |
| Apertura | Ricerca di titolo e stagione nelle estensioni abilitate, riutilizzo delle associazioni valide, verifica degli episodi e possibilità di cambiare versione. |
| Ricerca unificata | Categorie, generi e fonti compatibili, risultati progressivi e nuovi tentativi per le sole fonti che hanno dato errore. |
| Continuità | Cache dei feed video, contenuti mantenuti durante il refresh, paginazione e nuovi tentativi per sezione. |

L'associazione automatica non installa estensioni né aggiunge tracker. Quando le
edizioni sono ambigue puoi cercare nelle fonti o cambiare associazione.
In incognito non viene salvata una nuova associazione persistente.

## Informazioni sulle opere

Le schede possono essere completate con informazioni pubbliche da **AniList**
per anime e manga, **TVmaze** per serie televisive e **Wikidata** per film.
L'attivazione è facoltativa e non richiede account o chiavi; i dati della fonte
restano prioritari. I Dettagli mostrano le informazioni disponibili su autori,
cast, doppiatori, struttura e opere collegate. Persone e opere hanno pagine native;
la ricerca nelle fonti conserva l'accesso ai contenuti riproducibili.

Le associazioni ambigue richiedono una scelta e possono essere corrette o rimosse.
La cache funziona offline e in Solo scaricati; in incognito non vengono salvate
nuove associazioni. Consenso e scelte manuali seguono i backup delle impostazioni.
La disponibilità dei dati varia per catalogo, soprattutto per i film. I collegamenti
IMDb sono mostrati soltanto per identificatori verificati. [Guida e attribuzioni](work-information.md).

## Home delle estensioni

Le estensioni compatibili dichiarano le categorie, i nomi, le sezioni, i filtri
e le azioni. L'app interpreta il [contratto della Home](extension-home-api.md).
La disponibilità dipende dalle estensioni installate, abilitate e attendibili
e dalle capacità che dichiarano. Quando più fonti condividono una categoria,
puoi scegliere quale consultare.

In Home Cinema, **In primo piano** permette di sfogliare i titoli anche a
schermo intero. I comandi per aprire i dettagli, aggiungere alla libreria,
riprodurre, leggere o riprendere dipendono dai dati del titolo. Le classifiche
e le sezioni con date rispettano le indicazioni della fonte.

| Anime e video | Manga |
| --- | --- |
| Banner, locandine, aggiornamenti, classifiche e calendario secondo i dati forniti. | Novità, titoli in evidenza, classifiche, ultimi capitoli e aggiornamenti. |
| Categorie e nomi dichiarati dalle estensioni abilitate. | Badge, dettagli, posizioni in classifica, date e più azioni capitolo. |
| Ricerca, filtri, archivi, sezioni complete e paginazione. | Ricerca, filtri e collegamenti all'archivio attraverso il catalogo della fonte. |
| Ripresa locale indipendente dal caricamento dei feed. | Apertura del capitolo esatto, sincronizzando l'elenco completo se necessario. |
| Recupero delle copertine visibili tramite l'estensione. | Distinzione tra evento della Home, titolo in libreria e avanzamento. |

Le [Home manga](manga-home-api.md) possono indicare anche più capitoli per
titolo. I manga salvati restano disponibili dalla **Libreria** anche senza
una Home compatibile.

## Interessi e consigli

I consigli sono disattivati per impostazione predefinita. Per attivarli
apri **Altro → Interessi e consigli** e scegli **Personalizza la Home**.
La riga **Per te** propone titoli tra quelli già caricati dalle fonti e
indica il motivo della scelta. Compare quando ci sono candidati idonei.
Video e Manga hanno interessi separati. Il calcolo usa preferiti, visioni,
letture e le scelte esplicite dell'utente.

1. Tieni premuta una copertina idonea nella Home. Puoi farlo anche prima
   che compaia la riga **Per te**.
2. In **Modifica interessi**, scegli uno dei generi o una delle fonti proposte.
   Per i manga possono contribuire anche le varianti disponibili.
3. Scegli **Suggerisci più spesso**, **Suggerisci meno spesso** o
   **Escludi dai consigli**. **Automatico** lascia la scelta alle attività
   recenti. Le esclusioni riguardano i consigli e lasciano accessibili le
   sezioni della fonte.

Da **Altro → Impostazioni → Aspetto → Interessi e consigli** puoi cercare
un interesse, dimenticarlo o azzerare le scelte di entrambe le raccolte.
L'azzeramento conserva libreria, cronologia, progressi e lo stato
dell’interruttore. Disattivando **Personalizza la Home** sospendi il calcolo.
Quando la attivi, contano le tue scelte manuali e le attività successive.

In incognito i consigli sono sospesi e il profilo resta nascosto. Un preferito
che aggiungi esplicitamente resta in libreria e può contribuire in modalità
normale. Le fonti private e quelle dichiarate per adulti sono escluse dal calcolo.
La [guida agli interessi](interests.md) descrive i filtri e i loro limiti.

## Continua a guardare e continua a leggere

La ripresa usa la cronologia locale e l'ordine degli episodi o dei capitoli.
Le righe di ripresa delle Home compatibili possono mostrare i dati locali
anche mentre il catalogo della fonte si sta caricando.
Se ripristini un backup con la cronologia, la Home recupera le letture e le
visioni disponibili appena i progressi vengono salvati. Per i manga, la
categoria attiva raccoglie sia i capitoli da riprendere sia le novità della
libreria. Entrambe le righe rispettano le lingue selezionate e le esclusioni
per fonte.

Puoi nascondere un titolo da “Continua a guardare”, annullare la scelta o ripristinare
tutti i titoli nascosti. Questo non cancella cronologia, segnalibri o episodi visti.
**Solo scaricati** limita la ripresa ai contenuti disponibili sul dispositivo;
l'incognito nasconde la cronologia personale nelle Home.

## Player video

| Area | Controlli disponibili |
| --- | --- |
| Riproduzione | Play/pausa, ricerca temporale, ripresa della posizione, episodio precedente/successivo, elenco episodi, velocità e preset. |
| Video e sorgenti | Qualità, host e stagioni esposti dalla fonte, tracce video, proporzioni, orientamento e schermo intero. |
| Gesti | Volume/luminosità, avanzamento, doppio tocco configurabile, comandi multimediali e blocco dei controlli. |
| Audio | Tracce e lingue preferite, ritardo, canali, correzione del tono con variazione di velocità e amplificazione configurabile. |
| Sottotitoli | Traccia principale/secondaria, file esterni, lingue, liste di inclusione/esclusione, ritardo, velocità, font, dimensioni, bordi, colori e posizione. |
| Immagine | Decodifica hardware configurabile, renderer, debanding, luminosità del video, contrasto, saturazione, gamma e tonalità. |
| Multitasking | Pagina di visione, mini player nell'app e nel lettore manga, schermo intero, audio in background e Picture-in-Picture con controlli di sistema. |
| Strumenti | Cattura di immagini con sottotitoli facoltativi, statistiche, configurazione e script mpv, comandi e pulsanti personalizzati. |
| Alternative | Player esterno configurabile e streaming torrent tramite l'integrazione esistente, dove supportato. |

Le anteprime durante lo spostamento sulla timeline e i titoli correlati sono disponibili
quando i dati necessari vengono forniti dall'estensione o dal contenuto.

La [riproduzione integrata](integrated-playback.md) conserva una sola sessione:
ridurre il video o cambiare schermata non lo ricarica. Il mini player si sposta e
si ridimensiona; un tocco riapre la pagina con episodi e contenuti collegati.
L'audio in background è abilitato inizialmente e configurabile nelle impostazioni.

Il lettore interno usa mpv e FFmpeg. I collegamenti vengono risolti dall'estensione;
codec, qualità e tracce dipendono dal contenuto. Il percorso HLS include la
correzione nativa per ripresa e spostamenti nei flussi frammentati descritta nella
[guida FFmpeg](../tools/native/README.md). Le stanze inattive non interrogano
né modificano il player nativo.

### Anime4K

| Modalità | Comportamento |
| --- | --- |
| **Smart (SM)** | Parte dal preset compatibile più alto e riduce il carico quando le misure di rendering indicano sovraccarico. |
| **Massimo** | Selezione manuale della qualità compatibile più alta. |
| **Personalizzato** | Scelta manuale dei preset disponibili. |
| **Spento** | Disattivazione degli shader Anime4K. |

L'avvio automatico di Smart è **attivo di default** e disattivabile senza perdere
l'accesso manuale a SM. Le scelte per episodio sono conservate durante cambi qualità
e recupero dello stream. È disponibile una diagnostica del preset e delle misure.

Il controller gestisce finestre di misura dopo seek, pause e buffering, esclude
gli shader falliti e usa fallback limitati. Verifica gli shader inclusi e conserva
gli shader personalizzati che non appartengono ad Anime4K.

Gli shader ufficiali Anime4K 4.0.1 sono inclusi senza modificarne i pesi.
Smart seleziona e gestisce i preset: non classifica visivamente il contenuto e non
garantisce un miglioramento per ogni video. Il carico dipende da GPU e risoluzione.

**Anime4K è indisponibile per tutta la permanenza in una stanza**, comprese pause
e riconnessioni. Uscendo si ripristina la scelta della visione individuale.
Gli effetti locali di mpv non vengono applicati al video via Cast.

### Passaggio tra anime e manga

La scheda anime può mostrare i manga collegati tramite ID di catalogo, anche
attraverso la novel originale. Le copie disponibili nelle estensioni compatibili
vengono aperte dopo verifica degli ID; i checkpoint documentati indicano inizio,
fine e, quando esplicito, un capitolo di ripresa. Non vengono inventate
corrispondenze episodio/capitolo. La scheda manga offre anche il percorso inverso,
con scelta degli adattamenti e apertura delle copie verificate nelle estensioni.
Vedi [Passaggio tra anime e manga](anime-manga-continuity.md).

### AniSkip, timer e fine episodio

AniSkip è facoltativo: usa l'identificativo del titolo quando è disponibile
dall'estensione, da un tracker collegato oppure da una ricerca univoca nel catalogo.
Quando il servizio dispone degli intervalli, il player può proporre o eseguire
salti di sigla, conclusione e altri segmenti riconosciuti. Se i dati mancano,
la riproduzione normale prosegue.

Il timer offre **15, 30, 45, 60, 90 e 120 minuti**, una durata personalizzata da
**1 a 1439 minuti**, memoria dell'ultima durata personalizzata e **Alla fine
dell'episodio**. Un timer a tempo attivo mostra il residuo e consente di aggiungere
15 minuti, cambiare durata o annullare. La scadenza usa il tempo trascorso reale,
anche durante una pausa; ferma la riproduzione e non simula il tasto di accensione.

L'autoplay è configurabile. La scheda di fine episodio propone il successivo con
conto alla rovescia, riproduzione immediata e annullamento. La scadenza del timer
ha priorità sul cambio automatico. Il timer “Alla fine dell'episodio” riguarda
l'episodio selezionato; scegliendone un altro manualmente quella modalità viene rimossa.

## Guarda insieme

1. Apri **Guarda insieme** dalla Home o dal menu del player.
2. Crea una stanza e condividi il codice, il link d'invito o il QR.
3. Gli amici entrano e l'host sceglie titolo ed episodio.
4. Ogni telefono apre il proprio streaming; la stanza coordina i controlli.

Sono supportati fino a **otto partecipanti, host incluso**. Per l'apertura automatica
gli ospiti devono avere la stessa estensione utilizzabile e accesso alla stessa
edizione. Una fonte mancante o una durata incompatibile produce un'indicazione
e un'azione di recupero.

- Episodio scelto dall'host, play/pausa, spostamenti e velocità condivisi.
- Opzioni dell'host per limitare i controlli e attendere tutti i partecipanti.
- Timeline comune indipendente dal decoder dell'host. In Continuità il buffering
  rimane locale; la pausa coordinata richiede «Aspetta tutti».
- Preparazione iniziale parallela e limitata nel tempo, conto alla rovescia comune
  e controllo delle durate soltanto quando stabili e conosciute.
- Correzioni graduali della velocità entro il 3% e riallineamento per scostamenti
  persistenti; i messaggi vecchi non ripristinano posizioni superate.
- Indicatore centrale animato play/cuore/cerchio, nomi e iniziali dei partecipanti
  ancora in caricamento, indicazione breve di chi ha usato un controllo.
- Errori e nuovi tentativi per richieste non confermate, riconnessione e protezione
  dai comandi riferiti a un episodio precedente.
- Salti AniSkip coordinati e preparazione del riferimento al prossimo episodio,
  senza scaricare preventivamente il video.
- Scheda e conto alla rovescia del prossimo episodio condivisi, con annullamento.
- Barra della stanza durante la navigazione con episodio, numero dei partecipanti,
  ritorno al player e accesso ai dettagli.
- Servizio e notifica per mantenere la connessione mentre si usa l'app,
  con uscita esplicita dalla stanza.
- Salotto nativo, chat temporanea cifrata e reazioni disattivabili. Chat e voce
  sono accessibili anche durante video, manga e TV; il pannello si adatta
  all'orientamento e i messaggi sopra il video sono facoltativi.
- Voce WebRTC facoltativa, microfono inizialmente spento e permesso richiesto
  soltanto per attivarlo. Volume della conversazione separato dal video,
  comandi di silenziamento e uscita nella notifica. Nessuna condivisione video.
- Timer scaduto, perdita del focus audio e passaggio in background creano una
  pausa locale protetta: il Play remoto non la rimuove senza una ripresa locale.

Il trasporto usa **relay Nostr esterni e messaggi cifrati**. Non serve un account
Nyanime, un nostro backend o l'apertura di porte sul router; resta necessaria
una connessione ai relay. Non è P2P puro e non trasferisce il video tra amici.
I relay possono osservare indirizzi IP, tempi e dimensioni dei messaggi, ma non
leggere i dati cifrati della stanza. Il codice è una credenziale d'accesso:
condividerlo significa invitare chi lo riceve.

La chat mantiene al massimo 200 messaggi in memoria ed è esclusa dai backup.
La voce usa collegamenti diretti e STUN gratuiti: alcune reti possono impedirla,
senza rendere indisponibili anche chat e visione. I partecipanti vocali possono
vedere l'indirizzo IP degli altri. Dettagli nella [guida delle stanze](watch-together.md).

La stanza scade dopo 24 ore; l'app non conserva le sue chiavi dopo la chiusura.
Se l'host scompare, gli ospiti attendono e tentano di riconnettersi: non è previsto
il passaggio automatico del ruolo. La sincronizzazione non è garantita al singolo
fotogramma. Tutti devono usare una versione con protocollo compatibile.

## Cast e telecomando

Google Cast e UPnP/DLNA permettono di scegliere un ricevitore sulla stessa rete
locale. Il telefono controlla la riproduzione e può continuare a navigare nell'app.

| Operazione | Disponibilità |
| --- | --- |
| Play, pausa, posizione e volume | Secondo i controlli del ricevitore. |
| Episodio precedente/successivo | Con la coda del titolo selezionato. |
| Cambio del video dalla libreria o Home | Sostituisce la selezione remota conservando la sessione Cast. |
| Minicontroller, telecomando e notifica | Disponibili mentre si usa l'app; il servizio mantiene la sessione. |
| Continua sul telefono | Ferma il video remoto e riapre l'episodio alla posizione disponibile. |
| Luminosità del filmato | Solo DLNA con supporto verificato di lettura/scrittura; non con il ricevitore Google predefinito. |
| Sottotitoli | WebVTT esterni su Google Cast; disponibilità e formati DLNA dipendono dal ricevitore. |

Il relay locale rende raggiungibili file supportati e stream HLS/HTTP mantenendo
sul telefono gli header e i cookie della fonte. Il telefono deve restare
collegato alla rete e il servizio deve poter funzionare.

Non ci sono transcodifica, mirroring, shader remoti o supporto universale ai codec.
DASH e HLS con sostituzione di variabili non sono accettati da questo percorso Cast.
Non è incluso un ricevitore Fire TV. Reti ospiti o isolamento dei dispositivi
possono impedire scoperta e riproduzione.

## Lettore manga e file locali

Il lettore carica in parallelo con un budget condiviso fra capitoli e dà precedenza
alle pagine visibili. **Precaricamento solo su Wi-Fi** e **Navigatore verticale**
sono scelte facoltative, inizialmente disattivate. I capitoli scaricati o locali
restano disponibili anche senza Wi-Fi.

I capitoli locali leggono da ComicInfo anche numero, titolo, traduttore e una data
completa valida, mantenendo il riferimento del file quando manca. Le personalizzazioni
di chapters.json conservano la precedenza.

In **Impostazioni → Tracking**, AniList offre un aggiornamento manuale dei dati
dell'account e una scala di voto locale facoltativa. Il formato predefinito segue
l'account; i voti già salvati non vengono riscritti. La ricerca manuale nei tracker
compatibili accetta anche identificativi con prefisso `id:`.

Dalla libreria o dalla scheda di un manga puoi aprire il lettore e regolare
la presentazione delle pagine indipendentemente dallo stile della Home.

- [Due pagine affiancate](two-page-reading.md), anche in verticale, con coppie paginate
  o scorrimento continuo. Offset per capitolo e predefinito per manga, anteprima degli
  abbinamenti, panoramiche e pagine lunghe singole. Progressi e condivisione mantengono
  le pagine originali; i backup completi includono la configurazione.

- Lettura orizzontale in entrambe le direzioni, verticale, webtoon e continua.
- [Lettura guidata](guided-reading.md) facoltativa: riconoscimento offline delle
  vignette, focus animato, pagina intera ed editor delle geometrie. Attivazione
  ricordata per titolo, correzioni e punto guidato nei backup locali.
- Modalità e orientamento per titolo, pagina corrente, passaggi tra capitoli,
  mantenimento della posizione e schermo acceso durante la lettura.
- Zoom e punto di partenza, ritaglio bordi, separazione/inversione delle pagine
  doppie, rotazione per adattarle allo schermo e margini webtoon.
- Temi, luminosità, filtro colore, scala di grigi e colori invertiti.
- Aree di tocco, doppio tocco, pressione prolungata, tasti volume e transizioni.
- Salto dei capitoli letti, filtrati o duplicati; segnalibri, salvataggio e condivisione
  delle pagine e copertina personalizzata.
- Opzioni di flash al cambio pagina per gli schermi che ne beneficiano.
- Cartelle di immagini, ZIP/CBZ, RAR/CBR, 7Z/CB7, TAR/CBT e immagini degli EPUB,
  oltre ai video locali nei formati supportati dal player.

I filtri colore non sono colorazione automatica delle tavole. I file locali usano
le cartelle e i metadati gestiti dalla fonte locale dell'app.

## Librerie, download e aggiornamenti

| Area | Funzioni |
| --- | --- |
| Organizzazione | Categorie anime e manga, ricerca, filtri, ordinamenti, griglie/elenchi, selezione multipla e copertine personalizzate. |
| Episodi e capitoli | Ordine crescente/decrescente, filtri per letti/visti, scaricati e segnalibri, marcature e avanzamento. |
| Cronologia | Ripresa, consultazione e gestione della cronologia video e manga. |
| Aggiornamenti | Controlli manuali e programmati della libreria, regole di inclusione/esclusione e download delle novità. |
| Migrazione | Trasferimento di un titolo verso una fonte diversa attraverso il flusso esistente. |
| Download | Code esistenti con connessioni adattive, accelerazione HTTP/HLS compatibile, concorrenza, limite di velocità condiviso, solo Wi-Fi, download automatici e downloader esterno facoltativo. |
| Archiviazione | Directory scelta dall'utente, capitoli in CBZ, divisione delle immagini alte, pulizia dopo lettura/visione e regole per categorie e segnalibri. |
| Offline | File locali e scaricati; Solo scaricati limita le Home e la ripresa ai dati disponibili. |
| Estensioni | Repository, cataloghi, installazione, aggiornamenti, lingue, abilitazione e gestione della fiducia. |

La **Libreria** può riunire i titoli salvati o mostrare una singola raccolta.
I filtri rapidi distinguono i titoli da continuare e quelli con novità.
La ricerca locale, le categorie e i filtri delimitano gli elementi visibili.
Puoi rimuovere un filtro rapido senza cancellare la ricerca. Le azioni per
selezionare tutto e invertire la selezione rispettano gli elementi visibili.

In **Altro → Download** puoi controllare le code video e manga, riordinare gli
elementi in attesa, mettere in pausa e riprendere i trasferimenti. Se apri una
conferma di rimozione, i nuovi download aggiunti nel frattempo restano fuori
dalla selezione. Le nuove partenze rispettano le preferenze di concorrenza
e tengono conto dei trasferimenti già in corso.

I video HTTP compatibili vengono divisi in blocchi con hash verificati e un
validatore forte della risorsa. Le playlist HLS VOD compatibili vengono scaricate
in parallelo e assemblate senza ricodifica, conservando audio e sottotitoli.
Formati e opzioni non supportati conservano il percorso precedente. La ripresa
verifica i parziali prima di riutilizzarli; non si uniscono contenuti differenti.
Il recupero dei link video scaduti passa dall'estensione e i tentativi sono limitati.

Manga e video condividono un massimo di quattro trasferimenti per fonte e otto
complessivi. I download interni si sospendono durante la visione, anche in PiP e
nelle stanze, e riprendono all'uscita dal player. Una pausa manuale rimane tale.
La coda mostra fase, byte, velocità e tempo restante quando disponibili.
Il completamento avviene soltanto dopo il salvataggio verificato.

Le impostazioni di libreria comprendono categorie predefinite, visualizzazione
per categoria, aggiornamento dei metadati e delle stagioni, restrizioni dei lavori
programmati, azioni di scorrimento su episodi/capitoli e marcatura dei duplicati.

I controlli automatici degli aggiornamenti delle estensioni sono separati per anime
e manga, limitati nel tempo e deduplicati per versione. Il refresh manuale resta
disponibile. L'aggiornamento dell'app dipende dall'accessibilità del canale
configurato; l'installazione manuale dell'APK resta utilizzabile.

## Impostazioni e ricerca locale

In **Altro → Impostazioni** puoi cercare un comando per nome, percorso o
parole associate. I risultati indicano la sezione da aprire. La ricerca
**Solo testo** è disponibile da subito.

In **Altro → Impostazioni → Ricerca nelle impostazioni** puoi attivare la
ricerca per significato se l'app è in esecuzione in un processo a 64 bit.
**Scarica modello** richiede conferma per scaricare **EmbeddingGemma 2 Text 270M**
da Hugging Face. Il file è di circa 165 MB e il download può usare dati mobili.
L'app controlla dimensione e impronta SHA-256 prima di usare il modello.
Una barra mostra l'avanzamento durante la preparazione dell'indice sul dispositivo.

Quando la ricerca per testo non trova risultati e la richiesta contiene almeno
quattro lettere o cifre, il modello può suggerire fino a due **Impostazioni
correlate**. Confronta la frase con le sezioni e le descrizioni delle voci
selezionate. Le azioni per cancellare la cache o eliminare automaticamente i
download restano disponibili nella ricerca testuale. Il confronto avviene
sul telefono. Il modello non accede alla libreria o al profilo degli interessi.
Puoi scegliere
**Solo testo** conservando il modello oppure usare **Rimuovi modello** per
eliminare il file, l'indice locale e la cache di elaborazione.

## Licenze offline

Apri **Altro → Impostazioni → Info → Licenze open source**. La ricerca
nell'elenco filtra componenti inclusi e dipendenze per nome, identificativo,
versione o licenza. Apri una voce per consultare gli avvisi inclusi nell'app,
anche senza connessione. I collegamenti esterni si aprono su richiesta.

Nei testi lunghi **Cerca nel testo** evidenzia i risultati. Le frecce portano
alla prima occorrenza della sezione precedente o successiva che contiene la
parola. Il contatore si riferisce alle sezioni, ciascuna delle quali può
contenere più occorrenze. Puoi selezionare e copiare un passaggio. Vedi anche
i [crediti](credits.md) e le [licenze](licensing.md).

## Strumenti avanzati e risparmio dati

- Le estensioni che richiedono un'approvazione sono elencate in
  **Altro → Store → Le mie estensioni**. Controlla la provenienza prima di
  scegliere **Approva e abilita**. La [guida alle distribuzioni](extension-distributions.md)
  descrive le verifiche di provenienza e gli aggiornamenti manuali.
- Installatore delle estensioni configurabile, inclusa l'integrazione Shizuku
  quando disponibile.
- DNS-over-HTTPS selezionabile, user agent configurabile e ripristinabile,
  pulizia di cookie e dati WebView.
- Esportazione dei log di arresto, informazioni diagnostiche, registrazione
  dettagliata facoltativa e accesso alle impostazioni delle notifiche.
- Aggiornamento delle copertine, ricostruzione della cache dei download e strumenti
  di manutenzione dei database anime e manga.
- Risparmio dati delle immagini, disattivato di default, tramite i servizi
  configurabili presenti nell'app: qualità, formato, esclusione JPEG/GIF,
  applicazione ai download e opzioni specifiche del servizio.

Le estensioni eseguono codice nell'app. Il risparmio dati che usa un
servizio esterno invia a quel servizio le richieste necessarie per elaborare le immagini;
disponibilità e compatibilità dipendono dal servizio scelto.

## Tracker, backup e privacy

La [coda degli invii](tracking-outbox.md) rende visibili modifiche automatiche e
manuali in attesa, recupero dopo interruzioni, conferme degli account e conflitti.

Il [pannello di tracking](tracking-panel.md) unifica stati, progresso, voto e
opzioni personali per anime e manga. Funziona anche senza account; i servizi
collegati restano distinti e rispettano le proprie scale e capacità. Il salvataggio
automatico offre Annulla, coda durevole per le modifiche remote e gestione degli
errori. La distribuzione della community usa dati pubblici reali quando disponibili.

I servizi di tracking integrati sono **MyAnimeList, AniList, Kitsu, MangaUpdates,
Shikimori, Simkl e Bangumi**. Per i server personali sono presenti integrazioni con
**Komga, Kavita, Suwayomi e Jellyfin**. Disponibilità per anime/manga e operazioni
sincronizzabili dipendono dal servizio. L'accesso a un tracker è facoltativo.
All'inizio della visione o lettura, i tracker configurati vengono associati in
background quando l'identità del titolo è sufficientemente certa. Edizioni o
stagioni ambigue non vengono collegate in modo arbitrario: resta disponibile
la ricerca manuale. La cronologia non viene inviata a servizi senza accesso.

Puoi creare o programmare backup, scegliere i dati da includere, ripristinarli,
esportare gli elenchi della libreria e gestire spazio e cache. I backup automatici
sono verificati prima della rotazione e gli errori vengono mostrati.
In Esporta dati, **Backup completo** salva librerie anime e manga, progressi,
cronologia, categorie, impostazioni, preferenze delle fonti e APK delle estensioni
installate in un file `.nyabk`. I vecchi file `.tachibk` restano importabili.
Il backup completo può contenere credenziali e token ed è privo di cifratura.
Conservalo in un luogo privato. Su un altro dispositivo Android può essere
necessario autorizzare di nuovo l'accesso ai file, i servizi esterni e
l'installazione delle estensioni.

Il backup esclude le immagini di copertina, i video scaricati, le pagine
scaricate, le regole del profilo degli interessi, il modello di ricerca delle
impostazioni e il suo indice. Ripristinare preferiti e cronologia mantiene
lo stato dell’interruttore. Per i consigli contano solo le attività successive
all’ultima attivazione o all’ultimo azzeramento.

La modalità incognito limita la registrazione dell'attività e nasconde la ripresa
personale nelle Home. Sono disponibili blocco biometrico, blocco dopo inattività,
protezione delle schermate e occultamento del contenuto delle notifiche.
Le richieste alle fonti, comprese quelle per caricare le immagini, possono
rivelare il tuo indirizzo IP anche in incognito. Il profilo degli interessi
resta sul dispositivo. Vedi la [guida alla privacy](privacy.md).

## Verifiche e limiti

Le funzioni hanno verifiche mirate di logica, rendering Compose e build.
I test con relay reali sono facoltativi; le prove su telefoni e ricevitori sono
separate. Un render sul PC non dimostra fluidità o stabilità sul dispositivo.

Consulta le [guide tecniche](README.md) per protocollo delle stanze, vincoli Cast,
misure Anime4K, contratti delle estensioni e procedure di verifica.

## Condivisione dei contenuti

Il comando Condividi nelle schede genera un link che apre Nyanime. Lo stesso
pannello è disponibile selezionando un episodio o capitolo, da Altro nel player
e dal menu del lettore. Permette di scegliere scheda, inizio del contenuto,
minuto attuale o pagina attuale; la pressione prolungata su una pagina offre
anche il collegamento a quella pagina, distinto dal salvataggio dell’immagine.

Il destinatario deve avere la stessa estensione installata e abilitata.
L’app risolve il riferimento preciso del contenuto tramite i contratti generici
delle estensioni, senza indovinare un’alternativa. [Dettagli](content-sharing.md).

## Ricerca intelligente dei titoli

Apri **Cerca** per cercare un titolo o esplorare un genere. Le estensioni
compatibili possono fornire risultati per video, manga, romanzi e canali TV.
Puoi limitare l'ambito per categoria e per estensione. Le fonti che non
supportano i generi scelti vengono escluse. Tocca **Applica** per confermare
le modifiche ai filtri. Chiudendo il pannello senza conferma conservi la
selezione precedente.

I risultati appaiono man mano che arrivano. Puoi caricarne altri, riprovare
le sole fonti che non hanno risposto e tornare dai dettagli all'elenco.
Se hai disattivato la ricerca durante la digitazione, premi **Cerca** per
inviare la richiesta. L'opzione per ricordare l'ultima ricerca può conservare
il testo confermato, la categoria e i generi. La selezione delle estensioni
è temporanea. Le ricerche che coinvolgono fonti private restano escluse
dal ripristino.

La ricerca intelligente gestisce punteggiatura, parole unite, refusi e alias
disponibili. I suggerimenti dei cataloghi pubblici sono facoltativi. Per
verificare la disponibilità effettiva di un titolo consulta i risultati delle
estensioni. Puoi mantenere il testo originale e usare la ricerca esatta.

In incognito l'assistenza facoltativa è sospesa e la ricerca non viene
memorizzata. Le ricerche che avvii nelle estensioni raggiungono comunque le
fonti scelte. In **Solo scaricati** la ricerca online è disabilitata.
La ricerca interna alla **Libreria** usa i dati locali. Vedi le guide alla
[ricerca unificata](unified-search.md) e alla [ricerca intelligente](smart-title-search.md).

## Addon opzionali

In **Altro → Store → Addon** puoi installare modalità aggiuntive, autorizzarne
la firma e gestirne gli aggiornamenti. Gli addon forniscono logo e gesto di
apertura. Con un addon abilitato puoi tenere premuto il logo della Home. Con
più addon scegli quale aprire. Il codice delle modalità rimane nei loro APK.
