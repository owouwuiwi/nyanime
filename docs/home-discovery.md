# Cinema Home on Android

Video and manga share a Compose presentation. Extension manifests determine
category labels, available feeds, filters, dates, rankings, chapter shortcuts,
source alternatives and pagination. Discovery groups these entries by declared
identities and keeps a separate local layer for history, updates and suggestions.
See [source contracts](extension-home-api.md) and [local interests](interests.md).

## System bar contrast

Cinema follows the app’s light or dark mode with its own neutral glass,
background and text colors. Artwork keeps a dark scrim behind captions,
while the page indicators and ranking outlines use the page foreground.
The visible Cinema tab supplies its current surface to the navigation host.
The host resolves the status and navigation bars separately. A banner covers
the status bar, while a navigation scrim only affects the lower bar. When
a tab leaves the foreground, the host resumes using the current theme.
This keeps a warm launch and a cold launch consistent even when download
indexing ends after the first frame. For each bar, Nyanime compares the
[contrast ratios](https://www.w3.org/TR/WCAG22/#dfn-contrast-ratio) for black
and white icons using the background’s [relative luminance](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/Color).
See [the contrast calculation](../app/src/main/java/eu/kanade/tachiyomi/ui/base/activity/SystemIconContrast.kt),
[the navigation rules](../app/src/main/java/eu/kanade/tachiyomi/ui/main/MainSystemBars.kt)
and [their tests](../app/src/test/java/eu/kanade/tachiyomi/ui/main/MainSystemBarsTest.kt).

## Local rows after a restore

The Home observes committed history through SQLDelight. When the driver supplies
a transaction dispatcher, nested reads and writes return to its writer thread.
This keeps a batch of restored episodes or chapters together until commit.
[DatabaseTransactions](../data/src/main/java/tachiyomi/data/handlers/DatabaseTransactions.kt)
shares this behavior across the two libraries. The [restore tests](../app/src/test/java/eu/kanade/tachiyomi/data/backup/restore/BackupHistoryDatabaseTest.kt)
subscribe to history before the first entry arrives.

On manga pages, the current list of categories determines where to resume
reading and show chapter updates. This includes a category supplied by an
active layer. Hidden categories keep their declared identity. A manual language
selection takes precedence over automatic defaults, including an empty selection.

## Continuous header

The header stays in place. The active source may provide its own wordmark.
Categories share a horizontally scrollable row with an indicator for the active
choice. List content starts below the measured header and can scroll behind it.
The measured inset follows the current font size and available controls.

A single bounded Haze 1.6.10 backdrop area (Apache 2.0) affects the scrolling content;
labels, artwork branding and actions are drawn separately and remain sharp. The
10 dp maximum blur decreases progressively toward its lower edge, with a separate
opacity mask that stays opaque behind the category labels. A warm theme-aware tint
and a soft edge shifted 32 dp upward blend it into the content. The band ends only
12 dp below the measured controls, before the initial cover position. This spatial
gradient is active from the first frame, independent of scroll thresholds and
animation preferences. Android 13+ uses progressive radius; Android 12 uses uniform
GPU blur with the same soft edge. Versions without supported GPU blur retain a readable tint behind the
controls, without opting into experimental CPU/RenderScript blur.

The header filter uses a 0.8 input scale. The original covers keep
their full resolution. Shared poster navigation lifts the glass separately from
the category labels. The glass is already present on Home's first returning frame;
only the sharp controls fade in. On departure it fades out with the page. The
backdrop and tint receive that opacity explicitly because the blur draws its own
layer; hidden Home content must not filter the destination's toolbar or artwork.
This avoids an unfiltered gap during the return flight. Refresh indicators appear below the controls;
featured rotation and new-content acknowledgement exclude the obscured area.
News and TV retain their secondary fixed controls and existing navigation.

During a poster flight, the target artwork participates in the header backdrop
as one temporary area, using its animated placement. Home binds its current
backdrop when recreated on return; an old navigation route never substitutes
for the current Home capture. The poster's placeholder surface and detail shade
are part of its own layer. Shade opacity follows the same 360 ms bounds timing
in both directions, rather than disappearing while the image is still moving.
The shade and backdrop are transient navigation data and are released with the
route; they do not enter screen serialization or backups.

The navigator owns one movable primary-artwork slot per destination. Loading and
resolved details reuse that slot across their separate composition branches, so
the shared element, caption and enter transition are not recreated when local
data arrives during the flight. The subtitle reserves the same text metrics while
loading. This also applies when entering details from an extension catalogue;
there is no artificial delay or additional data request to hide the state change.

## Featured carousel

- Video Home combines the first previews of every undated featured section in
  the selected category and provider scope. Shared section IDs issue one
  request. A slow or failed section leaves the others usable. Retry asks only
  for failed or stale sections. Grouped tabs remain available on their shelves.
- The selected providers determine how many works appear. Three distinct
  featured works stay three, even after the rest of the Home loads. Cinema
  neither fills a quota from other shelves nor caps a larger selection.
  An empty or failed featured section cannot promote ordinary items.
  Only when the category declares no featured section at all can its first
  compatible poster shelf supply the preview.
- The first occurrence supplies the artwork and episode for its edition.
  Duplicates retain additional source choices and their own episode targets.
  A change of category or provider discards the previous projection.
- A large portrait card adapts to screen size, font scale and rotation. The title,
  metadata and actions overlay the artwork. An indicator tracks the selection.
  On Android 12 and newer with hardware acceleration, a small blurred layer
  behind the entire page uses the same resolved cover. It clears when the
  carousel leaves the viewport, keeping earlier shelves and playback controls
  unobscured. This effect generates no separate image request.
- Horizontal swipes cross both collection boundaries. A full-screen vertical
  browser shares the same selection and keeps the selected title on return.
  Preview uses the actual covers and metadata received from the feed.
- The primary action opens the work or resumes the matching episode. Resetting
  interests or excluding a genre leaves this exact resume point intact.
  A direct play action requires an episode target for the selected edition. The list
  action uses the ordinary library and category rules.
- Cycling pauses during gestures, page changes, source dialogs, full-screen
  browsing, navigation, loss of focus and background lifecycle. Reduced motion
  and touch exploration disable it. Manual navigation remains available.
- Content keys and selection recovery use stable identities. A source change
  never transfers a playback position to another edition.
- Navigation and category activity use tracked composition locals: only consumers
  of the changing state are invalidated, not every descendant of the screen.
- Images retain their previous painter during refresh/failure, with existing retry
  and source-resolution paths. Portrait transitions into detail screens are retained.
- One retained image follows the shared element bounds into the detail hero and back,
  rather than crossfading two differently cropped copies. The overlay clip uses those
  animated bounds, with corner radii driven by the same navigation transition. This
  avoids losing a parent clip or scaling rounded corners outside the visible crop.

## Personal sections

The Home can place a recent interruption before the featured work. A separate
**For you** row ranks eligible titles in the loaded feed. Its reason button
and long-press action open the same local interest controls. Other shelves
keep their declared order and support a long press for full metadata.

Continue watching uses a compact bookmark for a single show. In Cinema Home
two or more interruptions use wider landscape cards. Each card resumes the
corresponding episode. The menu opens details, hides the entry with Undo or
offers the optional unfinished-ending action. A known duration enables progress
and remaining time. Time filters keep the card width stable even if a single
result matches. Classic Home keeps the compact layout for all counts.

Continue reading retains its compact columns of up to three cards. Manga cards resume
the stored chapter; progress not present in the history contract is not invented.

Updates use compact cards with medium-specific borders. Their existing dismissal,
reading/playback and navigation handlers are unchanged. New-content acknowledgement
still targets the actual local section, including when the user reaches it by scrolling.

## Validation

Unit tests cover both circular boundaries, single-title collections, restored selection,
shared placeholder geometry and the lifetime of return artwork, shading and backdrop.
Native Compose preview definitions include narrow and large-text layouts, light/dark
themes and loading; those definitions are not physical-device proof.

The refinement was checked on an Android 16 phone at 360 dp width: repeated catalogue
openings with long titles, loading-to-resolved details, Home opening/return, header
overlap while scrolling and both themes. The 12 targeted poster/navigation/carousel
tests and scoped formatting check passed. Runtime checks found no AndroidRuntime
errors in that session. Older GPU/fallback paths still require their own devices.

On a physical device, verify swiping through both boundaries, idle rotation, refresh,
return from details, source selection, resume actions and the updates shortcut. Frame
measurements describe the tested device and session, not a guarantee for all hardware.

## Identità delle opere in evidenza

Il carosello mostra una sola opera per riferimento concreto fonte/URL, anche se
la lista contiene schede relative a episodi distinti. La lista di origine resta
intatta. Le copie della stessa variante si uniscono con ID di catalogo concordanti
oppure con lo stesso indirizzo assoluto dell'opera, ricavato dal normale contratto
URL della fonte installata. Restano tutte le alternative apribili, con gli indirizzi
concreti anche dopo un primo raggruppamento. Il contratto generico
del tracking può fornire gli stessi ID senza doverli duplicare nei metadata Home.
ID contraddittori impediscono l'associazione; non si interrogano cataloghi o
dettagli remoti per ordinare o deduplicare il carosello. Gli indirizzi relativi,
le pagine iniziali e gli URL con credenziali non diventano identità condivise;
domini e parametri differenti restano distinti. Il controllo si applica localmente
anche alle pagine in cache e i conflitti persistono dopo il riavvio.

I titoli completi differenti restano distinti anche se condividono un ID di catalogo:
il nome completo viene usato come vincolo di compatibilità, mai come prova di
identità. La normalizzazione gestisce solo Unicode, maiuscole e spazi: non elimina
qualifiche di lingua, edizione, stagione o numeri. Questa politica riguarda la Home;
i raggruppamenti per opera usati da altre funzioni conservano il comportamento precedente.
