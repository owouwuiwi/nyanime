# Interessi e consigli nella Home

I consigli sono **disattivati per impostazione predefinita**. Per riceverli,
apri **Altro → Interessi e consigli** e tocca **Personalizza la Home**
o il suo interruttore.
Il calcolo parte da quel momento. Anche con i consigli spenti puoi riprendere
un episodio o un capitolo e consultare la cronologia.

Se hai aggiornato Nyanime, l’app mantiene il valore salvato dell’interruttore.
Alcune versioni precedenti salvavano solo le regole o la data dell’ultimo
azzeramento. Quando manca una scelta esplicita, il calcolo resta spento.
Per tornare a usare le regole salvate, attiva **Personalizza la Home**.

La Home Cinema può proporti una riga **Per te** con titoli delle fonti che stai
consultando. Tieni premuta una copertina della riga o tocca il motivo sotto il
titolo. Se più interessi hanno contribuito al consiglio, selezionali per
controllarne il peso e modificare la tua scelta. L'icona accanto a **Per te**
apre il riepilogo.

Puoi iniziare anche con la libreria vuota. Tieni premuta una locandina nelle
raccolte di una fonte e vai a **Modifica interessi**. Scegli un genere fornito
dalla scheda o la fonte stessa, poi **Suggerisci più spesso**. Aprire il
pannello non registra alcuna preferenza. Se la fonte manca, è privata o non
può essere usata per i consigli, i controlli non compaiono.

## Gestire le proposte

Apri **Altro → Interessi e consigli**. La stessa schermata è disponibile in
**Impostazioni → Aspetto → Interessi e consigli**. Puoi passare
da Video a Manga e vedere, per genere e fonte, quanti titoli hai salvato o seguito.
Uno stesso titolo può essere sia salvato sia seguito. La barra di intensità
confronta gli interessi dello stesso tipo. Quando le voci sono molte puoi
cercare un genere o il nome di una fonte. La ricerca conserva la scala delle barre.

| Comando | Effetto |
| --- | --- |
| Automatico | Usa le attività che possono ancora contribuire al calcolo. |
| Suggerisci più spesso | Aumenta il peso di quel genere o di quella fonte. |
| Suggerisci meno spesso | Riduce la priorità dei titoli corrispondenti. |
| Escludi dai consigli | Esclude da **Per te** anche un titolo che corrisponde ad altri gusti. Puoi ancora trovarlo nelle righe della fonte. |
| Dimentica questo interesse | Rimuove la tua scelta e ignora le attività precedenti per quel singolo interesse. Può ricomparire dopo una nuova attività pertinente. |
| Azzera gli interessi | Cancella le regole per Video e Manga e ignora le attività precedenti. Mantiene lo stato dell’interruttore, la libreria, la cronologia e i progressi. |

Se disattivi **Personalizza la Home**, il calcolo si ferma. Alla riattivazione
rimangono le scelte manuali e contano solo le nuove attività. In modalità
Incognito il profilo resta nascosto e i consigli sono sospesi. Un titolo che
scegli esplicitamente di salvare in libreria rimane un preferito anche quando
esci da Incognito.

## Come viene scelto un titolo

- Video e Manga hanno interessi separati. La Home usa i generi dichiarati nei
  metadati e gli identificatori locali delle fonti abilitate e visibili. Non
  prova a riconoscere una fonte dal nome o a indovinare il genere dal titolo.
- Per i manga, se hai scelto le lingue delle fonti, anche i suggerimenti
  rispettano la selezione. Se la svuoti, le fonti esterne restano escluse
  anche attivando **Mostra manga in altre lingue**.
- Contano i preferiti e le attività registrate nella libreria. Per un video
  conta la posizione raggiunta, almeno 90 secondi oppure 30 secondi e almeno
  il 20% dell'episodio. Per un capitolo si considera il tempo cumulativo di
  lettura. Servono 20 secondi e almeno tre pagine raggiunte o la lettura
  completata. Un'opera contribuisce una sola volta, anche con molti
  episodi o capitoli. Le copie della stessa edizione già presenti nel
  database contano come un titolo solo. Due titoli omonimi di fonti
  diverse rimangono distinti.
