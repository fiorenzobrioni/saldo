# CLAUDE.md

**Saldo** - app Android (Kotlin + Compose) di gestione spese personali, offline-first e privacy-first.

## Documenti di riferimento

- **VISION.md** (root): cosa è il prodotto e perché. Consultala prima di prendere decisioni di prodotto/UX.
- **PLANNING.md** (root): roadmap a fasi con checkbox e ADR (decisioni architetturali). È la fonte di verità sullo stato di avanzamento.
  - Quando completi un task, **spunta la checkbox** corrispondente.
  - Bug trovati → aggiungili in "Bug conosciuti" (spunta al fix, con riferimento al commit).
  - Idee/spunti emersi → "Note e appunti". Non implementarli senza chiedere.
  - Dal 1 dicembre 2026 il piano è diviso. **Si scrive solo in `PLANNING.md`**, il piano vivo: una fase nuova in coda alla roadmap attiva, e «Stato» quando cambia.
  - **`docs/planning/NN-<periodo>.md` è l'archivio** delle fasi chiuse, **congelato**: non modificarlo. Un lavoro che riapre o cambia una fase archiviata è una fase nuova in `PLANNING.md`, con il rimando al file e al titolo di quella che cambia.
  - **Per trovare una fase** citata per nome nel codice o nei documenti («Fase 22», «PLANNING, Fase 8»): cerca in `PLANNING.md`, poi nell'indice `docs/planning/README.md`, che ha ogni titolo dell'archivio con il file e la riga, e leggi da quella riga. Non caricare mai un file d'archivio intero. Gli ADR sono tutti in `PLANNING.md`.
  - **Si archivia** quando le fasi chiuse rimaste in `PLANNING.md` passano i ~80 KB (`python tools/planning_index.py --chiuse` le pesa) o a una release, la prima delle due, come dice «Come è fatto» in `PLANNING.md`; poi `python tools/planning_index.py` riscrive l'indice (`--check` dice se è indietro).
- Rispetta gli ADR in PLANNING.md. Se un ADR va cambiato, proponilo e motivalo prima, non aggirarlo.
- **`devlog/`**: registro storico di *cosa è successo* (lavoro completato e decisioni prese). File attivo `devlog/devlog.md`, voce più recente in alto; regole e template in `devlog/README.md` (non modificare quel file). Aggiungi una voce datata al completamento di uno step o di una fase: cosa è stato implementato, come è stato verificato (test eseguiti, device usato), decisioni rilevanti o problemi incontrati.
- **`README.md` sempre aggiornato**: alla fine di ogni implementazione rileggi `README.md` e aggiornalo se la modifica tocca qualcosa di visibile all'utente o qualcosa che vi è descritto. Se non serve alcun aggiornamento, nessuna azione. **Il `README.md` di root è in inglese** (dal 1 ottobre 2026, decisione del committente, per uniformità con Chiaro e Passo): ogni modifica o revisione si scrive in inglese, con la stessa struttura dei README delle app sorelle (intestazione con badge e download, cos'è l'app, schermate, funzionalità in punti di una riga, principi, installazione, roadmap, build, stack, struttura, documentazione, la famiglia, licenza). Il resto della documentazione (VISION, PLANNING, devlog, guida utente) resta in italiano.

## Stile di Scrittura e Documentazione (valido SOLO per i file di prosa)

