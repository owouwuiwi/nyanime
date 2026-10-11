# Interfaccia Nyanime

Nella versione 0.90.0.0 puoi scegliere separatamente l'aspetto dell'app, lo
stile dei controlli e la disposizione della Home. La barra di navigazione
predefinita raccoglie **Home**, **Libreria**, **Cerca**, **Uscite** e **Altro**.

## Scegliere l'aspetto

Al secondo passo della [guida di benvenuto](welcome.md) scegli il tema e lo
stile. Il tema cambia subito. Tocca **Continua** per confermare lo stile.
Se aggiorni un'installazione in cui manca ancora questa scelta, una finestra
ti permette di confermare **Usa Flat** o **Usa Liquid Glass**.

Puoi cambiare le tre scelte da **Altro → Impostazioni → Aspetto**.

La Home Cinema usa una palette dedicata per ciascun tema. In modalità chiara
lo sfondo diventa luminoso, il vetro è grigio chiaro e i testi sono scuri.
In modalità scura trovi il vetro antracite e i testi chiari. L’indicatore
del titolo selezionato rimane rosso. Sulle copertine una sfumatura scurisce
la parte inferiore per rendere leggibili il titolo e le azioni.

L’ora e le icone di Android seguono la schermata aperta. Se appare un avviso in alto,
la barra di stato segue il colore dell’avviso fino alla sua chiusura.
In tema scuro, per esempio, le icone diventano scure sul rosso dell’avviso
della modalità Incognito e tornano chiare quando lo chiudi.

Quando espandi il mini player, le icone seguono lo sfondo del player.
Se lo riduci di nuovo, tornano ad adattarsi alla schermata sottostante.

Nel [lettore manga](reader-renewal.md) il colore delle icone segue lo sfondo
di lettura. Quando nascondi le barre per leggere a schermo intero, la pagina
occupa di nuovo tutto lo spazio disponibile.

| Controllo | Effetto |
| --- | --- |
| Tema | Segue il sistema oppure usa l'aspetto chiaro o scuro. AMOLED si applica al tema scuro. Il lettore conserva le proprie opzioni per lo sfondo. |
| Liquid Glass | Il comando è spento sulle nuove installazioni. Con Flat la barra di navigazione ha lo stile classico. Attivandolo estendi i controlli traslucidi della Home Cinema al resto dell'app, compresa la barra inferiore. |
| Home classica | Ripristina la disposizione precedente dei contenuti della Home. Puoi usarla con entrambi gli stili, senza modificare la libreria e i progressi. |

La Home Cinema è la disposizione iniziale. Mantiene alcuni controlli traslucidi
anche quando scegli Flat. L'opzione **Mostra sempre l'animazione di avvio**
è disattivata all'inizio. L'animazione si ferma dopo 19 visualizzazioni su
quell'installazione. La riduzione del movimento ha la precedenza.

## Esplorare la Home

Apri **Altro → Store** per gestire le estensioni. Le fonti compatibili
dichiarano le categorie, i nomi, le sezioni, i filtri e le azioni disponibili.
Puoi trovare più fonti per la stessa categoria. Una classifica conserva le
posizioni dichiarate e un calendario conserva le date della fonte.

- Scorri i titoli in evidenza in orizzontale o apri l'anteprima e scorri
  in verticale a schermo intero. I comandi per aprire i dettagli, aggiungere alla libreria, riprodurre,
  riprendere o leggere dipendono dal titolo e dai dati disponibili.
- Tocca una copertina per aprire il titolo. Dove è disponibile la scheda
  informativa, tieni premuta la copertina per leggere i metadati e la descrizione.
  **Dettagli** apre la scheda completa.
- Le righe **Continua a guardare** e **Continua a leggere** usano i progressi
  locali. Per i manga una fonte compatibile può anche indicare il capitolo
  preciso da aprire. La **Libreria** resta accessibile senza una Home della fonte.
- In **Solo scaricati** la Home dà accesso ai contenuti sul dispositivo.
  In incognito la ripresa personale e i consigli sono nascosti.

### Personalizzare i consigli