- Il calcolo usa fino a 240 opere recenti per tipo. Il peso di una lettura o
  visione si dimezza dopo 35 giorni, quello di un preferito dopo 120. Un
  completamento pesa più di una ripresa. Per suggerire in base alla sola
  fonte servono almeno due opere o una tua preferenza esplicita.
- La riga seleziona fino a 12 proposte tra i primi 360 candidati già caricati.
  Se la stessa edizione compare in più sezioni, basta una copia già salvata
  o esclusa per scartarla. Il punteggio favorisce i gusti più forti e limita
  le ripetizioni. A parità di interesse rimane l'ordine della fonte.
  Le classifiche, le date e i nomi
  delle categorie restano quelli forniti dalle estensioni.
- Se mancano dati utili la riga non compare. Le fonti private, le fonti per
  adulti dichiarate come tali e le etichette sensibili riconosciute vengono
  escluse. Una fonte che omette o sbaglia i metadati può limitare la precisione
  di questi filtri.

## Cosa resta sul telefono

Quando attivi la personalizzazione, i pesi vengono ricalcolati sul dispositivo
usando le scelte manuali e le attività successive all’attivazione. Un file privato
escluso dai backup conserva solo lo stato della funzione, le regole e i limiti
temporali per ignorare i dati precedenti. Non contiene copie di titoli, URL,
ricerche o cronologia. Per dimenticare un singolo genere o fonte viene mantenuta
una regola con il suo identificatore e la data. Un azzeramento completo
rimuove anche queste regole.

Il profilo non viene trasmesso a estensioni, servizi di IA, account o tracker.
Il caricamento delle normali copertine e l'apertura dei titoli possono comunque
contattare le fonti. I backup possono contenere preferiti e cronologia.
Ripristinarli lascia invariato l’interruttore. Anche dopo un ripristino
contano solo le attività datate dopo l’ultima attivazione o l’ultimo azzeramento.
Vedi anche la [guida alla privacy](privacy.md).

## Ricerca nelle impostazioni

**Altro → Impostazioni → Ricerca nelle impostazioni** funziona subito per testo.
Sui dispositivi con processo a 64 bit puoi scegliere di scaricare
[EmbeddingGemma 2 Text 270M](https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/tree/9be6e8b90982095dc05c2bd162e4b954ee4dbac7)
per trovare impostazioni descrivendo quello che vuoi fare. Il download da
Hugging Face è di circa 165 MB e richiede conferma. In caso di timeout la
stessa operazione può riprendere dal punto in cui si è interrotta. Prima di
installare il modello, Nyanime verifica la dimensione e l’impronta SHA-256.

Quando la ricerca per testo non trova corrispondenze, il modello può proporre
fino a due voci correlate. La prima ricerca per significato prepara un indice
locale delle sezioni e delle voci con una descrizione dedicata. Una barra ne
mostra l’avanzamento. Puoi continuare a cercare per testo anche quando la
memoria disponibile è insufficiente per avviare il modello.
Il modello confronta la frase con il testo delle impostazioni sul telefono,
senza accedere al profilo dei gusti. Puoi tornare alla modalità testuale
o rimuovere il modello dalla stessa schermata.

## Per sviluppatori

Il percorso è diviso tra [segnali locali](../app/src/main/java/eu/kanade/tachiyomi/data/interests/LocalInterestSignals.kt),
[profilo](../app/src/main/java/eu/kanade/tachiyomi/data/interests/InterestProfile.kt)
e [ordinamento](../app/src/main/java/eu/kanade/tachiyomi/data/interests/HomeRecommender.kt).
Il filtro dei candidati riceve dati già disponibili nella Home. Il modulo non
costruisce query per le fonti. Vedi [test del profilo](../app/src/test/java/eu/kanade/tachiyomi/data/interests)
e [test delle varianti](../app/src/test/java/eu/kanade/tachiyomi/ui/interests/HomeSuggestionVariantsTest.kt).
