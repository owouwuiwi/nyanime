# Backup con Beyond Code

## La prima copia

1. Se hai già un backup puoi ripristinarlo dalla guida, prima di creare la nuova copia.
2. Controlla cosa verrà salvato. La copia guidata include anche le impostazioni private e gli APK delle estensioni. Video e pagine scaricati restano sul dispositivo.
3. Scegli la destinazione. La cartella predefinita è `Download/Nyanime`. Puoi indicare un’altra posizione sicura.
4. Leggi l’avviso sulle password e sui token in chiaro. Se le copie automatiche sono attive, vedrai la frequenza e potrai disattivarle. Anche le copie automatiche contengono le impostazioni private.
5. Tocca **Confermo e salvo**. Il primo PNG raffigura sempre **L’albero della vita**. Attendi la verifica del file salvato prima di chiudere l’app.

La guida è obbligatoria una volta per installazione. Se il salvataggio fallisce, controlla spazio e permessi, quindi riprova. Il nuovo tentativo usa la codifica digitale e mantiene tutti i dati, inclusi gli APK delle estensioni. Conserva il PNG originale. Nyanime ricorda il passaggio raggiunto. Dopo una copia verificata la guida non ricompare durante i normali aggiornamenti. Cancellare i dati dell’app o reinstallarla avvia una nuova configurazione.

## Salvare e ripristinare

- Apri le impostazioni dei backup per creare un nuovo PNG, selezionare solo alcune parti della libreria o esportare il formato classico `.nyabk`. Le copie automatiche usano la cartella che hai configurato. La rotazione avviene dopo il controllo della nuova copia.
- Scegli **Gestisci e ripristina** per vedere le copie. Puoi selezionare anche un file esterno. Controlla il contenuto, le opzioni e la provenienza prima di confermare. Reinstalla solo estensioni di cui ti fidi.
- Puoi importare le immagini Beyond Code e i backup `.nyabk` e `.tachibk`. Un’installazione precedente alla 1.0 richiede il file classico.

## Conservare il PNG originale

Il file è autosufficiente. La codifica e la lettura funzionano offline. La dimensione dell’immagine varia con i dati compressi e la ridondanza. Invia il PNG come documento e conserva un’altra copia in un luogo affidabile.

Se la schermata indica che si può provare una foto, inquadra tutti i marcatori, mantieni il telefono fermo e avvicinati abbastanza da distinguere i dettagli. Puoi tentare il recupero da un JPEG o WebP. La riuscita dipende dalla nitidezza, dall’inquadratura e dalla quantità di dati. Se la copia è digitale, conserva il PNG esatto. Screenshot, ricompressione, ritaglio o conversione dei colori possono distruggere i dati.

**Il file non è cifrato.** Chi lo riceve può leggerlo. Le verifiche d’integrità rilevano errori e scritture incomplete. Non identificano l’autore. Vedi anche [Privacy](privacy.md).

## Implementazione

Il modulo `:core:beyond-code` integra il lettore e lo scrittore di [Beyond Code](https://github.com/noire342/beyond-code). Il laboratorio web resta separato. L’app usa le schermate Android native, un codec a strisce per le immagini digitali e un motore locale isolato per la compressione avanzata e la lettura ottica. Le copie di emergenza e le migrazioni interne conservano il formato classico. La dimensione massima effettiva dipende dalla memoria del dispositivo.
