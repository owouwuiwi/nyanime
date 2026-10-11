# Aggiornamenti e storico

## Installare l'aggiornamento consigliato

Apri **Altro → Info → Controlla aggiornamenti**. Per la **0.90.0.0** puoi
lasciare il canale **Consigliato**. Tieni installata la tua copia di Nyanime
per conservare dati e progressi.

| Versione di partenza | Percorso previsto |
| --- | --- |
| 0.89.0.0 ufficiale | La patch 0.90.0.0 aggiunge il tema chiaro alla Home Cinema e il controllo facoltativo delle estensioni. Conserva libreria e progressi. |
| 0.87.1.2 o 0.87.2.0 ufficiale | L'app sceglie le patch per la tua architettura. Se servono più file, li combina prima di chiedere ad Android di installare la versione finale. |
| 1.0.0.0 | Accetta prima la versione di transizione 1.0.1.0, poi riapri Nyanime e verifica gli aggiornamenti. Il codice Android continua a salire anche quando il nome torna a 0.x. |
| 1.0.1.0 oppure un'altra versione con la firma di produzione | Segui i passaggi proposti dall'app. Se la tua versione richiede un APK completo, scarica l'[installer consigliato](https://github.com/owouwuiwi/nyanime/releases/latest) e ripeti il controllo dopo l'installazione. |
| Vecchia app con un altro identificatore Android | Conserva la vecchia app e segui le [istruzioni di trasferimento](#se-android-mostra-due-app). |

Alla prima apertura, [Personalizza la Home](interests.md) resta spento se
il profilo precedente non conteneva una scelta esplicita. Le regole salvate
si riattivano quando lo accendi. Il [controllo con VirusTotal](extension-safety.md)
è separato e resta spento finché non lo configuri.

**Perché GitHub mostra due numeri?** Il collegamento all'installer rimane
sull'ultimo APK completo. Una versione più recente può essere disponibile
come patch nell'app. I file di differenza richiedono l'APK di partenza
corretto. Nyanime ricostruisce il nuovo APK e ne verifica l'integrità e la
firma prima di passarlo ad Android. Lascia spazio per la patch e per l'APK
ricostruito.

## Se Android mostra due app

Dalla 0.42.0.0 tutte le nuove versioni pubbliche usano il pacchetto di produzione
`it.owouwuiwi.nyanime`. Alcune copie precedenti sono app separate per Android.
Se hai ancora la vecchia app, crea un backup e conservalo prima di procedere.

1. Installa la versione ufficiale accanto alla vecchia e controlla gli aggiornamenti.
2. Se viene proposto **Trasferisci i miei dati**, conferma il trasferimento
   anche nella vecchia app. Puoi riaprire il comando da **Impostazioni → Dati e
   archiviazione** quando Nyanime rileva una vecchia installazione compatibile.
3. Se il trasferimento manca, usa **Backup e ripristino** per importare un
   backup compatibile. Lo stesso vale per una copia di sviluppo con suffisso
   `.dev`, che mantiene i suoi dati separati dall'app ufficiale.
4. Verifica libreria, progressi e download prima di rimuovere la vecchia app.
   Potresti dover accedere di nuovo ai servizi, autorizzare le cartelle o
   scaricare di nuovo i file privati. Consulta i [limiti del trasferimento](identity-transfer.md).

## Cosa mostra l'app

La schermata dell'aggiornamento mostra la versione installata, quella disponibile,
il riepilogo delle modifiche e una cronologia espandibile. Download, verifica e
installazione usano la procedura esistente e continuano se si esce dalla pagina.
La cronologia aggiuntiva viene richiesta separatamente al publisher della release:
non ritarda il download. Sono incluse le release Android successive alla versione
installata, fino alla versione scelta, rispettando il canale degli aggiornamenti.
Alias di compatibilità, bozze e release per altri dispositivi vengono esclusi.
Se il recupero non riesce, restano visibili le note già ricevute e il collegamento
alla cronologia pubblica; non viene presentata una cronologia parziale come completa.

## Formato delle note

`scripts/release_notes.py` pubblica soltanto le voci aggiunte dopo la release
precedente. La riclassificazione di una voce storica non la ripubblica nell'OTA.
Le note nuove contengono il marcatore `<!-- nyanime-changelog:1 -->`, titoli di
versione `###` e categorie `#### Novità`, `#### Correzioni`, `#### Prestazioni`,
`#### Interfaccia`, `#### Compatibilità`, `#### Sicurezza`, `#### Distribuzione`,
`#### Verifiche`, `#### Limitazioni`. Ogni gruppo ha intestazione, icona e colore;
le categorie aggiuntive compaiono soltanto quando contengono note.
Le categorie vengono dichiarate nel changelog
con titoli `###`; nessuna classificazione viene dedotta dalle parole delle frasi.

Anche per una pubblicazione manuale, generare `notes.md` con
`scripts/release_notes.py`: non copiare direttamente una sezione di `CHANGELOG.md`.
Il formato del file sorgente usa livelli di intestazione diversi da quello OTA.
Preparazione del pacchetto e pubblicazione verificano marcatore, versioni e
categorie prima di accettare le note; un testo non strutturato viene rifiutato.
Una correzione alle sole note di una release già pubblicata non richiede un nuovo
APK: mantenere firma, versione, canale e file invariati, poi verificare il corpo
pubblicato e la suddivisione nella pagina aggiornamenti.

L'app conserva Markdown, liste annidate, paragrafi e codice. I conteggi comprendono
soltanto le voci della lista principale. “Mostra tutte” accorcia soltanto liste
separabili, conservando ogni voce completa. I vecchi corpi delle release privi del
marcatore conservano il testo originale sotto «Note originali», senza classificazioni
inferite. Anche una categoria sconosciuta è conservata con questa intestazione,
senza diventare una voce della categoria precedente. Lo storico incluso nell’APK
è revisionato esplicitamente: nessuna nota documentata rimane senza categoria.

## Consultazione offline

Impostazioni → Info → Cronologia aggiornamenti apre il changelog revisionato incluso
nell'APK, con lo stesso stile della pagina OTA. Dal primo avvio dopo un aggiornamento,
le note della versione installata sono già visibili nell’app, anche offline.
Il file è generato da `CHANGELOG.md` durante la build: non esistono due copie da
mantenere. Lo storico documenta anche revisioni che non sono state distribuite;
il relativo avviso distingue questo archivio dalle release pubblicate su GitHub.

La pagina rispetta temi e animazioni ridotte, dispone versioni e riepiloghi anche
con testi grandi e mantiene le espansioni durante la rotazione e il ritorno da una
schermata. Lo storico non modifica dati, preferenze o impostazioni delle estensioni.
