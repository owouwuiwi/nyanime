# Privacy di Nyanime

Nyanime è un'app Android che gestisce localmente librerie, progressi di visione e lettura, preferenze e download. Non richiede un account Nyanime e non include profili social. Puoi esportare e ripristinare i tuoi dati tramite backup su file.

## Dati sul dispositivo

Il pannello di tracking permette di conservare stati, voti, note, tag, ripetizioni
e progresso anche senza account. Questi dati personali sono locali e possono
essere inclusi nel backup selezionando libreria e tracking. Le modifiche destinate
a un tracker collegato sono conservate sul dispositivo finché non vengono
sincronizzate con quel servizio. Il collegamento di un account non trasferisce
automaticamente le note o il record locale.

La libreria, la cronologia, i punti di ripresa, le impostazioni, i file scaricati e i dati delle estensioni restano nell'archivio dell'app sul dispositivo. Puoi creare backup manuali o programmare copie automatiche.

I [backup Beyond Code](beyond-code.md) sono immagini PNG che contengono i dati nei pixel. **Il PNG e il file classico `.nyabk` non sono cifrati**. Chi riceve una copia può leggerne il contenuto. Il primo backup e le copie complete includono le impostazioni private e possono contenere credenziali e token. Per escluderle nelle copie successive, personalizza il backup. La libreria e la cronologia restano dati personali.

Il primo avvio richiede un backup verificato. Il percorso predefinito delle copie manuali è `Download/Nyanime`. Altre app con accesso alla cartella, incluse app di galleria o sincronizzazione, potrebbero vedere o copiare le immagini. Controlla le loro impostazioni. La codifica e la lettura avvengono sul dispositivo, senza invii a un server. Se scegli tu una cartella, valgono le regole del gestore che hai selezionato.

I video e le pagine scaricati restano nella posizione di download. Disinstallare l'app o cancellarne i dati può eliminare le informazioni nella memoria dell'app. I file esportati separatamente seguono le regole della posizione in cui li salvi.

## Connessioni facoltative

Nyanime contatta servizi esterni quando usi le relative funzioni: cataloghi e tracker configurati, fonti delle estensioni installate, immagini e contenuti multimediali, ricevitore Cast o TV companion e GitHub per controllare gli aggiornamenti. Tali servizi possono vedere i dati tecnici della richiesta, incluso l'indirizzo IP, secondo le proprie informative. Le estensioni sono componenti separati e possono avere cookie e comportamenti propri.

Le stanze Guarda/Leggi insieme usano relay Nostr. Un codice o invito consente ai partecipanti di coordinare la sessione; gli eventi necessari alla stanza passano attraverso i relay scelti. Non condividere il codice con persone che non vuoi far entrare nella stanza. Le stanze non pubblicano automaticamente la cronologia della libreria.

La chat delle stanze è cifrata anche fra i singoli destinatari ammessi: conserva
al massimo 200 messaggi in memoria, esclusi dai backup e rimossi quando esci.
Non viene pubblicata una cronologia sociale. I relay possono osservare indirizzi
IP, identificatori temporanei, orari e dimensioni degli eventi, senza leggerne il
contenuto. L’espulsione impedisce di leggere i nuovi messaggi fra i partecipanti
rimasti, senza poter cancellare copie già ricevute o avvisare immediatamente un
dispositivo offline.

La voce è facoltativa, usa WebRTC e si collega soltanto dopo «Entra in voce».
Il microfono parte spento e il permesso viene richiesto solo quando lo attivi.
I partecipanti vocali e i servizi STUN gratuiti possono conoscere il tuo indirizzo
IP. La voce è trasportata cifrata direttamente fra i dispositivi, senza registrazione,
videocamera o condivisione dello schermo. In background resta la notifica Android
con i comandi per silenziare o uscire. Alcune reti impediscono il collegamento
diretto; in quel caso la voce non è disponibile, mentre chat e coordinamento
possono continuare. Ogni partecipante carica autonomamente il proprio video.
Ulteriori dettagli sono nella [guida alle stanze](watch-together.md).

L'approfondimento facoltativo delle schede contatta AniList, TVmaze e Wikidata
soltanto dopo l'attivazione. I cataloghi ricevono titoli e identificatori pubblici,
senza URL delle fonti, cookie, credenziali o progressi personali. Le informazioni
pubbliche consultate possono essere conservate in una cache locale ricostruibile;
in incognito non si registrano nuovi dati o associazioni persistenti. Il consenso
e le associazioni manuali sono inclusi nei backup delle impostazioni.

La distribuzione pubblica dei voti nel pannello di tracking riusa il consenso alle
informazioni sulle opere: AniList riceve un ID di catalogo verificato, senza
progresso, note o riferimenti alle fonti. Mancando consenso o dati verificati,
il voto personale resta disponibile senza statistiche inventate.

## Dati non sincronizzati

Le estensioni Notizie abilitate contattano i rispettivi editori. Preferenze,
lettura e collegamenti personali restano sul dispositivo. Per riconoscere
adattamenti e seguiti, la sezione Notizie può interrogare AniList usando soltanto
ID di catalogo, senza progressi, credenziali o cronologia. Il controllo periodico
degli articoli parte solo se si attivano gli avvisi.

Il precedente sistema di profili pubblici, amicizie, chat social e sincronizzazione personale su Nostr è stato rimosso. L’app elimina gli eventuali archivi, bozze e chiavi locali appartenenti soltanto a quelle funzioni. Download e copie Ultra restano locali.

## Attenzione alla visione facoltativa

La fotocamera frontale viene usata soltanto quando la funzione è abilitata e il
contesto di riproduzione lo consente. Le immagini sono analizzate localmente e
rilasciate, senza registrazione, invio remoto, riconoscimento dell’identità o
salvataggio di misure del volto. Fotocamera e modello non si avviano con la funzione
spenta. Le statistiche upstream di MediaPipe sono sostituite con una funzione locale.

«Solo rilevamento» può conservare intervalli temporali stimati sul video, senza
pause automatiche. Questi dati sono locali, cancellabili separatamente e inclusi
nel backup delle impostazioni; in incognito non vengono persistiti. La modalità
pausa automatica non raccoglie gli intervalli. Si tratta di stime sperimentali,
non di una misura certa dell’attenzione. [Controlli e limiti](viewing-attention.md).

## Compatibilità Syncplay

Il server scelto dall’utente riceve nickname, stanza, nome/durata del video e
stato condiviso. Non riceve URL, cookie o credenziali della fonte. La sessione
richiede consenso; TLS è la scelta iniziale e non viene degradato automaticamente.
Un server Syncplay non offre la riservatezza delle stanze cifrate Nyanime.
[Dettagli](syncplay-compatibility.md).

## Controlli e contatti

Puoi disattivare funzioni facoltative nelle impostazioni, rimuovere download, cancellare dati dall'app o dal sistema Android e scollegare tracker esterni. Per domande o segnalazioni su questa distribuzione usa le [issue del repository Nyanime](https://github.com/owouwuiwi/nyanime/issues). Le librerie e i servizi di terzi hanno informative e licenze separate.

Questa pagina descrive il comportamento del codice Nyanime distribuito in questo repository; una build modificata o un'estensione di terzi può comportarsi diversamente.