Quando ci sono proposte disponibili, la riga **Per te** mostra perché è
stato scelto un titolo. Puoi anche partire da una copertina idonea della Home
senza aspettare che compaia la riga. Tienila premuta, cerca **Modifica interessi**
e tocca un genere o una fonte. Per i manga contano anche le varianti idonee.
Scegli se vedere più o meno proposte simili o se escluderle dai consigli.
Le righe originali della fonte restano consultabili.

In **Altro → Interessi e consigli** trovi le scelte
per Video e Manga. Puoi cercare un interesse, dimenticarlo, azzerare le
preferenze o sospendere la personalizzazione. La [guida agli interessi](interests.md)
spiega quali attività contano, come opera l'incognito e cosa resta sul dispositivo.

## Ritrovare un titolo

| Sezione | Cosa puoi fare |
| --- | --- |
| Libreria | Vedi insieme i titoli salvati o passa a una singola raccolta. Cerca tra i titoli locali e usa i filtri rapidi per trovare cosa continuare o le novità. |
| Cerca | Scegli l'ambito e le estensioni, poi conferma i filtri con **Applica**. Puoi ritentare una fonte che ha dato errore e tornare dai dettagli senza perdere i risultati già caricati. |
| Uscite | Consulta il calendario e scegli il giorno da esaminare. Una data di uscita e la disponibilità effettiva nella fonte possono differire. |
| Altro | Accedi a Store, cronologia, aggiornamenti, interessi, download e impostazioni. Nella coda puoi distinguere i trasferimenti in corso e gli elementi in pausa. |

La ricerca nella **Libreria** usa i dati locali. Con **Cerca**, le ricerche
avviate nelle estensioni raggiungono le fonti scelte anche in incognito.
Per trovare un comando dell'app usa invece la ricerca in **Impostazioni**.
La [guida alle funzionalità](features.md) descrive anche l'opzione di ricerca
locale per significato e la consultazione delle licenze offline.

## Copertine e accesso alla rete

La Home può mostrare un segnaposto quando la fonte omette un'immagine.
Nelle sezioni video abilitate al recupero, per una copertina visibile mancante
o non più valida l'app può richiedere i dettagli alla stessa estensione.
Le richieste usano una cache limitata e si interrompono quando la schermata
si ferma. Il recupero manuale può ignorare un risultato scaduto.

La riga **Per te** e la scheda informativa usano i metadati disponibili senza
richiedere altri dettagli per completare una copertina. Caricare un'immagine
dal suo indirizzo o aprire il titolo può comunque contattare la fonte.
Il calcolo dei consigli avviene sul dispositivo, senza inviare il profilo alle
estensioni.

## Struttura della presentazione

- `:presentation-design` raccoglie palette Compose e XML, tipografia, superfici
  e componenti di navigazione.
- `:presentation-core` offre i componenti condivisi e `MainScaffold`.
  `:presentation-main` contiene, tra gli altri, i componenti dei risultati di
  ricerca. `:presentation-player` contiene la presentazione del player.
- In `:app`, `MainActivity` gestisce il ciclo di vita e passa gli intent a
  `MainIntentNavigator`. `MainNavigation` collega lo stato a `MainScaffold`.
  `HomeScreen` gestisce le destinazioni, il ritorno dalla ricerca e l'applicazione
  dello stile alla scheda attiva.

Quando sostituisci un componente, conserva il contratto di stato e azioni.
Per esempio, una voce di navigazione riceve icona, etichetta, selezione e
azione. La destinazione da aprire viene decisa da chi ospita la barra.
Vedi i [contratti delle Home video](extension-home-api.md) e
[delle Home manga](manga-home-api.md), i [crediti](credits.md) e le
[licenze](licensing.md).

## Verifica locale delle anteprime

Per aggiornare le immagini di riferimento Compose sul computer puoi usare
il comando seguente.

```sh
./gradlew :app:updateDebugScreenshotTest
```

La variabile facoltativa `NYANIME_PREVIEW_ARTWORK` può indicare una cartella
locale con immagini come `poster-0.jpg`, `poster-1.jpg`, `poster-2.jpg` e
`backdrop.jpg`. Le immagini sono destinate alle anteprime. Controlla anche il
layout con testo grande, schermo stretto e movimento ridotto. I test
`NyanimeThemeMigrationTest` coprono la conservazione delle preferenze di tema.
