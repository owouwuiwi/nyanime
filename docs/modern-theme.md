# Tema, stile e disposizione della Home

In **Altro → Impostazioni → Aspetto** puoi cambiare tre preferenze
indipendenti. La [guida all'interfaccia](nyanime-ui.md) mostra come usarle.

| Preferenza | Valore iniziale | Cosa cambia |
| --- | --- | --- |
| Tema | Segui il sistema | Aspetto chiaro o scuro e variante dell'icona Android. L'opzione AMOLED si applica al tema scuro. |
| Liquid Glass | Disattivato, stile Flat | Estende i controlli traslucidi della Home Cinema al resto dell'app, compresa la barra inferiore. |
| Home classica | Disattivata, Home Cinema | Ripristina la disposizione precedente dei contenuti della Home. |

## Primo avvio e aggiornamenti

Alla prima installazione `InitialAppSetupGate` apre la [guida di benvenuto](welcome.md)
prima del navigatore principale. Al secondo passaggio, **Aspetto**, le schede
del tema applicano la scelta appena viene salvata. Il comando **Liquid Glass**
aggiorna la scelta nella schermata. Toccando **Continua**, `confirmVisualStyle`
salva lo stile e ne registra la conferma.

Alla fine della guida, `WelcomeSetup.complete` conferma anche il tema, il canale
di aggiornamento e l'introduzione agli addon. Registra il completamento della
guida per ultimo, così un'interruzione permette di riprendere la configurazione.

Su un'installazione già configurata l'app controlla separatamente le conferme
ancora mancanti.

- `InitialThemeChoiceGate` chiede il tema solo se manca la conferma iniziale.
  La scelta precede l'apertura del navigatore principale e la gestione degli
  intent di avvio.
- `MainStartupNotices` gestisce la scelta dello stile dopo gli eventuali avvisi
  di avvio. Se manca la conferma, `ChooseVisualStyleOnce` propone **Usa Flat**
  e **Usa Liquid Glass**. La scelta confermata rimane modificabile in **Aspetto**.

## Preferenze e salvataggio

`pref_theme_mode_key` conserva la modalità `LIGHT`, `DARK` o `SYSTEM`.
`ThemePreferenceKeys.INITIAL_CHOICE` è uno stato della singola installazione
escluso dai backup delle preferenze. `UiPreferences` mantiene separati
`nyanime_liquid_glass`, `nyanime_visual_style_confirmed` e
`nyanime_classic_home_layout`.

`ThemeController` serializza i cambi di tema e applica gli effetti Android
dopo il salvataggio. `AndroidThemeSettingsRepository` scrive la modalità e
l'eventuale conferma iniziale nella stessa operazione su un thread di I/O.
Se la scrittura fallisce, ripristina i valori precedenti in memoria.

## Icona Android

`resolveDarkTheme` determina se usare il tema scuro a partire dalla modalità
scelta e dal tema di sistema. `LauncherIconController` seleziona
`LauncherClassicRed` per il tema scuro e `LauncherOrange` per quello chiaro.
L'alias precedente `LauncherRed` resta nel manifest per compatibilità e viene
disattivato quando l'app applica l'icona selezionata.

I tre alias aprono `LauncherActivity`, che inoltra l'avvio a `MainActivity`
o alla schermata di migrazione quando prevista. Da Android 13 il cambio degli
alias è atomico. Sulle versioni precedenti l'app abilita prima l'alias scelto
e poi disabilita gli altri. Il launcher può conservare temporaneamente
l'icona nella cache. Le icone a tema seguono la colorazione di Android.