Quando scrivi, modifichi o generi testo per i file di documentazione del repository (come `CLAUDE.md`, `README.md`, file all'interno di `docs/` o `devlog/`, `PLANNING.md`, ecc.), applica rigorosamente queste regole:

### 1. Regole Tipografiche

- Non usare MAI l'em-dash (`—`) o l'en-dash (`–`). Utilizza un trattino standard (`-`), i due punti (`:`), la virgola o le parentesi tonde, a seconda del contesto.
- Non usare MAI il punto mediano (`·`). Sostituiscilo con un trattino standard (`-`) o una virgola.

### 2. Tono e Stile

- Stile ingegneristico: Mantieni un tono oggettivo e diretto. Elimina qualsiasi forma di entusiasmo artificiale, linguaggio di marketing o aggettivi superflui (es. "fantastico", "potente", "robusto").
- Nessuna conclusione: Non inserire paragrafi conclusivi o riassunti finali; termina la frase non appena l'informazione tecnica è stata esposta.

### 3. Eccezioni per il Codice (ATTENZIONE)

- Le regole sopra elencate (in particolare quelle tipografiche) **NON si applicano** al codice sorgente o alle risorse di stringa. All'interno di file di codice (es. `.js`, `.py`, `.java`, `.cpp`, file XML, JSON di traduzione, ecc.), l'uso di em-dash, en-dash o punto mediano è assolutamente consentito ovunque il design della UI, le stringhe di testo o la sintassi lo richiedano.

## Regole di dominio (non negoziabili)

- **Importi**: `Long` in unità minori (centesimi) nel DB → `BigDecimal` nel dominio → `String` localizzata solo nella UI. **Mai Float/Double per denaro**, mai aritmetica monetaria nella UI. La scale dipende dalla valuta (`Currency.getDefaultFractionDigits()`).
- Tipi movimento: `EXPENSE`, `INCOME`, `TRANSFER`, `ADJUSTMENT`.
- `TRANSFER` e `ADJUSTMENT` sono **sempre esclusi** dalle statistiche, a livello di query. Le rate dei prestiti si dichiarano a parte, con una query propria, e non entrano in nessuna somma (ADR 33).
- Un trasferimento è **un singolo record** con `fromAccountId`/`toAccountId`, mai due movimenti.
- Il saldo di un account è **calcolato** (`initialBalance + Σ movimenti`), mai denormalizzato/salvato.
- I debiti sono conti a saldo negativo che si riducono (carta di credito, prestito): il rimborso è un **trasferimento**, mai una spesa, altrimenti il denaro viene contato due volte (ADR 20 e 33). L'app non calcola interessi né piani di ammortamento.
- Prestare denaro non è una spesa e riaverlo non è un'entrata: il movimento con controparte è sempre escluso dalle statistiche, ma incide sul saldo del conto come ogni altro (ADR 34).
- Offline-first: nessuna funzione core deve richiedere rete o account. Rete solo per backup/export opzionali.

## Stack e vincoli tecnici

- **applicationId: `com.callbackdev.saldo`** (brand: Callback Dev). Tutti i package del codice vivono sotto `com.callbackdev.saldo.*`. Non cambiarlo mai: è immutabile dopo la pubblicazione su Play Store.
- Kotlin 100%, Jetpack Compose + Material 3 (dynamic color, sempre disponibile), minSDK 33, targetSdk/compileSdk fissati esplicitamente (attualmente compileSdk 37.2, targetSdk 37; i test Robolectric girano sull'immagine di Android 17, detta in un posto solo, `robolectric.properties`: un `sdk` nel `@Config` di una classe vince sul file, quindi si scrive solo dove l'immagine è l'oggetto del test). Kotlin lo compila AGP 9 (built-in Kotlin): non esiste più il plugin `kotlin-android`. Non inseguire l'ultima versione: l'aggiornamento del targetSdk è una chore dedicata e testata (ADR 14 in PLANNING.md).
- Room + KSP (mai KAPT), Hilt, Coroutines/Flow, DataStore Preferences, **Navigation 3** (`androidx.navigation3`, stabile da novembre 2025) - non Navigation Compose/Nav2, WorkManager, Vico per i grafici.
- Navigation 3 è recente: **non andare a memoria sulle API** (le alpha differiscono dalla stabile). In caso di dubbi consulta la documentazione ufficiale (https://developer.android.com/guide/navigation/navigation-3) e il repo delle recipes ufficiali. Pattern base: route come `NavKey`, back stack con `rememberNavBackStack`, destinazioni in `entryProvider`, rendering con `NavDisplay`.
- Dipendenze solo via Version Catalog (`libs.versions.toml`). **Non aggiungere nuove librerie senza chiedere.**
- Package-by-feature nel modulo `:app`: `core/{database,designsystem,common,domain}` + `feature/*`.
- La UI osserva Flow dal database (single source of truth); UI state immutabile nei ViewModel.
- Use Case **solo dove c'è logica di dominio reale** (ricorrenze, rettifiche saldo, statistiche, rimborsi, backup); per il CRUD banale il ViewModel usa direttamente il Repository. Non creare use case passacarte.
- Test: JUnit5 per unit test JVM; JUnit4 per test strumentati e Compose UI Test (le rule Compose lo richiedono).
- Date: `Instant` UTC + offset salvato.
- Migration Room sempre esplicite e testate; **mai** `fallbackToDestructiveMigration`.

## Convenzioni

- Codice, identificatori e commit in **inglese**; documentazione e stringhe utente in **italiano + inglese**.
- Nessuna stringa hardcoded: tutto in `strings.xml` (values + values-it) fin da subito.
- Commit: Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).
- Accessibilità: contentDescription sugli elementi interattivi; spese/entrate distinte anche da segno/icona, non solo dal colore.
- **Icona dell'app**: il portafoglio bianco con la chiusura ambra sul fondo Baia, nella serie di famiglia (ADR 53, emendamento della Fase 52). La disegna `tools/draw_launcher_icon.py`, che scrive i tre livelli dell'icona adattiva (fondo, primo piano, monocromatica), `ic_stat_saldo` (barra di stato e notifiche), `ic_app_mark` (il segno dell'app nei widget) e le tre scorciatoie del launcher; l'onboarding non mostra l'icona (ADR 55). Per cambiarla si modifica lo script e lo si riesegue (`python3 tools/draw_launcher_icon.py`), mai i file XML generati. Le regole della serie, uguali nelle app sorelle: il fondo a tutto campo nel colore dell'app (Baia `00C2C9`, `008D94`, `006068`: il turchese dell'app in toni più profondi, solo per l'icona, ADR 60) dal chiaro in alto a sinistra allo scuro in basso a destra; il simbolo bianco con un solo accento ambra; la luce da in alto a sinistra per ogni forma, niente ombre; tutto il simbolo entro 28 unità dal centro sulla griglia di 108 (56 dp sui 72 visibili), misurato sul disegno; le scorciatoie del launcher sono icone adattive (il fondo dell'icona e il glifo bianco), così prendono la forma che il launcher dà a ogni icona, e dove l'app disegna da sé il proprio segno (i widget) è l'icona su un disco. I badge del README prendono il tono scuro del turchese dell'app, `008284`.
- **Widget** (ADR 61): tre card, «A colpo d'occhio», «Budget» e «In parole», nella forma di quelle delle app sorelle. Il cerchio dell'anello lo danno le tre funzioni di famiglia in `RingFit.kt` (`cellCircle`, `rowCircle`, `tallCircle`), le stesse costanti di Passo, Tempo e Tetto: non si ritoccano per Saldo da solo. Le forme sono aritmetica pura (`RingFit`, `WordsFit`) con i loro test; dopo una modifica a una card si guardano tutte le forme, `./gradlew testDebugUnitTest -PwidgetGallery --tests "*.WidgetGallery"` le disegna in `app/build/screenshots`.
- Se esistono mockup in `docs/design/`, usali come **riferimento di layout e gerarchia** per le schermate corrispondenti — non come spec al pixel. Implementa sempre con componenti Material 3; non tradurre né importare mai HTML/CSS/JS provenienti dai mockup.

## Qualità e verifica

- Prima di considerare concluso un task: `./gradlew assembleDebug testDebugUnitTest lint detekt` deve passare. È lo stesso comando del workflow CI (`.github/workflows/ci.yml`): se i due divergono, la CI boccia lavoro già dato per concluso.
- **Versioning delle build di test**: al termine di ogni implementazione che modifica l'app (non per modifiche solo alla documentazione), incrementa `versionCode` di 1 in `app/build.gradle.kts` e allinea `versionName` allo schema `2.4.<incremento>` (lo schema segue sempre l'ultima versione pubblicata: era `0.<ultima fase completata>.<incremento>` fino alla 1.0.0, `1.0.<incremento>` fra la 1.0.0 e la 2.0.0, `2.0.<incremento>` fra la 2.0.0 e la 2.1.0, `2.1.<incremento>` fra la 2.1.0 e la 2.2.0, `2.2.<incremento>` fra la 2.2.0 e la 2.3.0, `2.3.<incremento>` fra la 2.3.0 e la 2.4.0; il prossimo traguardo pianificato è la 3.0.0, ma una minor pubblicata nel frattempo sposta lo schema, come hanno fatto la 2.1.0, la 2.2.0, la 2.3.0 e la 2.4.0). Serve ad aggiornare in place l'APK debug sul device di test senza reinstallare (e senza perdere i dati inseriti). Il bump fa parte del commit dell'implementazione, non richiede una build dedicata.
- **Keystore di debug condiviso**: `keystore/debug.keystore` (committato di proposito, `signingConfigs.debug` in `app/build.gradle.kts`) firma allo stesso modo ogni build, locale o CI. Senza un keystore condiviso il bump di versione da solo non basta: ogni macchina firmerebbe con il proprio `~/.android/debug.keystore` e Android rifiuterebbe comunque l'update in-place per firma diversa. Non toccare né rigenerare questo file: è una chiave di solo debug (nessun valore ai fini della pubblicazione), non ha bisogno di segreti/CI secrets. Le build debug hanno `applicationIdSuffix ".debug"` e label launcher `Saldo (dev)` (overlay di risorse debug): si installano **fianco a fianco** con l'app firmata di release — decisione di serie (ago 2026, ADR 48). La build *release* firmata col flag debug mantiene l'id pulito: serve agli smoke test pre-release, non al test quotidiano.
- **Release**: si pubblica su GitHub, non sul Play Store. Da ago 2026 (ADR 47, che supera la scelta dell'artefatto dell'ADR 38) la pubblica il workflow `.github/workflows/release.yml` al push di un tag `vX.Y.Z`: test+lint, APK **release minificato firmato con la chiave vera** (keystore fuori dal repo, secrets `KEYSTORE_BASE64`/`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` passati come `ORG_GRADLE_PROJECT_SALDO_*`), mapping R8 allegato. Il flusso umano resta: scrivere le note in `docs/release-notes/vX.Y.Z.md` (il workflow **fallisce senza il file**; dalla 2.3.0 le note si scrivono **in inglese**, come i CHANGELOG di Chiaro e Passo, e quelle già pubblicate restano in italiano), bump di versione nel commit della release, merge, tag. In locale la signingConfig `release` legge le proprietà `SALDO_*` da `~/.gradle/gradle.properties`; senza proprietà la release è non firmata, con `-PsignReleaseWithDebugKey` la firma la chiave di debug (è la build per-push della CI, installabile per smoke test). **Nota migrazione**: la prima release firmata con la chiave vera non aggiorna in place le installazioni debug-signed (v2.1.0 e precedenti) — serve disinstallare, quindi backup dei dati prima.
- **Il corpo della release non è il file delle note**: nel file dentro il repo i link sono relativi (`../../README.md`) e lì sono corretti; nel corpo di una release GitHub li risolve rispetto a `/<owner>/<repo>/releases/tag/<tag>`, quindi finiscono su percorsi inesistenti e danno 404. La riscrittura in link assoluti puntati al **tag della release** (la sorgente di quella versione, non `main`, che diverge dal testo delle note) è fatta dal workflow di release, con un guardrail che fallisce se sopravvive un link relativo: la v1.0.0, la v2.0.0 e la v2.1.0 erano state pubblicate a mano tutte e tre con i link rotti, e corrette dopo. Se si aggiunge alle note una forma di riferimento nuova (immagini, `](./`), va coperta nel passo `Absolutize release-notes links` del workflow.
- **Screenshot del README** (`docs/screenshots/`, ADR 51): li disegna il test `ReadmeScreenshots` (Robolectric + Hilt: l'app vera su dati d'esempio in `SampleLedger`, data fissa, **in inglese** `en-GB` con importi in euro, come il README), solo su richiesta: `./gradlew testDebugUnitTest -PupdateScreenshots --tests "*.ReadmeScreenshots"`. Senza la proprietà la classe è esclusa dal run, quindi CI e release non li toccano. Due regole permanenti (del committente):
  - **Rigenerarli** ogni volta che una modifica cambia ciò che uno di loro mostra, e guardarli prima di committarli.
  - **Aggiungerne uno** quando una fase porta qualcosa che vale la pena mostrare (una schermata nuova), con la sua cella nella tabella "Screenshots" del `README.md`; tenere il set piccolo, solo le viste significative.
- **Maven Central risponde 429 nel sandbox cloud**: aggiungere `--init-script gradle/google-maven-mirror.init.gradle.kts` a qualunque comando Gradle. Mette davanti il mirror Google di Maven Central, anche per il download di `android-all` di Robolectric, solo per quel run; la build committata non cambia. I workflow della CI lo applicano da soli a ogni run (lo script copiato nella cartella `init.d` di Gradle, 1 dicembre 2026).
- Unit test obbligatori per: mapper importi, motore ricorrenze (mesi corti, idempotenza, catch-up), calcolo saldi, round-trip backup export→import.
- Non introdurre regressioni sui saldi: se tocchi query o mapper, riesegui i test relativi.
