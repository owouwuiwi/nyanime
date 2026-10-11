# Licenza e copyright di Nyanime

Il codice originale di Nyanime è distribuito sotto **Apache License 2.0**.
Il testo vincolante è [LICENSE](../LICENSE); il [NOTICE](../NOTICE) identifica
il lavoro originale e conserva le attribuzioni dei progetti da cui deriva.

```text
Copyright (c) 2026 owouwuiwi and Nyanime contributors.
```

Il copyright riguarda le contribuzioni originali di ciascun autore. Non
attribuisce a Nyanime la proprietà del codice ereditato, delle dipendenze,
delle copertine o dei dati di terzi.

## Codice ereditato e componenti inclusi

AnimeNY, Animetail, AniYomi, Mihon e Tachiyomi mantengono i propri autori,
copyright e avvisi.
I [crediti](credits.md), le intestazioni dei file e la cronologia dei progetti
conservano la provenienza del codice. Le modifiche Nyanime devono essere
riconoscibili senza cancellare gli avvisi originali.

Metro, AndroidX Navigation 3 e AndroidX SQLite sono componenti Apache-2.0.
Il [driver AndroidX per SQLDelight 0.2.2](https://github.com/eygraber/sqldelight-androidx-driver/blob/0.2.2/LICENSE) usa la licenza MIT.
SQLite è [di pubblico dominio](https://sqlite.org/copyright.html). L'inventario e i testi
delle licenze sono consultabili offline nell'app.

L'APK ufficiale è distribuito come opera combinata sotto
[GPL-3.0-only](../app/src/main/assets/licenses/GPL-3.0.txt), anche per
l'integrazione del sottosistema grafico di FLOW. Le condizioni Apache 2.0
restano disponibili per i contributi originali pubblicati separatamente.
Le singole parti conservano anche le proprie licenze e attribuzioni. Per le
librerie LGPL incluse, consulta le [istruzioni di ricompilazione e sostituzione](../tools/native/README.md#rebuild-and-replace-the-image-decoder).

## Materiali da accompagnare a ogni release

Il codice corrente è consultabile in [owouwuiwi/nyanime](https://github.com/owouwuiwi/nyanime).
Le [release](https://github.com/owouwuiwi/nyanime/releases) forniscono l'archivio
`Nyanime-Source-<versione>.zip`; il relativo SHA-256 e la revisione originale
sono registrati in `releases/<versione>.json`. L'archivio contiene i sorgenti
dell'app, i contratti generici, le licenze e le patch. Credenziali, chiavi di
produzione e file locali di build non sono necessari per compilare una propria
versione e non vengono pubblicati.

Le [istruzioni di compilazione](../CONTRIBUTING.md) descrivono la build Android.
Il [player nativo](../tools/native/README.md) dispone di un archivio completo
con le revisioni delle dipendenze, le patch e le configurazioni di tutte le ABI.
Dalla 0.42.0.2 ogni release include il manifesto nativo, che identifica gli
archivi `Nyanime-Native-<versione>-*.tar.gz` con URL pubblici e SHA-256.
Se i binari nativi non cambiano, il manifesto riutilizza gli archivi immutabili
già pubblicati: non è necessario duplicarli sotto ogni nuova versione dell'app.
Il player di base proviene dalla 0.42.0.2 e WebRTC dalla 0.47.0.2. Il
manifesto di ciascuna release indica le revisioni e gli archivi supplementari
da usare per ricostruire gli APK di quella versione, comprese eventuali
patch native successive. Per esempio, il manifesto della 0.84.1.4 punta
all'archivio supplementare della 0.82.0.0 e agli aggiornamenti di HLS, del
clock del player e di SQLite.
Il codice originale, i testi upstream e le istruzioni per creare una propria
build rimangono disponibili senza registrazione. I binari GPL sono distribuiti
con i sorgenti corrispondenti; i componenti permissivi precompilati conservano
le proprie identità e gli avvisi, senza inventare revisioni interne mancanti.

- Versione, revisione del codice e hash degli APK effettivamente distribuiti.
- Testo Apache 2.0, NOTICE Nyanime e avvisi originali pertinenti.
- Inventario delle dipendenze Java/Kotlin e dei componenti nativi, con le
  versioni e le licenze verificate.
- Testi integrali delle licenze richieste, consultabili anche nell'app.
- Sorgenti corrispondenti dei componenti copyleft, con revisioni, patch e
  script necessari per la build; un semplice collegamento al ramo principale
  di un progetto non dimostra la corrispondenza con il binario incluso.
- Istruzioni per ottenere gratuitamente questi materiali dalla stessa
  pagina che offre gli APK e per compilare una versione modificata con una
  propria chiave. Le chiavi private di produzione non vengono distribuite.

Ogni nuovo componente, asset copiato o aggiornamento di una dipendenza richiede
una verifica della provenienza e della licenza. Un campo mancante non equivale
a una licenza permissiva. La schermata delle licenze e un rapporto automatico
non sostituiscono la verifica dei sorgenti corrispondenti.

## Inventario e testi consultabili offline

Gli [avvisi integrativi della 0.84.1.4](third-party-notices/) raccolgono
i testi originali di alcune dipendenze e degli asset del player per quella
versione distribuita.

In **Altro → Info → Licenze open source** sono disponibili l'inventario
Java/Kotlin e i testi dei componenti inclusi direttamente: player, shader,
audio, riconoscimento dei pannelli, download e voce nelle stanze.
La consultazione dei testi non richiede una connessione.

L'elenco usa gli stessi registri controllati dalla verifica automatica:

- `app/src/main/assets/licenses/catalog.json`: componenti e avvisi dell'app,
  con eventuale copyright o NOTICE separato.
- `app/src/main/assets/licenses/native/catalog.json`: componenti nativi.
- `app/config/libraries` e `app/config/licenses`: integrazioni dei metadati Maven.
  La [guida alla manutenzione](../app/config/README.md) spiega come conservare
  gli identificatori e la provenienza dei testi.

I testi Apache e NOTICE del progetto sono copiati dai file canonici alla build.
L'inventario generato è letto attraverso l'ID Android della risorsa, così la
rinomina o l'ottimizzazione delle risorse non dipende da una ricerca per nome.
Un avviso presente in una schermata separata non giustifica una voce senza
licenza nell'inventario delle dipendenze: entrambi devono essere completi.

Prima della consegna, controllare gli **APK effettivi**, non soltanto il JSON
generato dalla build:

```sh
python3 -m unittest scripts.tests.test_license_catalog
python3 scripts/verify_license_catalog.py \
  app/build/generated/aboutLibraries/preview/res/raw/aboutlibraries.json \
  --apk app/build/outputs/apk/preview/app-*-preview.apk
```

Il controllo rileva dichiarazioni o testi mancanti, avvisi vuoti o non leggibili,
percorsi non validi e inventari assenti o diversi negli APK, anche se la risorsa
è stata rinominata dall'ottimizzatore. Verifica inoltre che ogni testo distinto
in `assets/licenses/` sia raggiungibile dai registri dell'app. Due copie
identiche dello stesso testo possono condividere una voce. La voce Android NDK
comprende sia `NOTICE` sia `NOTICE.toolchain`.

La CI esegue la verifica per tutte le varianti ABI. I controlli dei sorgenti e
degli hash nativi rimangono separati. La completezza dei metadati da sola non
certifica licenze, marchi, dati o condizioni API.

## Ricerca nelle impostazioni

L'APK usa il runtime [LiteRT-LM 0.19.1](https://github.com/google-ai-edge/LiteRT-LM/tree/7a03724cece417f1724c923b3d527b4319730841).
I file [LICENSE](../app/src/main/assets/licenses/native/litert-lm-LICENSE.txt) e
[THIRD_PARTY_NOTICE](../app/src/main/assets/licenses/native/litert-lm-NOTICE.txt)
sono copiati integralmente dall'AAR. Comprendono la licenza Apache 2.0 e gli
avvisi dei componenti inclusi. Le due librerie JNI a 64 bit, le classi di
collegamento e l'archivio di sorgenti sono identificati nel
[manifesto di distribuzione](../tools/native/distribution.json).
La [guida nativa](../tools/native/README.md) distingue il codice pubblico del
tag dal binario precompilato di Google Maven.

I pesi di [EmbeddingGemma 2 Text 270M](https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/tree/9be6e8b90982095dc05c2bd162e4b954ee4dbac7)
sono offerti separatamente secondo la [licenza Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0).
Il [riferimento del modello](https://gemma.ai/models/embeddinggemma/model-card-v2/)
descrive la famiglia e i suoi limiti. Nyanime scarica su richiesta la variante
LiteRT-LM di 164 626 432 byte e verifica il digest SHA-256
`2d079ee2f6f066b1f368e8d7c819f55214eaef1d0513b312321901f30ab286fb`.
L'APK e le patch OTA non contengono i pesi. I consigli della Home usano
[regole locali](interests.md) indipendenti dal modello.

## Controllo delle estensioni

VirusTotal è un servizio esterno facoltativo. L’integrazione usa richieste
HTTPS tramite il client già incluso nell’app. L’APK non distribuisce chiavi,
motori antivirus o SDK di VirusTotal. Le condizioni del servizio si applicano
alle richieste fatte con la propria chiave. L’[API pubblica](https://docs.virustotal.com/reference/public-vs-premium-api)
esclude prodotti o servizi commerciali e limita anche l’uso nei flussi aziendali.
Chi ridistribuisce l’app deve verificare che l’uso previsto sia consentito.
La [guida ai controlli](extension-safety.md) spiega quali dati vengono condivisi.

## Marchio, immagini e contenuti

Nyanime non promuove né incoraggia la pirateria in alcuna forma. Adotta il modello
**bring your own content**; la posizione del progetto e le condizioni d'uso dei
contenuti sono spiegate in [Uso responsabile](responsible-use.md).

Il nome Nyanime distingue questo progetto dai progetti upstream. Apache 2.0
non concede automaticamente diritti sui nomi e sui marchi, salvo gli usi
previsti dal suo testo. Questa pagina non afferma che il marchio sia registrato
e non aggiunge limitazioni alla licenza del codice.

Le immagini e i dati mostrati dall'app mantengono i diritti e le condizioni
dei rispettivi titolari. La licenza del codice non autorizza a ridistribuirli.
Estensioni e addon sono distribuzioni separate: devono includere i propri
avvisi e soddisfare le licenze dei componenti che incorporano.

## Riferimenti normativi

- [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
- [GNU GPL 3](https://www.gnu.org/licenses/gpl-3.0.html).
- [GNU LGPL 3](https://www.gnu.org/licenses/lgpl-3.0.html).
- [Licenze e condizioni di FFmpeg](https://ffmpeg.org/legal.html).

## English summary

Original Nyanime application contributions are licensed under the Apache
License, Version 2.0. Copyright (c) 2026 owouwuiwi and Nyanime contributors.
This notice covers each contributor's original work only; it does not transfer
ownership of inherited code, dependencies, third-party artwork or data.

The official APK is licensed as a combined work under GPL-3.0-only. The
original contributions remain available under Apache-2.0, and each component
retains its own license and attribution. NOTICE identifies the upstream
work. Each release identifies its corresponding source, patches and build
recipes. See the [native build guide](../tools/native/README.md) for
instructions on rebuilding components and replacing the LGPL image codecs.

## Integrazione ordinaria 0.49.0.0

Il modulo `presentation-player` contiene contributi originali Nyanime Apache-2.0
e un sottoinsieme grafico adattato da FLOW GPL-3.0-only. Il nome del modulo non
cambia la licenza dei singoli file: [provenienza e perimetro](player-presentation.md).
Le due attribuzioni e i relativi testi sono consultabili offline. I motori FLOW,
YouTube e MELD, i rispettivi client e submoduli non fanno parte di questa versione.

L’archivio della versione 0.49.0.0 comprendeva il codice modificato del renderer,
gli avvisi e i materiali di build corrispondenti. Il manifesto nativo di quella
release comprendeva anche i materiali originali CameraX/MediaPipe con hash.
I binari Google Maven sono dichiarati come precompilati: la versione pubblica dei
sorgenti associati non viene presentata come prova dell’ambiente interno del fornitore.
I componenti nativi GPL già presenti conservano i loro archivi corrispondenti.

Ogni pubblicazione deve verificare l’APK effettivo e consegnare i materiali elencati:
una compilazione riuscita o un inventario delle dipendenze non sono una certificazione
legale. Questa migrazione non rende l’app closed source e non concede diritti sui
contenuti, marchi, dati o servizi consultati dall’utente.
