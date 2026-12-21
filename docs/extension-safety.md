# Controllare le estensioni con VirusTotal

Il controllo è **facoltativo e disattivato all’inizio**. Puoi usare lo Store,
installare un’estensione, importare un APK e aggiornare le fonti senza una
chiave. Nessuna di queste operazioni invia automaticamente file o impronte
a VirusTotal.

## Attivare i controlli manuali

1. Apri **Altro → Impostazioni → Sicurezza e privacy → Controllo estensioni con VirusTotal**.
2. Leggi quali dati vengono condivisi. Se vuoi procedere, usa un account
   personale della comunità di VirusTotal. [Come ottenere la chiave](https://docs.virustotal.com/docs/please-give-me-an-api-key).
3. Tocca **Configura VirusTotal**, incolla la tua chiave API e scegli
   **Attiva i controlli**. Il salvataggio controlla il formato. Il servizio
   verifica le autorizzazioni alla prima richiesta.

Conserva la chiave in privato. Nyanime la cifra tramite Android Keystore
e la esclude dai backup. Alcune estensioni autorizzate eseguono codice
nel processo dell’app. La cifratura protegge il file a riposo e non isola
la chiave da codice che dispone già dei permessi dell’app. Configurala
solo se ti fidi delle estensioni attive.

L’[API pubblica](https://docs.virustotal.com/reference/public-vs-premium-api)
consente fino a quattro richieste al minuto e 500 al giorno. VirusTotal
ne vieta l’uso in prodotti o servizi commerciali e nei flussi aziendali
che non contribuiscono con nuovi file. Le richieste fatte con la stessa
chiave in altri programmi possono esaurire la quota.

## Cercare il rapporto di un APK

1. In **Altro → Store** apri i dettagli dell’estensione. Scegli la copia
   installata o l’APK disponibile nello Store. Se hai un file locale, apri
   l’anteprima di importazione e tocca **Controlla APK con VirusTotal**.
2. Nyanime prepara una copia temporanea e verifica identità e versione.
   Per controllare una versione disponibile nello Store, l’app la scarica
   dal catalogo selezionato. Le copie Android distribuite in più APK,
   i formati precedenti e le origini non verificabili possono essere esclusi.
3. Controlla il nome, la dimensione e l’impronta SHA-256. Puoi ancora chiudere
   la finestra senza contattare VirusTotal. Con **Cerca impronta** invii
   l’impronta del pacchetto con la tua chiave. Il file rimane sul dispositivo.

**Evita entrambi i controlli per i file privati.** VirusTotal dichiara
che anche gli indicatori cercati tramite API entrano nell’archivio della
comunità. Considera quindi pubblica l’impronta che invii per la ricerca.
Consulta le [regole di condivisione di VirusTotal](https://docs.virustotal.com/reference/files-scan).

## Se manca un rapporto

Un file sconosciuto ha un rischio ancora da valutare. Per un APK fino a
32 MB puoi scegliere **Valuta invio APK**. Per proseguire conferma di avere
il diritto di condividere il file e che non contiene dati riservati o personali.
Tocca **Invia APK per l’analisi** per condividere il file completo.
VirusTotal può conservarlo e condividerlo con terzi. Chiudere la finestra
non ritira un invio.

Tocca **Aggiorna stato** quando vuoi controllare l’esito. Ogni richiesta
di stato usa l’identificativo dell’analisi e consuma una richiesta della quota.
Se chiudi il controllo, puoi cercare di nuovo l’impronta in un secondo momento.
Se la connessione si interrompe durante l’invio, cerca prima il rapporto.
Il file potrebbe essere arrivato comunque.

## Interpretare i risultati

Controlla la data del rapporto e il numero di motori che indicano un file
dannoso o sospetto. **Motori con esito** conta i motori che hanno dato una
risposta utilizzabile. Tra questi puoi vedere quanti hanno segnalato un
pericolo o un sospetto. **Motori senza esito** appare separatamente in
caso di errori, tempi scaduti o formati non supportati.
Un rapporto privo di segnalazioni non garantisce la sicurezza. Verifica anche
l’origine del pacchetto, il suo autore e le azioni richieste. Puoi leggere
il rapporto completo sul sito del servizio. L’esito non concede fiducia,
non installa il file e non cambia le [regole dello Store](extension-store.md).

## Eliminare la chiave

Torna alla pagina del controllo e tocca **Disattiva ed elimina la chiave**.
Il comando rimuove la chiave dal dispositivo. Per revocarla anche altrove,
gestisci la chiave dal tuo account VirusTotal. Le informazioni già trasmesse
rimangono soggette alle condizioni del servizio. Leggi anche la
[guida alla privacy di Nyanime](privacy.md).
