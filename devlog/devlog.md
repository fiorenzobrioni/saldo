# DEVLOG Saldo

Diario di sviluppo del progetto. Le voci più recenti vanno in alto.
Ogni voce annota cosa è stato fatto, decisioni prese, problemi incontrati e cosa viene dopo.

Formato suggerito per ogni voce:

## YYYY-MM-DD - Titolo breve

**Fatto:** cosa è stato completato  
**Decisioni:** scelte tecniche/di design e il perché  
**Problemi:** cosa si è bloccato e come (o se) è stato risolto  
**Prossimo:** il passo successivo  

---

## 2026-12-01 - Le finiture provate sul telefono, e la CI rilanciata

**Fatto:** il committente ha provato l'APK del commit `aa57289` (PR #102): «Ho fatto tutte le prove indicate per tutte le app. Puoi chiudere tutti i punti dei test sul telefono». Le prove indicate per Saldo erano quelle della casella della Fase 48, comprese le due nate dalla revisione: una card passata da Piatta a una finitura e ritorno senza toglierla dalla home, e il filo del Vetro lungo l'angolo senza giunture. Casella spuntata in PLANNING.

**Decisioni:** nessuna.

**Problemi:** il primo giro della CI su quel commit è fallito ed è stato rilanciato dal committente, verde al secondo. Non era un test del codice: le cinque classi che girano su Robolectric (`FinishChoicesTest`, `GroundPainterTest`, `WidgetFitTest`, `WidgetGallery`, `WidgetSizeMapTest`) sono fallite all'inizializzazione, con un errore HTTP mentre Robolectric scaricava la sua immagine di Android (`MavenArtifactFetcher`), prima di eseguire qualunque asserzione (1112 test completati, 5 falliti, tutti e cinque così). Due delle cinque classi sono nuove di questo ramo, ma lo scaricamento è uno per giro ed è lo stesso di prima. `gradle/google-maven-mirror.init.gradle.kts` esiste per questo caso e il workflow non lo usa: se il fallimento torna spesso, è una scelta del committente.

**Verifica:** modifica di sola documentazione, nessun bump di versione (regola in CLAUDE.md).

**Prossimo:** il merge della PR, che è del committente.

---

## 2026-12-01 - Le finiture riviste: Aurora a due luci, il filo in tre pezzi, la card ridipinta

**Fatto:** richiesta del committente: una revisione delle finiture dei widget in tutta la famiglia, del codice (correttezza e bug) e della resa grafica (se possono essere «migliori e più incisive, mantenendo un design premium e pulito»), cominciando da Passo; dopo la sua prova dell'APK di Passo («tutto ok») lo stesso lavoro portato qui, «minuzie comprese, se presenti». In Saldo c'erano tutte, più due sue. Aurora: dal rosso al verde un angolo gira di tinta e l'altro è la luce propria del colore, mai più scuro (una terracotta va dall'ambra al rosso, non più al rosa). Vetro: il piede di una card chiara nella tinta dell'app, non grigio. Il filo del Vetro portato in tre pezzi per bordo. La finitura è una sola immagine a ogni opacità. I riquadri delle impostazioni in una fila da 360 dp. Emendamento dell'ADR 58, caselle nuove nella Fase 48.

**Decisioni:** l'Aurora con il secondo angolo più scuro, proposta nella revisione, era stata provata per prima su Passo e misurata più vicina a Luce di prima (la profondità in basso a destra è la forma di Luce): scartata per le due luci. Il filo: nei layout XML i tre pezzi sono tre `ImageView` in una riga, una per bordo, scritte una volta in `widget_threads.xml` e incluse nei sette layout; la riga è fissata da sinistra a destra nell'XML (`layoutDirection="ltr"`), più semplice di una guardia nel codice. Le coppie giorno/notte restano: dove i due rami hanno lo stesso filo (ogni colore, il chiaro, lo scuro) è dipinto una volta sola. Il vetro chiaro resta la finitura più quieta sul fondo più quieto: il suo test tiene 0,025 di distanza media dalla card piatta (misurato 0,0296) dove ogni altra tiene 0,03, perché in alto è già bianco e in basso si ferma dove l'inchiostro tenue scenderebbe sotto la soglia.

**Problemi:** due difetti propri di Saldo, trovati scrivendo i test. Il primo: un launcher ridipinge una card sulle viste che ha già, e la tinta della card piatta (`setColorFilter`) restava sull'immagine; una card passata da Piatta a una finitura restava piatta finché il launcher non la rigonfiava (riavvio, ridimensionamento). Il test nuovo lo riproduce togliendo la correzione. Il secondo: il filo era dipinto alla larghezza del breakpoint e stirato a quella concessa dal launcher, quindi la sua curva era più larga dell'angolo vero; con i capi ai loro pixel la curva è quella dell'angolo a ogni larghezza. Gradle 8.14 non parte con il JDK 25 di Android Studio su questa macchina («What went wrong: 25.0.2»): build con il JDK 21 che Gradle aveva già scaricato (`~/.gradle/jdks`).

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`. La galleria dei widget prima e dopo, confrontata al pixel: ogni tavola piatta identica, nella tavola delle finiture le righe Piatta e Luce identiche, cambiano solo Vetro (il filo, il piede chiaro) e Aurora sulla terracotta. Misurato sulla tavola, senza il contenuto: Aurora sulla terracotta da 0,047 a 0,052 dalla card piatta e da 0,052 a 0,102 da Luce. Verde e ocra non sono nella tavola: li tiene `GroundPainterTest` (Aurora e Luce ad almeno 0,06 su ogni colore). Il filo disegnato con il telefono in arabo, con e senza la riga fissata: senza, i capi escono scambiati. I riquadri guardati a 360 dp, sullo scuro e con il testo doppio (`FinishChoicesTest` li disegna in `app/build/screenshots`). Le immagini del README non cambiano (card piatte).

**Prossimo:** verifica su device del committente (la casella della Fase 48, aggiornata): in particolare una card passata da Piatta a una finitura senza toglierla dalla home, e il filo del Vetro lungo l'angolo.

---

## 2026-12-01 - La finitura dello sfondo dei widget

**Fatto:** richiesta del committente per tutta la famiglia: uno sfondo dei widget meno piatto e più vivace, premium e pulito. Dopo le proposte su una tavola di design e la prova sul telefono in Passo, in Saldo le card (Aggiunta rapida, In parole, Il mese) possono avere una finitura: Piatta (il default), Luce, Vetro o Aurora, su ogni sfondo. Gruppo «Finitura» nelle impostazioni di entrambi i widget, con quattro riquadri affiancati (ADR 58, Fase 48).

**Decisioni:** la finitura è calcolata in OKLCH dal colore della card, non una tabella, così vale per i sette colori, il chiaro, lo scuro e i colori dinamici; ogni colore dipinto tiene l'inchiostro e quello al 75% ad almeno 4,6:1. Saldo passa i colori al launcher come coppie giorno/notte: la finitura fa lo stesso, con due immagini (`setIcon` giorno/notte), ritagliate sull'angolo del launcher con `setClipToOutline`, l'opacità come alpha dell'immagine come prima. Il fondo è dipinto a un quarto dei pixel per ogni misura del layout; il filo del Vetro, che deve restare netto, ha due viste sue in ognuno dei sette layout, a piena risoluzione.

**Problemi:** detekt: la funzione delle finiture superava le 80 righe e la complessità 20, divisa in una funzione per finitura; righe oltre i 120 caratteri spezzate. La galleria dei widget, disegnata in software, mostra gli angoli del fondo finito squadrati: il ritaglio sull'angolo lo fa solo un render node, cioè il launcher. Da guardare sul telefono.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`; `WidgetFinishTest` nuovo (JUnit 5); `WidgetGallery.finishes` guardata (ogni finitura su Aggiunta rapida, l'anello e In parole, su un colore e sul chiaro).

**Prossimo:** verifica su device del committente (la casella della Fase 48): gli angoli arrotondati, il filo del Vetro, il passaggio giorno/notte con «Come il telefono».

---

## 2026-11-16 - Il settimo colore dei widget e il verde acqua come default

**Fatto:** richiesta del committente: le preferenze dei widget delle app sorelle hanno un colore in più, in Saldo mancava. Ripreso da Passo (commit `138aa05`) valore per valore: `WidgetCardColor.OCHRE` (`#5C4A0E`) dopo la terracotta, nome «Ocra» / «Ochre», per i tre widget. La striscia dei colori parte sotto i pallini di scelta invece che sotto le etichette, e dove i sette non stanno su una riga le righe sono bilanciate (`swatchesPerRow`: quattro sopra tre a 360 dp, una riga da 384 dp). Il campione singolo è estratto in `ColorSwatch`. Guida nell'app e guida utente dicono «sette colori». Poi, dal committente: il default della card passa dal blu al verde acqua (`0F5B5B`), anche per le card mai configurate; anteprime del picker e fondo iniziale della card in verde acqua. Emendamento all'ADR 52, Fase 47.

**Decisioni:** Laguna non può fare da fondo: il suo tono più scuro, `026F70`, porta il bianco a circa 6:1 e l'inchiostro al 75% a circa 4:1, sotto i 7,8 e 5,2 della regola. Il verde acqua della palette è Laguna scurita fino a rispettarla, ed è il default scelto dal committente. «Mai configurata» vuol dire senza un colore salvato: le impostazioni scrivono tutta la configurazione al primo cambiamento, quindi una card le cui impostazioni sono state toccate tiene il blu salvato, come in Passo. Non serve una migrazione: basta il default nuovo.

**Problemi:** nessuno.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`; `ColorStripTest` nuovo, `WidgetPaletteTest` (le icone delle categorie sopra 3:1 sull'ocra), `QuickAddWidgetPrefsTest` e `WidgetPreviewColorsTest` sul default nuovo; `widget-settings.png`, `widgets.png` e `quick-entry.png` rigenerati e guardati.

**Prossimo:** nessuno. Verifica su device fatta dal committente il 16 novembre 2026: la striscia, una card ocra, una card mai configurata passata al verde acqua, le anteprime nel picker, tutto a posto.

---

## 2026-11-12 - Le righe dell'onboarding bilanciate, nelle quattro app

**Fatto:** richiesta del committente, dopo la revisione qui sotto: se una parola sola in fondo a una riga va corretta anche in Passo, si corregge in tutti e quattro i repository. I testi dell'onboarding sono brevi e centrati, e lì una parola sola sull'ultima riga si nota; Tetto li bilanciava già. `Type.kt` aggiunge `TextStyle.balanced()` (`LineBreak.Heading`: righe di larghezza simile, mai una parola sola sull'ultima), che prendono tutti i testi centrati dell'onboarding: il nome, la frase, i tre punti di forza, i titoli e i testi delle pagine. Il suggerimento sotto il saldo del conto diventa «Anche zero va bene» / «Zero is fine too» (era «Va benissimo anche zero» / «Even zero is perfectly fine»), nel tono delle altre pagine.

**Decisioni:** solo l'onboarding. Il resto dell'app tiene i suoi a capo finché una revisione dedicata non lo guarda schermata per schermata.

**Problemi:** nessuno.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`; le quattro pagine disegnate di nuovo con un test Robolectric temporaneo (non committato) e guardate in inglese e in italiano.

**Prossimo:** la verifica sul dispositivo della voce qui sotto vale anche per questa.

---

## 2026-11-12 - L'onboarding rivisto con quelli della famiglia

**Fatto:** richiesta del committente: rivedere gli onboarding di Tempo, Tetto e Saldo, controllare che i testi siano coerenti con lo stato delle app e corretti, e rendere omogenei grafica, layout, tipografia e animazioni prendendo quello di Passo come modello. La cornice era già quella di famiglia (ADR 55): pagina centrata sopra i pulsanti, gli stessi ruoli tipografici, scorrimento e dissolvenza di 300 ms, sola dissolvenza con le animazioni spente. Cambiato:

- **Le notifiche dette tutte**: il testo della pagina citava abbonamenti, ricorrenti da confermare, scadenze e budget, ma l'app manda anche l'avviso dell'estratto conto della carta (canale «Estratti conto») e il promemoria del backup. Ora li nomina; «Solo cose utili, niente spam, mai» diventa «Nient'altro».
- **Notifiche già consentite** (reinstallazione, o consentite dalle impostazioni di sistema nel frattempo): la pagina lo dice con la spunta nel colore d'accento, come Passo e Tempo per il loro permesso, e il pulsante diventa «Fatto» senza «Più tardi». Prima diceva «Attiva le notifiche» e il tocco chiudeva l'onboarding senza chiedere nulla.
- **Le etichette dei pulsanti come Passo** (e come Tempo e Tetto): «Iniziamo» / «Get started», «Salta» per il conto (era «Lo faccio dopo»), «Più tardi» / «Later» per le notifiche (era «Magari dopo» / «Maybe later»). Questo aggiorna le etichette citate nell'ADR 55, senza cambiarne la decisione.
- **«Passaggio 1 di 4»** al posto di «Passo 1 di 4» nel passaggio che TalkBack legge sul titolo: è la parola di Passo e di Tetto, e «Passo» è anche il nome di un'app sorella.
- **I testi nel tono della famiglia**: via il «promesso» della valuta (e il trattino lungo della versione inglese), via il «noi» del conto («al resto pensiamo noi» diventa «da lì in avanti lo aggiornano i tuoi movimenti»), il trattino lungo di «All set — …» diventa «Done: …».
- **La valuta e il conto su una card** (`SaldoCard`), come gli input dell'onboarding di Passo e di Tetto stanno sul loro fondo: la lista delle valute e i due campi del conto non stanno più nudi sulla pagina.
- **Il blocco dei pulsanti non anima più la sua altezza** (`animateContentSize`): Passo non lo fa, e l'animazione non si spegneva con le animazioni di sistema disattivate.

**Decisioni:** il resto dei testi è verificato contro il codice e resta: il cambio della valuta principale dalle Impostazioni, la sola rete per i tassi BCE con conti in valuta estera, il ripristino del backup.

**Problemi:** nessuno.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`; le quattro pagine disegnate con un test Robolectric temporaneo (non committato) e guardate in chiaro, in scuro e in italiano. La pagina delle notifiche con il permesso già concesso non è stata disegnata (Robolectric lo nega): resta alla verifica sul dispositivo.

**Prossimo:** verifica sul dispositivo: le quattro pagine in chiaro e scuro, la valuta e il conto sulla card, la pagina delle notifiche con il permesso già concesso e da concedere.

## 2026-11-09 - Verifica su dispositivo dell'icona nuova

**Fatto:** il committente ha provato sul telefono la Fase 46 e l'ha trovata a posto ("Ho fatto tutti i test sul telefono ed è tutto ok"). Chiusa la verifica lasciata nella voce precedente:

- [x] l'icona nella maschera del launcher e a tema, una notifica vera nella barra di stato, le tre scorciatoie adattive, il pulsante dell'app e la card da configurare nei widget.

**Decisioni:** nessuna.

**Problemi:** nessuno.

**Verifica:** sul dispositivo del committente.

**Prossimo:** nessun lavoro aperto sull'icona.

---

## 2026-11-09 - L'icona nella serie di famiglia: il portafoglio su Laguna

**Fatto:** Fase 46, emendamento dell'ADR 53. Le icone di Chiaro, Passo, Tempo e Tetto sono state ridisegnate da zero come una serie (il fondo a tutto campo nel colore dell'app, il simbolo bianco con un solo accento ambra, la luce da in alto a sinistra, il simbolo entro i 56 dp); Saldo entra nella stessa serie. Le proposte sono state disegnate su una tavola: tre simboli (il portafoglio, la torta, lo scontrino) e tre tinte (Laguna, Lampone, Petrolio), accanto alle altre quattro icone, in grande, a 48 e 32 px, a tema e su una home chiara e una scura. Il committente ha scelto il portafoglio su Laguna.

- `tools/draw_launcher_icon.py` è riscritto e scrive tre livelli invece di due: il fondo (`ic_launcher_background.xml`, il verde acqua `#2AC3BB` → `#026F70` dal chiaro in alto a sinistra allo scuro in basso a destra) prende il posto del colore `#F7F4EE`; il primo piano è un portafoglio bianco con la chiusura e una carta ambra che ne esce, con la banda in un ambra più scuro; la monocromatica ritaglia la banda e tiene le fasce del fondo fra la carta, il portafoglio e la chiusura.
- `ic_stat_saldo` (barra di stato e notifiche) è lo stesso portafoglio in un colore, con le fasce e il bottone allargati per i 24 dp; l'accento delle notifiche passa a `#026F70`.
- I widget: il pulsante «apri Saldo» e il segno della card da configurare usavano il primo piano dell'icona, che ora è un simbolo bianco e su una card chiara sparirebbe. Usano `ic_app_mark`, l'icona in una maschera rotonda scritta dallo script come un vettore solo.
- Le tre scorciatoie del launcher (spesa, entrata, trasferimento) sono le stesse frecce bianche sul fondo dell'icona, al posto dei fondi rosso, verde e verde acqua, secondo la regola della serie (scelta del committente). Sono icone adattive scritte dallo script: la prima versione le disegnava come dischi, ma sotto una maschera non rotonda il launcher mette un disco su una piastra bianca (l'ha visto il committente sulle scorciatoie di Passo e Tempo, rifatte adattive lo stesso giorno). Tolti i tre colori `shortcut_*_background`.
- README: i badge nel colore dell'app passano a `026F70`; `widgets.png` e `quick-entry.png` rigenerati (cambia solo il pulsante dell'app nella barra del widget).

`versionName` 2.3.13, `versionCode` 203.

**Decisioni:** il portafoglio dice il denaro nei suoi contenitori (un saldo per ogni conto, i contanti e le carte) e si distingue subito da Tetto, un tetto su una moneta su indaco: l'ambra qui è una carta, non una moneta. Laguna è il colore che l'app ha già dentro (il tema è seminato su `#00696D`); è la tinta più vicina a Passo (distanza Oklab fra i toni base 0,10, anche in deuteranopia e protanopia), poco sotto la coppia più vicina della serie, Chiaro e Tetto a 0,13. Il simbolo è centrato fra il suo riquadro (la chiusura lo porta 1,3 unità a destra) e il suo peso (il corpo lo porta 1,1 a sinistra). Il riquadro delle impostazioni rapide resta la freccia della spesa: è un'azione, non il segno dell'app.

**Problemi:** nessuno.

**Verifica:** gli XML scritti dallo script, confrontati pixel per pixel con il disegno approvato: lo 0,02% dei pixel differisce, tutto sui bordi; il simbolo arriva a 27,5 unità dal centro (il limite è 28). Disegnati anche dal renderer di Android (Robolectric, grafica nativa), coincidono con il disegno entro 8/255 su ogni pixel. `./gradlew assembleDebug testDebugUnitTest lint detekt`.

**Prossimo:** la prova sul telefono (Fase 46): l'icona nella maschera del launcher e a tema, una notifica vera, le tre scorciatoie, il pulsante dell'app nei widget.

---

## 2026-10-18 - Fusi orari e cambi d'ora: revisione e correzioni

**Fatto:** revisione mirata di come l'app tratta fusi orari e ora legale, prima del ritorno all'ora solare (domenica 25 ottobre 2026: alle 03:00 gli orologi tornano alle 02:00, l'ora 02:00-03:00 esiste due volte). Corretti due difetti:

- **Il fuso restava quello di avvio del processo.** `ClockModule` forniva come singleton `Clock.systemDefaultZone()`, che fissa il fuso quando viene costruito: dopo un viaggio "oggi", le finestre del mese, l'ora proposta dall'editor e l'offset salvato con un movimento nuovo restavano nel fuso di partenza finché Android non chiudeva il processo (anche i ridisegni dei widget su `TIMEZONE_CHANGED` leggevano il fuso vecchio). Ora il `Clock` iniettato è `SystemZoneClock`, che legge il fuso del telefono a ogni chiamata. Test: `SystemZoneClockTest`.
- **L'istante di un movimento veniva ricostruito dall'etichetta locale.** L'editor e l'inserimento rapido trasformavano data e ora locali in istante con `zone.rules.getOffset(LocalDateTime)`, che nell'ora ripetuta sceglie sempre il primo dei due offset: un movimento scritto alle 02:15 della seconda passata (CET) veniva salvato alle 02:15 CEST, un'ora prima, e finiva prima dei movimenti scritti nella prima passata. Lo stesso calcolo, alla modifica di un movimento registrato in un altro fuso (o nell'ora ripetuta) senza toccarne data e ora, ne spostava l'istante e l'offset. Ora l'editor tiene il momento da cui ha letto data e ora (adesso per un movimento nuovo o una copia, l'istante salvato con il suo offset per una modifica): se data e ora non cambiano si salva quello, se cambiano si leggono nel fuso del telefono preferendo quell'offset dove l'ora è ambigua (`ZoneId.offsetAt`, in `core/common/date`). `QuickTransactionFactory.create` ha il parametro `preferredOffset`, che l'inserimento rapido valorizza con l'offset del momento in cui scrive. Test: quattro casi in `TransactionEditorViewModelTest`, uno in `QuickEntryViewModelTest`, uno in `QuickTransactionFactoryTest`.

Cosa regge, verificato: il giorno di un movimento è il suo giorno locale (istante + offset salvato, ADR 7) in lista, nei raggruppamenti per giorno e nei promemoria; le ricorrenze lavorano su `LocalDate` e generano a mezzogiorno, quindi nessuna occorrenza cade nel buco o nella sovrapposizione e il 31 segue `RecurrenceCalculator` come prima; le finestre di giorno e mese sono `atStartOfDay(zone)` (23 o 25 ore quando serve), mai `+24 h`; il worker giornaliero recupera fino a oggi, quindi il suo periodo di 24 ore non deve cadere a un'ora precisa; la sveglia del widget del mese è la mezzanotte locale ricalcolata a ogni render, con i ricevitori di `TIME_SET` e `TIMEZONE_CHANGED`. `versionName` 2.3.11, `versionCode` 201.

**Decisioni:** nessun cambiamento di comportamento fuori dai due difetti: un'ora scelta a mano si legge nel fuso del telefono come prima, e un'ora che non esiste (le 02:30 del 28 marzo 2027) si salva come prima, con l'offset di prima del salto.

**Problemi:** trovato e non corretto, perché la correzione tocca tutte le query delle statistiche: le finestre di periodo (statistiche, dashboard, budget) sono istanti nel fuso di oggi, mentre il giorno di un movimento è quello del suo offset. Un movimento scritto in viaggio vicino alla mezzanotte può contare nel mese sbagliato. Annotato in "Bug conosciuti", in attesa di una decisione.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`.

**Prossimo:** la decisione sulle finestre per giorno locale.

---

## 2026-10-18 - Verifica su dispositivo delle icone, dell'onboarding, delle informazioni e del carattere

**Fatto:** il committente ha provato sul dispositivo le quattro modifiche del 18 ottobre e le ha trovate a posto. Chiuse le verifiche lasciate nelle voci precedenti:

- [x] l'icona con due launcher e a tema, e una notifica vera nella barra di stato (ADR 53, emendamento);
- [x] l'onboarding a testo grande e con la tastiera aperta sulla pagina del conto (ADR 55);
- [x] i collegamenti delle informazioni in fondo alle Impostazioni (ADR 56);
- [x] il carattere, a testo grande, e il passaggio da Inter a Google Sans per chi aggiorna dalla 2.3.9 (ADR 57).

**Decisioni:** nessuna.

**Problemi:** nessuno.

**Verifica:** sul dispositivo del committente.

**Prossimo:** le PR della famiglia.

---

## 2026-10-18 - Google Sans predefinito e la scelta del carattere

**Fatto:** ADR 57. Google Sans è il carattere predefinito (copiato dalle app sorelle, licenza in `licenses/google-sans/OFL.txt`); Inter e il carattere del telefono si scelgono in Impostazioni, Aspetto, con una fila segmentata in cui ogni nome è scritto nel proprio carattere. `AppFont` e `ThemePreferences.font` nelle preferenze, chiave `app_font`, nel backup delle impostazioni (`SettingsBackup.font`, ripulita al ripristino come il tema). `SaldoTheme(font)` nell'app, nell'inserimento rapido e nella configurazione dei widget; la tipografia si costruisce per carattere (`saldoTypography`). Nei Riconoscimenti la riga «Caratteri» cita entrambi i font e dice quale è in uso. L'onboarding prende il carattere dal tema, senza altro lavoro. `versionName` 2.3.10, `versionCode` 200.

**Decisioni:** la scala di Saldo resta la sua (titoli in semigrassetto): cambia il carattere, non la gerarchia. I pesi dei font variabili passano dall'asse `wght` (`FontVariation`), come nelle app sorelle, invece di lasciarli sintetizzare: anche Inter ne guadagna. La scelta del carattere non è una pagina dell'onboarding: nessuna delle app sorelle la chiede al primo avvio, e Google Sans è già quello che il committente ha scelto per tutti.

**Problemi:** nessuno. I widget restano nel carattere di sistema: i `RemoteViews` non prendono i font dell'app.

**Verifica:** `SettingsBackupStoreTest` esteso (il carattere va e torna dal backup, un valore sconosciuto è scartato, un file senza la chiave lascia Google Sans); rese di Aspetto, Riconoscimenti e onboarding in Google Sans e Inter; dieci screenshot del README rigenerati e guardati (`widgets.png` non cambia); `./gradlew assembleDebug testDebugUnitTest lint detekt` con l'init script del mirror.

**Prossimo:** il carattere sul dispositivo, a testo grande, e il passaggio da Inter a Google Sans per chi aggiorna dalla 2.3.9.

---

## 2026-10-18 - Le informazioni sull'app in fondo alle Impostazioni

**Fatto:** ADR 56. La pagina Informazioni è rimossa con la sua rotta: in fondo alle Impostazioni ci sono Privacy (la card «Privacy e rete»), Informazioni (versione, sviluppo, copyright, licenza, codice sorgente) e Riconoscimenti (carattere, tassi di cambio della BCE, librerie, Android Jetpack e Material Design), nella forma delle app sorelle. Nuove righe `SettingsInfoRow` e `SettingsLinkRow` in `SettingsRows.kt`. Stringhe della pagina tolte, stringhe di famiglia aggiunte in italiano e inglese. `versionName` 2.3.9, `versionCode` 199.

**Decisioni:** le righe dei dati non hanno icona, come gli interruttori delle Impostazioni; i collegamenti hanno la freccia come le altre righe che portano altrove. I collegamenti si aprono con `LocalUriHandler`, e un telefono senza browser non fa cadere l'app.

**Problemi:** nessuno.

**Verifica:** rese delle Impostazioni (Robolectric) prima e dopo; `SaldoNavigationStateTest` usa la guida al posto della pagina tolta; `./gradlew assembleDebug testDebugUnitTest lint detekt` con l'init script del mirror. Nessuno screenshot del README mostra la pagina.

**Prossimo:** i collegamenti sul dispositivo.

---

## 2026-10-18 - Onboarding nella cornice di famiglia

**Fatto:** ADR 55. L'onboarding passa da cinque a quattro pagine: il benvenuto (il nome, la frase e tre punti di forza in sole parole, che assorbono la pagina della privacy), la valuta, il primo conto, le notifiche. Via l'icona dell'app dalle pagine statiche, l'animazione delle monete, i badge e i puntini; `OnboardingIcon.kt` e i pezzi `ic_app_icon_*` sono rimossi e lo script dell'icona non li scrive più. Ogni pagina è un titolo e un testo centrati nello spazio sopra i pulsanti, che stanno in basso nello stesso punto su ogni pagina; il pager diventa un `AnimatedContent` con scorrimento e dissolvenza (solo dissolvenza con le animazioni spente); la lista delle valute diventa una colonna che scorre con la pagina. `versionName` 2.3.8, `versionCode` 198.

**Decisioni:** il ripristino da backup è un pulsante contornato perché è un'alternativa vera alla creazione del conto; «Lo faccio dopo» e «Magari dopo» sono di solo testo. Il passaggio è annunciato da TalkBack sul titolo della pagina invece dei puntini. Il carattere resta Inter: è il carattere dell'app intera, la gerarchia è quella delle app sorelle.

**Problemi:** nessuno. Robolectric disegna Inter variabile con un solo peso, quindi nelle rese i titoli sembrano più leggeri che sul telefono.

**Verifica:** rese delle quattro pagine accanto a quelle delle altre tre app; `OnboardingViewModelTest` aggiornato all'ordine delle pagine; `./gradlew assembleDebug testDebugUnitTest lint detekt` con l'init script del mirror. Nessuno screenshot del README mostra l'onboarding.

**Prossimo:** l'onboarding sul dispositivo, a testo grande e con la tastiera aperta sulla pagina del conto.

---

## 2026-10-18 - Icone della famiglia rese omogenee

**Fatto:** emendamento dell'ADR 53, dopo la review delle icone delle quattro app chiesta dal committente. L'emblema è ora **due monete ambra** sovrapposte, quella davanti con il bordo, nel punto della moneta di prima (40 gradi), ognuna con il vuoto di 3,0 delle app sorelle. L'anello è più deciso (entrate `#43B3AA`→`#0E7672`, uscite `#E99280`→`#C05741`). L'icona della barra di stato sono le due monete, senza anello. I pezzi del benvenuto si rigenerano: le due monete cadono insieme sull'anello, l'animazione non cambia. L'accento delle notifiche e i due badge dell'onboarding seguono le estremità scure delle due metà. `versionName` 2.3.7, `versionCode` 197.

**Decisioni:** nella barra di stato l'oggetto dell'app, nel launcher il marchio (scelta del committente per tutta la famiglia). Due monete invece di una perché una moneta con il bordo si leggeva come un bersaglio; la pila di monete, provata, sembrava l'icona del menu. Le monete cadono insieme e non una dopo l'altra: la moneta dietro porta il morso della fascia che la separa da quella davanti, e da sola si vedrebbe come una moneta morsicata.

**Problemi:** il taglio sottile alla seconda giunzione (220 gradi) non si è mai visto, né a colori né nell'icona a tema dove serve a tenere separate le due metà: il rettangolo era percorso nello stesso verso della tela, e con la regola nonzero di VectorDrawable un buco nello stesso verso si riempie. Ora `slit()` lo percorre al contrario.

**Verifica:** resa degli XML veri accanto alle altre tre app (cerchio, squircle, quadrato, 48 px, a tema chiaro e scuro, barra di stato a 24 px); simulazione di deuteranopia (Machado 2009) e contrasto WCAG dei badge; `./gradlew assembleDebug testDebugUnitTest lint detekt` con l'init script del mirror; screenshot del README rigenerati dove compare l'icona.

**Prossimo:** l'icona sul dispositivo con due launcher e a tema, e una notifica vera nella barra di stato.

---

## 2026-10-16 - Widget del mese e un solo widget di aggiunta

**Fatto:** Fase 45, ADR 54, emendamento dell'ADR 37. Due widget nuovi: "In parole" (il mese in una frase: quanto puoi ancora spendere e al giorno, le cifre del budget, i giorni rimasti, il prossimo addebito) e "Il mese" (l'anello della spesa sul budget mensile, con la banda del mese trascorso e la percentuale nel foro; senza budget una card che apre i budget). "Barra rapida" tolta: "Aggiunta rapida" a una riga disegna già la stessa barra, e le sue opzioni passano nel gruppo "Su una riga". Aggiornamento dei widget del mese solo se piazzati: segnale di invalidazione di Room sulle tabelle che leggono, tema, valuta, conversione e PIN, sveglia `RTC` non esatta poco dopo mezzanotte, broadcast esenti di ora, fuso e lingua, ridisegno alla fine del worker giornaliero. Con il blocco app nessun importo, più l'interruttore "Gli importi". `ACTION_OPEN_BUDGETS` per la card senza budget. Voci nelle Impostazioni per aggiungere i due widget alla home. `versionName` 2.3.6, `versionCode` 196.

**Decisioni:** l'anello è un `ProgressBar` con un `layer-list` di tre anelli tinti a bind time, così il `RemoteViews` non porta bitmap. Le righe dei widget del mese sono misurate con `StaticLayout` alla dimensione del testo corrente e tenute solo se stanno intere, in ordine di lettura: una stima a caratteri tagliava la frase in italiano o a testo 1,3. Il prossimo addebito viene dalle regole (la soglia dell'hub), non dai movimenti futuri inseriti a mano. La frase di "In parole" usa lo spendibile della Dashboard, l'anello la spesa sul budget: sono le due domande diverse delle due card della Dashboard.

**Problemi:** la prima versione delle righe tagliava testi a 1,15 e 1,3 e nelle card strette; `WidgetFitTest`, esteso ai due widget in sei situazioni, li ha trovati tutti. Il launcher sceglie il breakpoint più grande che sta nella card, quindi le righe venivano misurate su una colonna più stretta di quella vera: aggiunti breakpoint alle larghezze di riferimento (15 per l'anello, 13 per "In parole").

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` (con l'init script del mirror); `WidgetGallery` guardata in italiano e inglese; `widgets.png` rigenerato e guardato.

**Prossimo:** verifica su device: aggiornamento dopo un movimento, a mezzanotte e all'attivazione del PIN.

---

## 2026-10-16 - Impostazioni del widget: la grammatica di famiglia

**Fatto:** Fase 44. La schermata di impostazione dei widget (griglia e barra) segue ora quella delle altre app della famiglia. Ogni scelta si salva subito e ridisegna il widget; "Fatto" in fondo chiude e basta, via la freccia che scartava e il pulsante "Aggiorna il widget". Ordine: anteprima con i chip delle misure e la frase su cosa porta il widget a quella misura, Conto (primo, è la fonte dei dati), Sfondo e opacità, poi Parte da e Contenuto (griglia) o Pulsanti e Contenuto (barra). Righe con il pallino di scelta e interruttori a riga intera al posto di pulsanti segmentati e chip; gruppi su `surfaceContainerLow` a 24 dp senza bordo. I sei colori sono bersagli da 48 dp in una fila che va a capo (a 360 dp l'ultimo diventava un ovale). Nuovo "Ripristina questo widget" (tiene il conto). Titolo "Questo widget". Niente rotellina all'apertura. `versionName` 2.3.5, `versionCode` 195.

**Decisioni:** la pagina usa i componenti propri dei widget (`WidgetConfigKit.kt`) e non `SettingsGroup` di Saldo: la grammatica delle impostazioni di un widget è quella di famiglia, le Impostazioni dell'app restano le loro. L'opacità si scrive al rilascio del dito, non a ogni passo del cursore. Il reset non tocca il conto, come nelle altre app non tocca il luogo. `PreviewSize` sta in `WidgetLayout.kt` accanto a `WidgetSize` (detekt, `MatchingDeclarationName`).

**Problemi:** nessuno.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` (con l'init script del mirror); `widget-settings.png` rigenerato e guardato.

**Prossimo:** verifica su device delle scelte che arrivano al widget mentre la schermata è aperta.

---

## 2026-10-13 - Fix: il widget a griglia restava vuoto

**Fatto:** sul device del committente il widget a griglia mostrava solo il layout iniziale (tessere e selettore vuoti, terza riga tagliata) mentre la barra funzionava. Causa: dopo la proposta D della Fase 43 la griglia consegnava 21 misure in un solo `RemoteViews`, e la piattaforma ne accetta al massimo 16 (`MAX_INIT_VIEW_COUNT`, verificato nel `RemoteViews` di Android 15: oltre lancia "Too many RemoteViews in constructor"); il provider intercetta l'eccezione, quindi nessun crash e nessun widget. Ora la griglia schiacciata a una riga tiene solo l'altezza più bassa con le sue due larghezze: 15 misure, la barra resta a 8. Nuovo `WidgetSizeMapTest` (Robolectric): costruisce la mappa di ogni provider a testo 0,85, 1, 1,15, 1,3 e 2 e fallisce oltre 16 misure o su due misure uguali. `versionName` 2.3.4, `versionCode` 194. Branch `fix/widget-size-map`.

**Decisioni:** le altezze 64, 88 e 112 della riga singola servono solo a rendere quadrato il tasto dell'app su launcher con righe alte; per la griglia schiacciata (il caso dei widget piazzati prima che esistesse la barra) quel dettaglio vale meno del disegnarsi, e la barra lo conserva.

**Problemi:** i test della Fase 43 disegnavano una misura alla volta (`WidgetRenderer.render`) e non costruivano mai la mappa intera che riceve il launcher: il limite non era coperto da nessun test.

**Verifica:** `WidgetSizeMapTest` fallisce sul codice di `main` (21 misure) e passa con il fix; `./gradlew assembleDebug testDebugUnitTest lint detekt` (con l'init script del mirror). Screenshot del README invariati (disegnano una misura per forma, che non cambia).

**Prossimo:** verifica su device del widget a griglia dopo l'aggiornamento.

---

## 2026-10-13 - Widget: le card alte tengono dati, non aria

**Fatto:** applicate le quattro proposte del controllo delle card alte (Fase 43, approvate dal committente sulle anteprime). A: margine verticale della griglia da 8 a 6 dp e spazio fra le righe da 6 a 5, così le celle di riferimento (189, 293, 397 dp) contengono tutte le righe che hanno spazio per mostrare. B: griglia stretta fino a 8 righe. C: card da configurare con il contenuto in alto (al centro solo a una riga). D: barra con due larghezze per altezza, solo frecce dove le parole non stanno intere, soglia calcolata alla dimensione del testo; chiude il bug dei tasti "E"/"In" e toglie l'unica eccezione di `WidgetFitTest`. Screenshot del README rigenerati e guardati, guida utente aggiornata. `versionName` 2.3.3, `versionCode` 193.

**Decisioni:**

- **Soglia della barra al render**: i fornitori passano una funzione della `fontScale` invece di una lista fissa, perché il punto in cui "Expense" sta intero dipende dalla dimensione del testo; il renderer la risolve con la configurazione del render, come già il budget delle righe della griglia. Stesso limite dichiarato: un cambio della dimensione del testo vale dal redraw successivo.
- **Griglia larga a 5 righe**: contengono tutto il seed (17 categorie più "Apri Saldo"); oltre resta aria, perché non c'è altro di vero da mostrare.

**Problemi:** inizializzazione del file `WidgetLayout.kt`: `ActionSizes` leggeva una lista dichiarata più sotto e valeva null nei test; spostata sopra. Un giro di lint è fallito con un errore interno dell'analizzatore Kotlin su un test strumentato non toccato (`BalanceAdjustmentTest.kt`); al giro successivo è passato.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` (con l'init script del mirror); `WidgetFitTest` senza eccezioni a ogni misura di riferimento, in inglese e italiano, a testo 1, 1,15 e 1,3.

**Prossimo:** verifica su device.

---

## 2026-10-13 - Widget: la scala tipografica e l'angolo del launcher

**Fatto:** allineati i widget alla revisione dei widget di famiglia del 13 ottobre (Fase 43, emendamento dell'ADR 52). Scala tipografica di sei gradini in `WidgetType.kt`, rispecchiata nei dimen `widget_type_*` che ogni `textSize` dei layout dei widget e delle anteprime del picker nomina: nomi delle tessere da 12 a 13 sp, pulsanti della barra da 15 a 13, messaggio della card da configurare da 13 a 16; selettore (13) e badge del conto (11) erano già sulla scala. Angolo della card e dell'anteprima del picker dal raggio del launcher (`system_app_widget_background_radius`) invece dei 24 dp fissi. Righe della griglia larga a `wrap_content`. `WidgetTypeTest`, `WidgetFitTest`, `WidgetGallery` (su richiesta, `-PwidgetGallery`). Screenshot `widgets.png`, `widget-settings.png` e `quick-entry.png` rigenerati e guardati. `versionName` 2.3.2, `versionCode` 192.

**Decisioni:**

- **Barra a 13 e non a 16**: misurato nel font di sistema, "Expense" in grassetto a 16 sp (60 dp più icona) non entra nel pulsante della barra a tre colonne (83 dp); a 13 sì, anche con le righe più larghe del 5%. Le parole sono le stesse del selettore della griglia, già 13.
- **La riga di un nome resta 64 dp**: a 13 sp la riga costa 17,25 dp con il padding del font (18 nel budget), e lo spazio fra tessera e nome scende da 3 a 2 dp, così nessun breakpoint si muove.
- **Righe a `wrap_content`**: con il testo di sistema a 1,15 o 1,3 le righe fisse a 64 dp tagliavano il fondo dei nomi (difetto di prima, trovato da `WidgetFitTest`); il budget di `layoutFor` già scala con il font.
- **`WidgetFitTest` nella suite ordinaria**: avvia Robolectric anche in CI (prima lo faceva solo lo screenshot del README, su richiesta), perché è l'unico test che vede un testo tagliato in un `RemoteViews`.

**Problemi:** Robolectric (Android 15) risolve il raggio del launcher a 28 dp, quindi negli screenshot l'angolo è quello di Android 15 standard e non i 24 dp di Android 16. `WidgetFitTest` ha trovato un difetto già presente: i pulsanti della barra sotto le quattro colonne non hanno spazio per le parole ("E", "In"); registrato in "Bug conosciuti" e proposto al committente insieme al controllo delle card alte.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` (con l'init script del mirror); `WidgetFitTest` controllato anche al contrario, rimettendo le righe a 64 dp fissi: fallisce.

**Prossimo:** decisione del committente sulle proposte (card alte, barra stretta); verifica su device.

---

## 2026-10-10 - La famiglia: Tempo nel README, nessuna app sorella nella guida e nel codice

**Fatto:** Tempo 1.0.0 è uscito ([fiorenzobrioni/tempo](https://github.com/fiorenzobrioni/tempo)), quarta app della famiglia: il `README.md` lo nomina in "The family" (quattro app, non più tre). Dalla guida nell'app (`guide_quick_widget_body`, in inglese e in italiano) e dalla guida utente (`docs/guida-utente/aggiunta-rapida.md`) è tolto ogni riferimento alle app sorelle: il widget si descrive da solo, una card chiara, scura, come il telefono o in uno dei sei colori. Dal codice (commenti Kotlin e XML, test, `tools/draw_launcher_icon.py`) sono tolti i nomi di Chiaro e Passo e "la famiglia": ogni commento tiene la sua ragione, con il rimando all'ADR 52 o 53 dove serve. Le icone rigenerate dallo script cambiano solo nel commento d'intestazione. `versionName` 2.3.1, `versionCode` 191.

**Decisioni:** le app della famiglia si nominano solo nel `README.md` (sezione "The family") e nella documentazione di progetto (PLANNING, devlog), mai nella guida né nel codice (committente, 10 ott 2026). I nomi dei test sul colore predefinito del widget cambiano di conseguenza.

---

## 2026-10-01 - Release 2.3.0: versione e note di rilascio

**Fatto:** `versionName` 2.3.0, `versionCode` 190. Note di rilascio in `docs/release-notes/v2.3.0.md`, in inglese (prima release con le note in inglese, come i CHANGELOG di Chiaro e Passo). Schema delle build di test in `CLAUDE.md` portato a `2.3.<incremento>`.

**Decisioni:**

- **2.3.0 e non 2.2.1**: dalla 2.2.0 ci sono funzionalità nuove (Fase 39, Fasi 41 e 42) oltre ai fix della Fase 38, quindi un salto di minor per SemVer; i nomi 2.2.1-2.2.9 erano già stati usati dalle build di test.
- **Note brevi**, in punti di una riga, come i README della famiglia: cosa c'è di nuovo, cosa cambia, cosa è corretto, come installare e verificare.
- **Migration 4-5 prima del tag**: la 2.3.0 è la prima release con lo schema v5 (`isPaused` sulle regole ricorrenti), e l'ADR 26 chiede i test strumentati prima di pubblicare un cambio di schema. Lanciato il workflow "Instrumented tests" sul branch della release.

**Verifica:** estrazione dei link delle note verificata con le sostituzioni del workflow di release (nessun link relativo superstite). Workflow "Instrumented tests" (emulatore API 34, suite completa, migration 4-5 compresa) verde sul commit della release ([run 36837223184](https://github.com/fiorenzobrioni/saldo/actions/runs/36837223184)); CI del push verde.

---

## 2026-10-01 - README e screenshot in inglese

**Fatto:** il `README.md` di root tradotto in inglese, con la stessa struttura della voce precedente; gli screenshot del README rigenerati in inglese. `ReadmeScreenshots` gira ora con `en-GB` (qualifier e `Locale.UK`) e `SampleLedger` ha descrizioni, conti e regole in inglese (Rent, Salary, Current account, ...); i nomi dei negozi e dei locali restano quelli, gli importi restano in euro. Aggiornate le istruzioni: `CLAUDE.md` (README e screenshot in inglese, note di rilascio in inglese dalla 2.3.0) e `docs/CLAUDE.md` (le due eccezioni alla lingua italiana).

**Decisioni:**

- **README in inglese** (committente): uniforme con Chiaro e Passo. Saldo non ha nulla di specifico per l'Italia: le risorse di base sono inglesi, la valuta principale è qualsiasi valuta ISO, i tassi BCE coprono una trentina di valute. Limiti noti, non bloccanti: l'inserimento testuale e il riconoscimento automatico del CSV capiscono italiano e inglese.
- **`en-GB` con euro**, come le schermate di Chiaro: un utente europeo, orari a 24 ore. I termini del README seguono le stringhe inglesi dell'app (Transactions, Safe to spend today, Credits and debts, Recurring transactions).
- **Restano in italiano** VISION, PLANNING, devlog e guida utente; il README lo dichiara accanto ai link. Le note di rilascio già pubblicate non si traducono.

**Verifica:** `./gradlew testDebugUnitTest -PupdateScreenshots --tests "*.ReadmeScreenshots"` (con lo script del mirror), undici immagini rigenerate e guardate prima del commit.

---

## 2026-10-01 - README nella struttura comune della famiglia

**Fatto:** il `README.md` riscritto sulla struttura condivisa con Chiaro e Passo, in vista della release 2.3.0: intestazione con gli stessi badge e il link al download, "Cos'è Saldo", le schermate in una tabella a tre colonne con didascalie di una riga, le funzionalità in punti di una riga (il dettaglio resta in `docs/guida-utente/`), principi, installazione con checksum, impronta del certificato e aggiornamenti, roadmap, build, stack, struttura, documentazione, la famiglia, licenza. `release.yml` pubblica anche `saldo-vX.Y.Z.apk.sha256`.

**Decisioni:**

- **Punti brevi** (richiesta del committente): le descrizioni lunghe scoraggiavano la lettura; ogni funzione ha la sua pagina nella guida utente.
- **Il README resta in italiano**, come il resto della documentazione di Saldo; Chiaro e Passo restano in inglese.
- **Impronta del certificato** letta dall'APK della 2.2.0 con `apksigner verify --print-certs`. Corretto il nome del file da scaricare, che il README dava come `saldo-<versione>-release.apk` mentre il workflow pubblica `saldo-vX.Y.Z.apk`.

**Verifica:** solo documentazione e workflow di release; link relativi e immagini del README controllati sul repository.

---

## 2026-09-26 - Fase 42: frequenza quadrimestrale e otto icone nuove

**Fatto:** versione 2.2.9 (`versionCode` 189).

- Frequenza quadrimestrale per le ricorrenze: `RecurrenceFrequency.FOUR_MONTHLY` (passo di 4 mesi in `RecurrenceCalculator.stepMonths`, 3 occorrenze l'anno in `occurrencesPerYear`), etichetta IT/EN, compare nel menu della frequenza fra trimestrale e semestrale. Guida utente aggiornata.
- Otto icone aggiunte al set di `CategoryVisuals`, subito dopo quelle delle utenze esistenti (telefono, wifi, cloud): `electric_bolt` (elettricità), `local_fire_department` (gas), `water_drop` (acqua), `recycling` (rifiuti), `shield` (assicurazione), `train` (abbonamento ai trasporti), `newspaper` (giornali e riviste), `medication` (farmaci).

**Decisioni:**

- **Nessuna migration.** La frequenza è persistita come nome dell'enum (converter Room e backup), quindi un valore in più non cambia lo schema. Un backup con una regola quadrimestrale non si ripristina su una versione precedente alla 2.2.9, che non conosce il valore: il formato resta alla versione 1 perché l'aggiunta non rompe la lettura dei file esistenti.
- **Il set di icone è uno solo**: l'editor delle ricorrenze usa lo stesso di categorie e obiettivi di risparmio, quindi le icone nuove compaiono anche lì. Per il gas la fiamma (`local_fire_department`): l'icona `gas_meter` di Material Symbols non esiste nella libreria `material-icons-extended` del progetto.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` verde; test nuovi in `RecurrenceCalculatorTest` (passo quadrimestrale con clamp dei mesi corti, equivalente mensile); `CategoryIconStructureTest` passa sulle otto icone nuove (disegnabili dal renderer del widget). Nessuno screenshot del README mostra la griglia delle icone o il menu della frequenza. Nessun device.

---

## 2026-09-26 - Fase 41: la nuova icona dell'app

**Fatto:** l'icona scelta fra le proposte (variante D3, ADR 53) è applicata, versione 2.2.8 (`versionCode` 188). L'anello di Chiaro sul fondo caldo `#F7F4EE`, diviso in due metà (entrate in verde acqua sopra, uscite in rosso mattone tenue sotto), interrotto da una moneta ambra in basso a destra e da un taglio sottile alla seconda giunzione. Lo disegna `tools/draw_launcher_icon.py`, che scrive primo piano e strato monocromatico dell'icona adattiva, i due pezzi dell'animazione del benvenuto (`ic_app_icon_ring`, `ic_app_icon_coin`) e l'icona di stato `ic_stat_saldo`; i tre pezzi del portafoglio sono stati cancellati. L'accento delle notifiche passa al verde acqua scuro `#12807D`, i badge dell'onboarding prendono i colori delle due metà, e l'animazione del benvenuto è rifatta: l'anello entra con un quarto di giro e la moneta cade nel suo spazio con un piccolo rimbalzo (niente movimento con le animazioni di sistema spente).

**Decisioni:**

- **Il percorso di scelta.** Quattro proposte (A anello verde acqua, B anello blu, C entrate e uscite, D budget), poi varianti della C: verde e rosso puri collassano sullo stesso oliva nella simulazione di deuteranopia e mezza icona rossa si legge "in rosso"; il pesca non è piaciuto al committente; fra rosso tenue, rosa antico e mattone ha scelto il mattone, che si lega all'ambra della moneta e resta distinto dal verde acqua anche in scala di grigi meglio delle altre due.
- **Il taglio alla seconda giunzione** esiste per l'icona a tema: senza colori le due metà diventerebbero un anello solo.
- **Script e non XML a mano**, come in Passo: le sei geometrie condivise (anello, moneta, spazio, taglio) vivono in un posto solo e i cinque file restano allineati per costruzione.

**Verifica:** i cinque file generati renderizzati e controllati (primo piano, monocromatico, i due pezzi sovrapposti, icona di stato); `widgets.png` e `quick-entry.png` rigenerati per il nuovo segno sul pulsante dell'app del widget; `./gradlew assembleDebug testDebugUnitTest lint detekt` verde. Nessun device.

**Prossimo:** verifica su device dell'icona su più launcher, come icona a tema, e dell'animazione del benvenuto.

---

## 2026-09-25 - Fase 41: widget, notifiche e guida nello stile di Chiaro e Passo

**Fatto:** Saldo veste widget e notifiche come le app sorelle e ha una guida nell'app nella loro forma (ADR 52), versione 2.2.7 (`versionCode` 187).

- Widget: la card di Chiaro (angolo 24 dp, 14 dp di margine laterale), sfondo chiaro, scuro, come il telefono o uno dei sei colori di Chiaro, opacità a passi del 5%, regola degli inchiostri pura (`WidgetInk.kt`). Default la card blu piena. Le icone delle categorie su un colore sono schiarite del 40% verso il bianco.
- Impostazioni del widget nei gruppi di Chiaro e Passo: in cima il widget vero (il `RemoteViews` di `WidgetRenderer` applicato in un `AndroidView`, con i tocchi assorbiti), poi Sfondo (quattro righe con campione, sei colori, opacità) e Contenuto. Il mock Compose dell'anteprima è sparito.
- Anteprime del picker sulla card blu con inchiostri bianchi, come quelle di Chiaro e Passo; la variante `values-night` dei colori delle anteprime è stata rimossa.
- Notifiche: small icon `ic_stat_saldo` (il portafoglio dell'icona), accento `notification_accent` (il blu dell'icona), frase nella notifica chiusa e storia in quella aperta (`SaldoNotifications`), ore di quiete 22-7. Ricorrenze, rinnovi e scadenze elencano i movimenti con importo e giorno (al massimo cinque righe, poi "e altri N"); gli estratti dicono ciclo e scadenza del pagamento; il backup dice la data dell'ultimo. I budget hanno un corpo espanso con una barra per budget (quattro al massimo) e la banda del mese trascorso come secondary progress, più quanto resta e a che ritmo al giorno (`BudgetMonth`).
- Guida: `GuideScreen` su `GuideRoute`, card in cima alle Impostazioni, dieci capitoli con la prosa di Chiaro e due esempi disegnati dai componenti dell'app (tre movimenti, una barra di budget).
- Screenshot: `widgets.png` e `quick-entry.png` rigenerati, `widget-settings.png` e `guide.png` aggiunti; README, guida utente (aggiunta rapida) e PLANNING aggiornati.
- Proposte per un'icona dell'app omogenea con Chiaro e Passo, presentate al committente e non applicate.

**Decisioni:**

- **Opacità senza listener.** La Fase 37 aveva tolto lo slider perché un widget trasparente chiedeva un listener sullo sfondo del telefono. Qui il suggerimento dello sfondo si legge solo al render e solo quando serve (sotto il 50% su "come il telefono" o su un colore): l'ADR 37 resta intatto e un widget trasparente aggiorna l'inchiostro al redraw successivo, compromesso scritto nell'ADR 52 e nella guida utente.
- **Colore opaco più image alpha** al posto del pre-blend: il pre-blend componeva sopra uno sfondo noto, cosa impossibile con una card trasparente. `setColorFilter` riceve il colore opaco, `setImageAlpha` la trasparenza.
- **Chiave dell'aspetto riusata** per lo sfondo: SYSTEM, LIGHT e DARK hanno lo stesso significato, quindi un widget configurato mantiene la scelta; uno mai configurato passa alla card blu.
- **"Come il telefono" segue il telefono**, non il tema dell'app: il widget vive sulla home.
- **Margine verticale della griglia a 8 dp**: 14 dp come Chiaro faceva uscire la riga delle tessere dall'altezza minima della griglia (120 dp), `WidgetLayoutTest` lo ha segnalato.

**Problemi:**

- Il colore segnaposto delle forme tinte era traslucido: `SRC_ATOP` moltiplica la tinta per l'alpha della forma, quindi pillola e tessere uscivano sbiadite anche dopo il bind. Il segnaposto ora è opaco.
- Nel layout espanso del budget le righe incluse con `<include>` avrebbero condiviso gli id: ogni riga è un `RemoteViews` annidato aggiunto con `addView`. Verificato con un test Robolectric temporaneo che la vista si applica (tint list e secondary progress sono metodi remotabili) e sta sotto i 256 dp (154 dp per un budget con la sua storia).
- Detekt: nome del file del colore (`WidgetCardColor.kt`) e due righe lunghe. Lint: due stringhe della guida con "80%" letterale, marcate `formatted="false"`.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt` verde; test nuovi `WidgetInkTest`, `WidgetPaletteTest`, `WidgetPreviewColorsTest`, `BudgetMonthTest`, `QuickAddWidgetPrefsTest` aggiornato. Screenshot rigenerati e guardati uno per uno. Eseguito nel sandbox cloud, nessun device: resta aperta la verifica su telefono (Fase 41).

**Prossimo:** verifica su device di widget (chiaro, scuro, trasparente, due launcher), notifiche espanse e guida; scelta dell'icona fra le proposte.

---

## 2026-09-25 - Fase 40: screenshot del README generati dai test

**Fatto:** la classe `ReadmeScreenshots` (test JVM su Robolectric con Hilt) disegna l'app vera su un registro d'esempio realistico e salva nove PNG in `docs/screenshots/`: Dashboard (vista iniziale, card sotto il saldo, tema scuro), Movimenti, Statistiche, Ricorrenze, Tassi di cambio, i due widget sulla home e l'inserimento rapido. Il README mostra i nuovi PNG in una tabella 3x3; i sei JPG presi dal telefono, fermi alla release pubblicata, sono stati cancellati. Regola permanente nel CLAUDE.md. Dipendenze nuove di solo test, approvate dall'utente: Robolectric 4.17, `hilt-android-testing`, Compose UI Test sul source set JVM, `junit-vintage-engine`. Nessun file di `app/src/main` toccato, nessun bump di versione (l'APK non cambia).

**Decisioni:**

- **App vera, non schermate isolate (ADR 51).** Le schermate di Saldo leggono il proprio ViewModel via Hilt, quindi il test rende `SaldoApp` (o la singola schermata spinta sopra una tab) con un grafo Hilt di test invece di passare uno stato inventato come fa Passo. Sono sostituiti solo database (in memoria, col seed delle categorie localizzate), orologio (fisso su giovedì 24 settembre 2026, 18:40) e file delle preferenze (uno nuovo per test: il delegate `preferencesDataStore` è un singleton di processo).
- **Dati prodotti dal codice dell'app.** `SampleLedger` scrive con i repository; le ricorrenze le genera `GenerateRecurringMovementsUseCase` e i pagamenti della carta (auto-post) `ProcessDueCreditCardStatementsUseCase`, come all'avvio dell'app. Le spese piccole e l'andamento dei tassi vengono da un `Random` con seed fisso: stesso registro a ogni run. Un conto in sterline ("Conto UK") mette in scena la multi-valuta: popola "Le tue valute" nei Tassi di cambio e porta il saldo totale in Dashboard a un valore stimato "≈".
- **Widget dalle `RemoteViews` vere.** `WidgetRenderer.render` (visibile al test, stesso modulo) con i dati di `QuickAddWidgetDataLoader`, applicato dentro un `AndroidView` su uno sfondo sfumato: è il layout che riceve il launcher, non l'anteprima Compose della configurazione.
- **Solo su richiesta.** Senza `-PupdateScreenshots` il `Test` di Gradle esclude la classe (`filter.excludeTestsMatching`), non si limita a saltarla: così la CI non scarica né avvia Robolectric.
- **Cattura a mano.** `captureToImage()` aspetta un frame hardware che Robolectric non consegna alla finestra della `HiltTestActivity`; il test disegna con `View.draw` le root view di tutte le finestre del processo (lette da `WindowManagerGlobal`), che include la bottom sheet dell'inserimento rapido.

**Problemi:**

- Robolectric con l'immagine SDK 36 accede a interni del JDK che Java 21 tiene chiusi (`jdk.internal.access`): fissato a SDK 35 come in Passo.
- La `HiltTestActivity` sta nei sorgenti di test e il manifest dell'app non la dichiara: la registra una rule nel package manager di Robolectric, col flag di accelerazione hardware e il tema dell'app.
- I tasti del tastierino si distinguono dal campo importo, che mostra le stesse cifre, escludendo il nodo con la descrizione "Importo" (la virgola ha una descrizione propria, quindi non basta escludere ogni nodo descritto).
- Maven Central risponde 429 dal sandbox cloud, anche per il download a runtime di `android-all` da parte di Robolectric: aggiunto `gradle/google-maven-mirror.init.gradle.kts` (opt-in, copiato da Passo).

**Verifica:** `./gradlew testDebugUnitTest -PupdateScreenshots --tests "*.ReadmeScreenshots"` genera i nove PNG, identici byte per byte fra due run; immagini controllate una per una. `./gradlew assembleDebug testDebugUnitTest lint detekt` verde, con la classe esclusa dal run e le immagini non toccate. Eseguito nel sandbox cloud, nessun device.

**Prossimo:** nessun passo aperto nella fase; le schermate nuove delle fasi future aggiungono il proprio screenshot secondo la regola del CLAUDE.md.

---

## 2026-09-05 - Fase 39: dettaglio del conto, duplica, pausa, promemoria di backup, mappatura CSV

**Fatto:** le cinque funzionalità della Fase 39, una per commit e per versione (2.2.2-2.2.6, `versionCode` 182-186), sul branch `claude/fase-39` nato da `claude/review-2026-09-fixes` (PR #87, mergiata il 5 settembre 2026 insieme alla PR #88 di questa fase). F1: schermata di dettaglio del conto (`AccountDetailRoute`), destinazione di ogni tap su un conto: intestazione con saldo, controvalore e andamento a 30 giorni (`ObserveAccountBalanceHistoryUseCase` su due query per conto in `AccountDao`), extra per tipo (estratto carta, prestito, obiettivo), movimenti un mese alla volta, azioni sul conto (rettifica, archivia, elimina, estratto) spostate qui dalla lista Conti. F2: "Duplica" dall'editor e dal menu a pressione prolungata sulle righe del registro e del dettaglio, con `TransactionEditorRoute(duplicateOfId)` che precompila e data ad adesso. F3: `isPaused` su `recurring_rules` (schema v5, `MIGRATION_4_5`), interruttore nell'editor e menu nell'hub, ripresa senza recupero (ADR 50). F4: promemoria di backup opt-in con intervallo 7/14/30 giorni, `CheckBackupReminderUseCase` nel worker giornaliero, canale dedicato, tap sulla notifica che apre la schermata Backup. F5: mappatura manuale delle colonne CSV con separatore decimale, anteprima delle prime righe, salvataggio per nome e riapplicazione automatica alla stessa intestazione, elenco in Impostazioni > Dati, mappature nel backup delle impostazioni.

**Decisioni:**

- **F1 (ADR 49).** Il dettaglio è l'unica destinazione del tap su un conto; la lista Conti perde sheet e dialoghi e tiene riordino e CTA dell'estratto. La storia del saldo è una camminata per conto senza filtri di inclusione né conversione: il conto ha una valuta sola e la sua storia vale anche se è fuori dal totale. Le query stanno in `AccountDao` perché `TransactionDao` è al limite di `LargeClass`.
- **F2.** La copia non porta nulla che appartenga all'originale (regola, occorrenza, stato pending, promemoria, watermark); un conto archiviato cade sulla catena di default e un banner lo dice; le rettifiche non si duplicano. La baseline delle modifiche si cattura dopo il prefill, così uscire senza toccare nulla non chiede conferma.
- **F3 (ADR 50).** La pausa è "non addebitarmi per un po'", non "addebitami dopo": alla ripresa il watermark va al giorno prima se è più indietro, e le occorrenze cadute nella pausa non si recuperano. `runsInMonthOf` falso in pausa copre totali, card Ricorrenti, risparmio pianificato e rate del prestito per costruzione; i consumer che non passano da lì (catch-up, spendibile, previsione, prossimo addebito, radar) escludono esplicitamente. Ripresa da hub e da editor attraverso lo stesso `SetRecurringRulePausedUseCase`. Il rilevamento delle ricorrenze considera coperta una regola esistente anche se in pausa.
- **F4.** La scadenza corrente è l'ultimo multiplo dell'intervallo dall'ultimo backup e il watermark è il giorno della notifica: una scadenza si annuncia una volta, la successiva il suo giorno, quindi un promemoria ignorato si ripete a ogni intervallo e non ogni giorno, e un nuovo backup riarma da solo. Senza alcun backup l'ancora è il promemoria precedente. Il watermark non viaggia nel backup (è un fatto di questa installazione), le due preferenze sì. Nessun promemoria senza conti: senza un conto non c'è nulla da proteggere.
- **F5.** Lo store delle mappature sta in `core/common/prefs` e salva i campi per nome, non per enum: un campo sconosciuto viene scartato in lettura e non spezza la lista né il ripristino. Il separatore forzato entra nell'analisi come parametro e prevale su file e lingua. L'intestazione si confronta senza maiuscole e spazi, ignorando le celle vuote finali. Il "formato non riconosciuto" resta solo per i file senza righe: un'intestazione ignota apre la mappatura invece di fermare l'import.

**Problemi:**

- Il parametro di default `today = LocalDate.now(clock)` degli use case va evitato quando il chiamante è testato con un mock: `invoke$default` legge il `clock` del mock (null) e va in NPE dentro `suspendRunCatching`, che lo inghiotte, e il test vede solo un evento di errore. I ViewModel passano `today` esplicitamente (estratto carta e pausa).
- `hasUnsavedChanges` dell'editor delle regole è uno StateFlow `WhileSubscribed`: nei test si osserva con Turbine, `.value` resta all'iniziale.
- Collisione di id di notifica preesistente: il promemoria dei movimenti futuri (1004) condivideva l'id con l'avviso di soglia del budget, quindi nello stesso giorno uno sostituiva l'altro in silenzio. Spostato a 1008; il promemoria di backup usa 1009.
- Detekt: `ReturnCount` sull'use case del promemoria (riscritto con un helper per la scadenza), `MatchingDeclarationName` per una data class in un file di sole funzioni (spostata nei modelli dell'import), `MaxLineLength` in tre punti.
- Una costante top-level inserita fra `@HiltViewModel` e `@Suppress` ha catturato la prima annotazione: quando si inserisce codice prima di una classe annotata bisogna guardare tutte le righe di annotazione, non solo l'ultima.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` verdi a ogni commit; 1038 unit test in 110 classi. Test nuovi: storia del saldo per conto, ViewModel del dettaglio, duplica (campi copiati e non copiati, data e ora di adesso, baseline pulita, conto archiviato), pausa (generazione saltata, ripresa da use case, editor e helper di dominio, hub, spendibile, previsione, radar, round-trip mapper e backup), promemoria di backup (dieci casi fra intervallo, watermark e riarmo), mappature CSV (suggerimenti parziali, ricostruzione da nomi, separatore forzato, store, backup con sanificazione). Nessun test strumentato nuovo: la migration 4-5 è coperta dai test generici della catena (`MigrationChainTest`), da eseguire col workflow `instrumented-tests.yml`. Collaudo su device della 2.2.6 il 5 settembre 2026, sull'intera checklist della PR #88 (dettaglio del conto, duplica da riga e da editor, pausa e ripresa di una regola arretrata, promemoria di backup con tap sulla notifica, import di un CSV bancario con mappatura salvata e riapplicata): nessun problema.

**Prossimo:** run del workflow strumentato `instrumented-tests.yml` per la migration 4-5 e per le due classi DAO aggiornate nella Fase 38; eventuale release minor con il flusso consueto (note in `docs/release-notes/`, bump di versione, merge, tag).

---

## 2026-09-05 - Review completa: fix ai calcoli, documentazione allineata, due fasi nuove

**Fatto:** review statica completa dell'app alla 2.2.0 su quattro assi (calcoli sugli importi, UI/UX Material 3, widget, funzionalità), documento in `docs/review-completa-2026-09-05.md`, seguita dalla correzione di tutto quanto rilevato in un unico giro (Fase 38 di PLANNING, versione 2.2.1, `versionCode` 181). I quattro bug con peso reale: la finestra mensile chiudeva a fine mese, quindi un movimento confermato con data futura entrava subito nella card Mese, nei budget, nello Spendibile e nelle notifiche di soglia, contro quanto promesso da README, guida e Fase 13 (B1); le query per categoria sommavano anche le entrate ordinarie, e in una categoria "entrambi" le entrate compensavano le spese nell'anello e nel recap (B2); l'import CSV leggeva `1,234` e `2.500` come 1,23 e 2,50 (B3); l'estratto della carta ignorava i trasferimenti ricevuti, quindi un pagamento fatto a mano prima della scadenza veniva addebitato una seconda volta (B4). Più tre minori (media giornaliera della previsione sui conti esclusi dal totale, data di estinzione del prestito ancorata a oggi, codice morto), il tastierino compatto sotto i 48dp, e la documentazione: README con installazione e build ancora a "APK di debug creato a mano", CLAUDE.md con lo schema di versione fermo alla 2.1, nessuna pagina della guida sulle carte di credito. Le proposte di funzionalità sono la Fase 39 (dettaglio del conto, duplica movimento, pausa di una regola, promemoria di backup, mappatura manuale delle colonne CSV); layout adattivo e collaudo dei widget sul launcher sono entrati nella Fase 35.

**Decisioni:**

- **B1 corretto nel codice, non nella documentazione.** La promessa "un movimento futuro non tocca nulla di oggi fino al suo giorno" era scritta in tre posti e ha una ragione di prodotto (la card Oggi la rispettava già, la card Mese no: due regole diverse a due dita di distanza). Le finestre mensili chiudono a `todayEnd`; lo Spendibile, che deve comunque vedere quel denaro come impegnato, guadagna la voce "Datati più avanti nel mese" accanto alle occorrenze pending, con la propria riga nel dettaglio. Le Statistiche del mese e dell'anno in corso si fermano a oggi per la stessa ragione. Il test DAO che "verificava" la promessa passava alla query una finestra propria chiusa a `today + 1`: ora legge le finestre da `DashboardWindows`, così una deriva futura fallisce lì.
- **B4 come ridefinizione del dovuto, non come caso speciale.** Il dovuto di un ciclo è il debito outstanding alla sua chiusura (saldo iniziale, movimenti propri fino alla chiusura, ogni trasferimento ricevuto, quando che sia datato) attribuito ai cicli dovuti dal più vecchio. Ne seguono senza codice dedicato il pagamento parziale a mano (l'app addebita il resto), l'estratto coperto per intero (consumato senza trasferimento), il credito riportato al ciclo successivo e l'attribuzione corretta con più cicli arretrati. La Fase 27 (pagamento parziale programmato) resta da valutare ma parte da qui.
- **B3 con l'inferenza per file e la lingua come tie-break**, lo stesso criterio dell'ADR 42 per la quick entry: una cella con entrambi i separatori, o con una o due cifre dopo un separatore singolo, settla la convenzione per tutto il file; solo `x,xxx` e interi non decidono e allora decide il separatore decimale del telefono. Evidenze in conflitto lasciano la decisione alla lingua invece di tirare a indovinare per cella. L'overload a un argomento di `parseAmount` conserva l'euristica storica per non toccare i test esistenti.
- **B6 (cassa contro statistiche) documentato, non allineato**: le card Oggi/Mese restano cifre di cassa. La sezione nuova della guida e una frase nel README dicono all'utente perché la card Mese e il mese nelle Statistiche divergono con un rimborso o un prestito.
- **Fase 38 e 39 separate**: i fix sono lavoro fatto, le funzionalità sono da decidere. Le due proposte della review già coperte dai fix (estratto con pagamenti manuali, futuri nello Spendibile) non sono state ripetute nella Fase 39.

**Problemi:** i test strumentati aggiornati (`TransactionDaoUpcomingTest` con le finestre di produzione e la colonna mensile della Dashboard, `SaldoDatabaseTest` con la categoria `BOTH`) compilano ma non sono stati eseguiti: nessun device o emulatore in locale, vanno lanciati col workflow `instrumented-tests.yml`. Room rifiuta i parametri di query non usati, quindi `monthEnd` è uscito dalle firme delle due query della Dashboard invece di restare inerte.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` verdi, `compileDebugAndroidTestKotlin` verde. Unit test nuovi: spend leg che chiude a `todayEnd`, movimento futuro come impegnato (dentro e fuori dal mese, su conto escluso dal budget), pagamento manuale parziale e totale sull'estratto, credito riportato, attribuzione fra due cicli, inferenza della convenzione decimale (evidenze, conflitti, fallback alla lingua, importo ricevuto), periodo corrente delle Statistiche fermo a oggi, data di estinzione dalla prossima rata.

**Prossimo:** run del workflow strumentato sulle due classi aggiornate. Il giro su device della 2.2.1 (Dashboard con un movimento futuro nel mese e dettaglio dello Spendibile, Statistiche ferme a oggi e categoria "entrambi", pagamento manuale della carta prima della scadenza, CSV con importi `1,234`) è stato fatto il 5 settembre 2026 senza problemi, prima di avviare la Fase 39.

---

## 2026-08-19 - Widget home riscritti su RemoteViews, Glance fuori

**Fatto:** review completa dei widget di Saldo messi a confronto con quello di tweather, l'app sorella, seguita dalla riscrittura del livello di rendering. I due `GlanceAppWidgetReceiver` diventano due `AppWidgetProvider` classici (`QuickAddWidgetProvider`, `QuickBarWidgetProvider`) su una base comune `SaldoWidgetProvider`, che registra nei hook cosa serve e fa il lavoro sospeso una volta sola in `onReceive` (`goAsync()` si consuma una volta, e `ACTION_APPWIDGET_ENABLE_AND_UPDATE` arriva a due hook insieme). `WidgetRenderer` costruisce la sizes map API 31+, `WidgetConfigStore` tiene lo stato per istanza in un unico file chiavato per `appWidgetId`, `WidgetUpdater` fa il push. Comportamento e configurazione non cambiano: cambiano il costo di un refresh, cosa arriva al launcher e come si presenta il widget nel picker. Versione 2.0.6 (`versionCode` 178). Fase 37 e ADR 46 in PLANNING.

**Decisioni:**

- **Perche via da Glance.** Non per gusto: una sessione Glance compone e reagisce *solo al proprio stato*, quindi per far ridisegnare un widget bisognava muovere un contatore `revision` dentro quello stato. Una scrittura DataStore per widget per ogni refresh, per dati che la composizione stava per rileggere comunque. Con `RemoteViews` il push non ha bisogno di quella spinta: il contatore e sparito e un refresh e una lettura piu un render. L'ADR 37 dichiara il livello raggiunto un tetto e non un traguardo, e questa e la discesa che permette.
- **Il resize resta dove stava.** La sizes map e l'equivalente esatto di `SizeMode.Responsive`: un layout pre-renderizzato per breakpoint in un solo update, quindi il launcher continua a scegliere da solo, nel suo processo. `onAppWidgetOptionsChanged` resta vuoto di proposito, e il commento lo dice: rispondere da qui e la strada che con `SizeMode.Exact` arrivava secondi in ritardo. Il risultato e lo stesso di prima, il lavoro per produrlo passa da 14 composizioni Compose a 14 build di `RemoteViews`.
- **Il giorno/notte resta risolto dal launcher.** Ogni colore viaggia come coppia via `setColorInt`, che e l'equivalente `RemoteViews` del `DayNightColorProvider` di Glance. Un'apparenza forzata dall'utente si esprime mandando lo stesso valore su entrambi i rami: il launcher puo girare quanto vuole, la scelta vince.
- **Geometria intatta e ancora testabile su JVM.** `WidgetLayout` conserva l'aritmetica delle righe e i breakpoint alla lettera, ma su un `WidgetSize` proprio invece di `DpSize`. Il tentativo di usare `android.util.SizeF`, che e cio con cui la sizes map e poi chiavata, ha fatto fallire tutti i 16 test della classe: e uno stub non mockato nei test JVM. La conversione avvenuta al confine nel renderer.
- **Cosa non si copia da tweather.** Il suo widget e passivo sul rendering (nessun `updatePeriodMillis`, redraw solo quando un fetch committa) ma tiene vivo un job periodico di rete finche e piazzato, perche mostra dati che invecchiano. Qui non esiste niente che invecchi e l'ADR 37 lo vieta: si adotta il modello di rendering, non quello di aggiornamento. Verificato leggendo `AlertScheduler.shouldRun`, dove `hasWidgets` e un motivo sufficiente per enqueue del periodico.

**Problemi:**

- **Le velature uscivano pastello slavate.** `setColorFilter` e l'unica tinta che un `RemoteViews` puo applicare, e un `ImageView` la esegue in SRC_ATOP: un colore che porta ancora alpha viene composto sulla *forma* che sta tintando, non sul widget dietro. Risolto pre-fondendo le velature sul colore del container, opache, in `WidgetPalette`. L'aritmetica e scritta a mano con interi invece di `ColorUtils.compositeColors`, che tocca `android.graphics.Color` a ogni canale ed e quindi un altro stub fuori dal device: cosi l'unico pezzo di aritmetica dei colori del widget resta asseribile su JVM (`WashOverTest`).
- **Due difetti silenziosi trovati durante la review, mai gestiti prima.** `onDeleted` non c'era: un widget rimosso lasciava le sue impostazioni nello store per sempre. `onRestored` non c'era: un ripristino assegna id nuovi, quindi un widget ripristinato poteva ereditare il record di un id riusato e mettersi ad addebitare su un altro conto senza dare un segnale. Entrambi ora gestiti, e il remap gira prima di qualunque render perche RESTORED e seguito da `onUpdate` nello stesso broadcast.
- **Le impostazioni dei widget gia piazzati.** Glance teneva un file di preferenze per widget, `appWidgetId` nel nome e le stesse chiavi senza suffisso. `WidgetConfigStore` le importa una volta per istanza da quel percorso e cancella il file subito dopo, perche DataStore rifiuta una seconda istanza su un file gia attivo nel processo. Tutto avvolto: un widget le cui impostazioni non si recuperano ricade sui default, che e un widget funzionante.
- **Le anteprime del picker.** Erano otto rettangoli arrotondati vuoti e si leggevano come un widget ancora in caricamento. Ora disegnano i layout veri, con le prime sette categorie del seed nei loro colori, icone e nomi. Le icone sono state esportate dagli `ImageVector` dell'app con un test usa-e-getta che ne stampa il path data, non ridisegnate a mano: copiarle a occhio e il modo per farle divergere dal widget al primo aggiornamento del set. Restano sole risorse, come impone l'ADR 37b.
- **Il lampeggio bianco al piazzamento.** L'`initialLayout` viene inflato grezzo, prima del primo bind, quindi mostra cio che l'XML cuoce. Le forme ora cuociono un placeholder neutro (il colore cotto e irrilevante a bind time: SRC_ATOP lo scarta e tiene solo l'alpha) e il container ha una variante `drawable-night`, che il launcher risolve sulla propria configurazione. Il momento prima del bind si legge come un widget che si sta riempiendo, su entrambi i temi.
- **JDK locale.** `./gradlew` non partiva: `JAVA_HOME` non impostato, e la JBR di Android Studio e una 25 che Gradle 8.14.3 rifiuta. Usata la Adoptium 21 provvisionata sotto `~/.gradle/jdks`, la stessa major della CI.

**Verifica:** `assembleDebug testDebugUnitTest lint` verdi, 972 unit test; `compileDebugAndroidTestKotlin` verde. Test aggiornati alla nuova geometria (`WidgetLayoutTest` su `WidgetSize`) e al nuovo store (isolamento per `appWidgetId`, `clear`, lettura dei record Glance); nuovi `WashOverTest` su JVM e `WidgetPaletteTest` strumentato, che sta in androidTest per lo stesso motivo del test del tema: la derivazione HCT del colore container e uno stub fuori dal device. **Non ancora provato su device**: la prova sul launcher (piazzamento, resize, selettore, picker, tema chiaro/scuro, widget gia esistenti dopo l'aggiornamento in place) resta da fare ed e il vero collaudo di questa fase.

**Prossimo:** giro su device sul launcher, in particolare l'aggiornamento in place con widget gia piazzati (import delle impostazioni) e il resize su piu launcher.

---

## 2026-08-11 - Speed dial: via l'ombra dalle pillole (artefatto durante l'animazione)

**Fatto:** segnalazione dell'utente dalla 2.0.4: aprendo lo speed dial, sotto le pillole compariva un'ombra evidente durante l'animazione d'ingresso, che spariva di colpo ad animazione conclusa. Causa: le pillole avevano `shadowElevation` 3dp e durante `scaleIn` l'ombra viene composta e scalata col layer animato (con l'overshoot della spring appare piu marcata); a fine animazione resta l'ombra statica, quasi invisibile sullo sfondo gia scurito dallo scrim, da cui lo stacco percepito. Rimossa l'ombra: le pillole sono piatte. Versione 2.0.5 (`versionCode` 177).

**Decisioni:** rimozione preferita a qualsiasi correzione dell'artefatto (es. animare l'elevazione): il design system dell'app e volutamente piatto e border-led (card a elevazione zero) e le pillole erano l'unica superficie con ombra; lo scrim fornisce gia la separazione dal contenuto. Il FAB principale conserva la sua elevazione di default M3.

**Problemi:** nessuno.

**Prossimo:** conferma visiva su device dell'apertura senza artefatti.

---

## 2026-08-11 - Confronto mensile: chevron di compattazione e switch di visibilita

**Fatto:** due richieste dell'utente sulla card Confronto mensile, entrambe condivise in review. Un chevron nell'intestazione (lo stesso pattern del Saldo totale: click proprio, non ruba il tap della card che continua ad aprire le Statistiche) restringe la card al solo grafico, nascondendo legenda e righe di riferimento con la stessa animazione del dettaglio conti. La card e entrata fra quelle configurabili in Impostazioni > Dashboard (switch dopo Spendibile, chiave `dashboard_show_month_comparison` nel backup). Il chevron del Saldo totale e stato generalizzato in `DashboardExpandChevron` (etichette vocali parametriche) e riusato da entrambe le card. Versione 2.0.4 (`versionCode` 176).

**Decisioni:** lo stato aperto/chiuso del chevron e **persistito** in DataStore (`month_comparison_expanded`, default aperto, inclusa nel backup), a differenza del dettaglio conti (default da Impostazioni + override di sessione) e dello Spendibile (solo sessione): compattare la card e una scelta di layout e rifarla a ogni apertura dell'app la vanificherebbe. Senza grafico (nessun mese di confronto completo nel walk) il chevron non compare e le righe restano visibili: una card ridotta alla sola intestazione non avrebbe senso.

**Problemi:** nessuno.

**Prossimo:** verifica su device di chevron (persistenza tra aperture), switch in Impostazioni e round-trip delle due chiavi nel backup.

---

## 2026-08-11 - Confronto mensile: la didascalia della legenda diventa una riga con valore

**Fatto:** secondo screenshot dell'utente dalla 2.0.2: la scritta "Variazione da inizio mese" nella riga della legenda si leggeva come una terza voce di legenda, senza pallino e senza valore, e l'utente ha cercato (giustamente) il numero corrispondente. Era la didascalia dell'asse, e la posizione la rendeva ambigua. Risolto trasformandola nella prima riga del footer con il proprio valore: la variazione netta del mese corrente da inizio mese, cioe esattamente il punto dove finisce la linea del mese corrente, cosi testo e grafico si agganciano. La legenda ora tiene solo le due chiavi colore. Versione 2.0.3 (`versionCode` 175).

**Decisioni:** il valore della riga e `comparison.current.last()` (variazione netta, entrate incluse), con `formatSigned`: coincide col netto della card del mese quando non ci sono entrate, e la ridondanza e voluta, ancora la lettura del grafico. Le righe spesa/differenza restano su semantica di spesa: ogni etichetta e autoesplicativa e la riga della variazione sta per prima, attaccata al grafico che descrive.

**Problemi:** nessuno.

**Prossimo:** verifica su device della card con le tre righe.

---

## 2026-08-11 - Rifinitura della card Confronto mensile dal giro su device

**Fatto:** screenshot dell'utente dalla 2.0.1: la riga di chiusura della card Confronto mensile ("A questo punto del mese scorso avevi speso 2.155,90 EUR") mandava l'importo a capo, e la didascalia della legenda risultava troncata di netto ("Variazione netta da inizio"). Footer riscritto come due righe etichetta/importo nello stesso stile delle stat line delle card Oggi/Mese: "Speso a questo punto del mese scorso" con l'importo a fine riga (tabulare, mai a capo) e una nuova riga "Differenza" con lo scarto di spesa con segno rispetto allo stesso punto del mese scorso (`formatSigned`, "+" per chi ha speso di piu). Icona trend rimossa: era variabile (su/giu secondo la spesa), ma col grafico appena sopra era ridondante e ambigua. Didascalia della legenda accorciata ("Variazione da inizio mese") e resa robusta (peso residuo della riga, ellissi, allineata a destra). Versione 2.0.2 (`versionCode` 174).

**Decisioni:** la nuova riga Differenza usa `monthVsPreviousToDate`, gia calcolato nello state e mai consumato dalla UI; il flag `spentMoreThanLastMonth`, rimasto senza consumer dopo la rimozione dell'icona, e stato tolto dallo state insieme alle stringhe leftover `dashboard_month_more/less/same` (mai riferite dal codice). Colore neutro per la differenza: la direzione la porta il segno, coerente con la regola "rosso solo per i saldi negativi".

**Problemi:** nessuno.

**Prossimo:** verifica su device della card aggiornata (footer su schermi stretti e a scala font maggiorata).

---

## 2026-08-11 - Fase 36: review UX, header informativo, confronto mensile a grafico, FAB unificati

**Fatto:** giro di review UX su tutta l'app, poi implementazione in un'unica passata (versione 2.0.1, `versionCode` 173). La Dashboard perde il saluto ruotato a caso (40 frasi in 4 fasce orarie) e guadagna una top bar fissa come gli altri tre tab: saluto minimale per fascia (4 stringhe fisse) come riga eyebrow e la data completa come titolo; scorrendo oltre la cifra hero, il titolo passa al saldo totale compatto ("saldo collassante"), cosi la cifra chiave non lascia mai lo schermo. La data e sparita dall'header della card Saldo totale, dove era duplicata. La riga nuda del confronto col mese scorso e diventata una card con grafico: variazione netta del saldo dal primo giorno del mese, mese corrente (fino a oggi, linea primary con punto) sovrapposto al mese scorso completo (linea neutra), zero baseline puntinata, legenda e riga di riferimento come footer; tap verso le Statistiche. I FAB sono unificati: speed dial a tre azioni tipizzate condiviso fra Dashboard e Movimenti (`SpeedDialFab` nel design system), sempre visibile a caricamento finito, e senza conti diventa un FAB verso la creazione del primo conto. La card Movimenti ricorrenti ha lo switch di visibilita in Impostazioni come le altre (chiave nel backup). Pulizia: `PlaceholderScreen` eliminato, i due notice valuta delle Statistiche unificati in un componente, parita IT/EN verificata (le 8 voci solo EN sono `translatable="false"`). Verificato con `assembleDebug testDebugUnitTest lint` verdi; unit test nuovi sul builder della serie di confronto (`MonthComparisonTest`: normalizzazione al proprio inizio mese, mesi corti, finestre incomplete che danno null) e test delle finestre del walk esteso alle due richieste.

**Decisioni:** il grafico del confronto traccia la **variazione dal primo del mese**, non i saldi assoluti: due mesi stanno a livelli diversi e le linee grezze non si confronterebbero; entrambe le serie partono da zero e la domanda della card ("come sta andando questo mese rispetto allo scorso") ha una risposta leggibile. Niente forecast nella card, di proposito: la stima a fine mese vive gia nella sparkline della card saldo e qui si confrontano fatti con fatti. Le serie arrivano da una seconda finestra dello stesso walk giornaliero della sparkline (dal giorno prima dell'inizio del mese scorso a oggi), combinata nello stesso slot del combine per non superare l'arita tipizzata. Il gate della card resta quello della vecchia riga (baseline di spesa del mese scorso presente). Lo speed dial vive nel design system ma le tre azioni tipizzate stanno in feature/transactions: la dipendenza dashboard -> transactions esiste gia, l'inversa avrebbe creato un ciclo.

**Problemi:** l'adozione di Material 3 Expressive prevista dalla review (MotionScheme, LoadingIndicator, forme espressive dei bottoni) si e fermata contro un fatto verificato sul jar dell'artefatto: su material3 1.4.0, la versione del BOM stabile, l'intera superficie Expressive (`MaterialExpressiveTheme`, `MotionScheme`, `MaterialTheme.motionScheme`, `ExperimentalMaterial3ExpressiveApi`) e ancora `internal`, e `LoadingIndicator`/`FloatingActionButtonMenu` non esistono proprio (sono nella 1.5.0-alpha). Il feel espressivo e reso con spring standard di Compose (morph di forma e rotazione del toggle con rimbalzo leggero, swap del titolo della top bar su spring, colori sempre su tween: i colori non rimbalzano); la voce si riapre con la chore SDK 37, che sblocca material3 1.5. Ambiente Windows locale: `JAVA_HOME` puntava al JBR di Android Studio (Java 25, non supportato da Gradle 8.14), risolto col JDK 21 gia provisionato da Gradle in `~/.gradle/jdks`; creato `local.properties` con `sdk.dir` (il file non e versionato).

**Prossimo:** verifica su device del giro completo: swap del titolo allo scroll (soglia 96dp sotto la barra), resa del grafico di confronto con mesi corti e saldi negativi, speed dial su Movimenti con lista vuota, switch della card ricorrenti, e comportamento del FAB senza conti.

---

## 2026-08-05 - Versione 2.0.0: chiusura della roadmap v2.0 e preparazione della release

**Fatto:** l'utente ha usato la 1.0.19 per più giorni e ha dato il via libera al rilascio. Versione portata a `versionCode` 172 e `versionName` 2.0.0. Note di rilascio confermate: rimosso il commento di bozza in testa a `docs/release-notes/v2.0.0.md` dopo aver verificato sui sorgenti del commit di rilascio ogni cifra che il file dichiara (967 unit test JVM in 99 classi e 17 classi strumentate, contati sulle annotazioni `@Test`/`@ParameterizedTest`; `SALDO_DATABASE_VERSION` a 4, quindi tre migration dalla 1.0; tre `uses-permission` nel manifest; `libs.versions.toml` identico al tag `v1.0.0`, quindi l'affermazione "nessuna dipendenza nuova" regge; baseline profile ancora fra le limitazioni note). Fase 23 chiusa in PLANNING con l'esito reale voce per voce. Roadmap v3.0 dichiarata attiva, con la nuova Fase 35 che raccoglie il debito di qualità del rilascio; la Fase cloud (backup su Drive) è passata da "in coda alla v2.0" a "Fasi da valutare", dove appartiene. README e VISION allineati: perimetro v2.0 rilasciato, blocco v3.0 in VISION, e una riga di README corretta perché non era vera.

**Decisioni:** due punti della Fase 23 sono chiusi come **rinvii dichiarati** e non spuntati come lavoro fatto, e un terzo resta esplicitamente aperto. Il **baseline profile** non entra nella 2.0: costa un modulo, un plugin e tre dipendenze nuove, e non è una cosa da aggiungere a ridosso di un tag; resta fra le limitazioni note come nella 1.0. La **checklist QA** in `docs/qa-checklist-v2.0.md` non è stata eseguita voce per voce: la 2.0 esce validata dall'uso reale continuativo sul device dell'utente più i giri su device di ogni fase, e questo è scritto in chiaro invece di essere nascosto dietro una casella spuntata. Il **test su un secondo device** (API 33, tablet) resta una casella aperta, accettato per un APK di debug distribuito su GitHub che si disinstalla senza conseguenze. Tutti e tre confluiscono nella Fase 35, da eseguire prima della release v3.0 e non a ridosso del suo tag. Le migration invece sono coperte davvero: catena 1 -> 4 verde sul workflow strumentato e ognuna delle tre applicata su un'installazione reale con dati veri, attraverso gli aggiornamenti in place dalla 1.0.2 alla 1.0.19.

**Problemi:** il README affermava che "il push di un tag `vX.Y.Z` esegue la stessa verifica e pubblica una release con l'APK allegato". Non esiste alcun workflow di release: `.github/workflows/` contiene la sola CI (che allega l'APK come artefatto della build) e i test strumentati a comando, e la release 1.0.0 fu creata a mano. Riga corretta invece di lasciare una promessa che il repository non mantiene; l'automazione resta un'opzione da proporre, non qualcosa da introdurre nello stesso commit del rilascio. Il badge di versione e il bottone di download non vanno toccati: puntano a `releases/latest` e si aggiornano da soli col tag.

**Prossimo:** merge su `main` con CI verde, tag annotato `v2.0.0`, release su GitHub con l'APK dell'artefatto della build verde rinominato `saldo-2.0.0-debug.apk` e il corpo preso dalle note di rilascio, infine verifica dell'aggiornamento in place sopra la 1.0 scaricando l'APK dalla release.

---

## 2026-08-03 - Fix: riga dei giorni della settimana schiacciata nel calendario di selezione data

**Fatto:** segnalazione utente con screenshot dal calendario dell'editor movimenti: la riga `L M M G V S D` era attaccata alla prima settimana del mese, con il cerchio del giorno selezionato disegnato sopra la lettera. `SaldoDatePickerDialog` ora misura il proprio contenuto ad altezza non vincolata (`Modifier.verticalScroll` sulla Column che avvolge chip delle date rapide e calendario), quindi header dei giorni e griglia restano alla loro dimensione naturale e l'eventuale eccedenza scorre. La correzione sta nel componente condiviso, quindi vale per tutte e quattro le aperture del picker (movimento, obiettivo di risparmio, inizio e fine di una ricorrenza).

**Decisioni:** causa verificata sui sorgenti di material3 1.4.0, non a intuito. `DatePickerDialog` limita la Surface a `ContainerHeight` (568dp) e passa al contenuto quello che avanza dopo i bottoni (`Box(Modifier.weight(1f, fill = false))`), circa 520dp. Il contenuto del picker ne chiede 513 (header 120 + navigazione mesi 56 + giorni della settimana 48 + griglia 288), quindi era gia al limite di suo; i chip "Oggi"/"Ieri" aggiungono 48dp e lo superano. Dentro il picker la griglia del mese e una `requiredHeight(48dp * 6)` che ignora i vincoli in arrivo, mentre la riga dei giorni della settimana e un `defaultMinSize`: l'unica parte comprimibile e proprio lei, e collassa fino a sparire sotto la prima settimana. Scartata l'idea di togliere il titolo "Seleziona data" per far rientrare tutto: recupererebbe i 68dp che evitano lo scorrimento, ma e una modifica visibile che va oltre il difetto segnalato. Nessun rischio di crash da lista scrollabile con vincolo infinito: la griglia degli anni e sotto `requiredHeight` e i mesi scorrono in orizzontale.

**Problemi:** con i chip delle date rapide il dialog resta piu alto del suo tetto di 568dp, quindi nei mesi che occupano sei righe (agosto 2026 e il caso dello screenshot) l'ultima riga si raggiunge scorrendo di ~40dp invece di essere gia a schermo. E il compromesso accettato: meglio una parte da scorrere che testo sovrapposto. `FilterDateRangeSheet` non e stata toccata, la sua Column scorre gia e passa al calendario un vincolo non limitante.

**Prossimo:** verifica su device del calendario nelle quattro aperture, a scala dei caratteri standard e maggiorata.

---

## 2026-07-31 - Materiali della release v2.0: note, checklist QA e documentazione allineata

**Fatto:** preparata la parte scrivibile della Fase 23. Note di rilascio in `docs/release-notes/v2.0.0.md` sul modello della v1.0.0 (stesso ordine di sezioni, stesso tono), con la sezione "cosa cambia dalla 1.0" organizzata per quello che l'utente guadagna e non per fase: valuta estera nei totali, crediti e debiti, In arrivo, blocco app e backup cifrato, backup completo, scorciatoie di inserimento, gestione tag. Il file porta in testa un commento coi punti da confermare al tag (baseline profile, conteggio dei test, data). Checklist QA in `docs/qa-checklist-v2.0.md`: 113 voci in 18 sezioni, scritte come esito atteso e non come azione, dalla prova di aggiornamento in place fino alla resa su tablet, con in coda le verifiche non manuali da allegare al giro (workflow strumentato, CI, baseline profile). Documentazione allineata: README (sezione roadmap; l'elenco funzionalita era gia aggiornato fase per fase), VISION (perimetro v2.0 dichiarato completo, nota sulle sottocategorie chiusa), guida utente con tre pagine nuove (`multi-valuta.md`, `aggiunta-rapida.md`, `tag.md`), la sezione sulle ricorrenze suggerite in `movimenti-ricorrenti.md` e due affermazioni corrette in `descrizione-generale.md`. Nessun bump di versione: sola documentazione.

**Decisioni:** le note di rilascio dedicano una sezione al permesso `INTERNET`, che la 1.0 dichiarava esplicitamente di **non** avere: una modifica del genere si annuncia in evidenza, non si lascia scoprire da chi legge il manifest. La pagina di guida sul multi-valuta e stata scritta per prima fra le tre perche e quella dove un utente puo fraintendere una cifra (le due regole della conversione, il "≈", la data del tasso); tag e aggiunta rapida sono descrittive e rischiano meno. Ripulita anche la tipografia di VISION e PLANNING dai trattini lunghi e dai punti mediani rimasti da prima della regola in CLAUDE.md.

**Problemi:** trovata una voce della roadmap v2.0 ancora aperta, che non e una fase e per questo era sfuggita al conteggio: la **ricerca potenziata con suggerimenti** (chip di categorie, tag e descrizioni frequenti sotto il campo di ricerca del registro). Portata all'utente e **spostata alla roadmap v3.0** lo stesso giorno, come Fase 34: non era implementata, non blocca nulla di quanto consegnato e non valeva farla entrare a ridosso di un tag. Chiusa nello stesso giro l'altra voce senza fase della v2.0, i "miglioramenti UX dal feedback della v1.0": non era lavoro pendente ma un intento, assorbito dalle rifiniture di ogni fase (giri su device delle Fasi 12, 13, 16 e 17, review dell'onboarding della Fase 22.1).

**Prossimo:** baseline profile, giro di QA con la checklist, migration test strumentati dalla v1, bump a 2.0.0, tag e release.

---

## 2026-07-31 - Fase 22 verificata su device: la roadmap v2.0 e completa

**Fatto:** CI verde sulla PR #77 al secondo giro (il primo era caduto su un solo rilievo detekt, `ComplexCondition` sulla guardia a quattro clausole di `BackupCrypto.open`, risolto nel codice con due predicati con un nome e non con una deroga). Giro su device confermato dall'utente sulla 1.0.18: export cifrato e ripristino, passphrase sbagliata, ripristino di un backup in chiaro esportato da una versione precedente, ripristino delle impostazioni dopo una cancellazione totale, giro dall'onboarding con file cifrato e in tema scuro. Spuntata l'ultima checkbox della Fase 22 e, per conseguenza, la prima della Fase 23: **le fasi della roadmap v2.0 (16, 17, 19, 22 con 22.0 e 22.1, 32, 33) sono tutte chiuse.** Nessun bump di versione: modifica di sola documentazione.

**Problemi:** una nota che vale per i prossimi giri, scritta perche e costata un ciclo: nel workflow CI detekt analizza i sorgenti senza compilarli e gira in parallelo alla compilazione, quindi un run rosso su detekt puo morire prima che compilazione e unit test siano partiti e non dice nulla su di essi. Il primo run verde e stato il primo a dire qualcosa su compilazione e test.

**Prossimo:** la Fase 23 (release v2.0), che ora ha la sua precondizione soddisfatta: restano baseline profile, QA manuale end-to-end, migration test strumentati dalla v1, compatibilita all'indietro del backup, prove su API 33 e ultimo Android stabile piu un tablet, note di rilascio in `docs/release-notes/v2.0.0.md` e allineamento finale di README, VISION e guida utente.

---

## 2026-07-31 - Review dell'onboarding a chiusura della v2.0 (Fase 22.1)

**Fatto:** consegnata l'ultima funzionalita della roadmap v2.0, review delle cinque pagine dell'onboarding contro lo stato reale dell'app. Struttura confermata, due testi corretti perche non erano piu veri fino in fondo. La pagina privacy prometteva "niente cloud, niente tracciamenti" senza dire nulla della lettura dei tassi BCE (ADR 40): ora nomina l'unica cosa che l'app scarica, quando succede (solo con conti in valuta estera) e che quella richiesta non porta con se alcun dato dell'utente, coerente con la card "Privacy e rete" delle Informazioni e con la sezione privacy di VISION; la stessa riga cita ora anche il backup protetto da passphrase. La pagina notifiche elencava due dei cinque motivi per cui l'app notifica, quindi chi rifiutava il permesso perche "non ho abbonamenti" rifiutava senza saperlo anche gli avvisi di budget e i promemoria di scadenza: ora copre i quattro casi visibili. Solo stringhe IT/EN, nessun cambio di codice. Bump a versionCode 170, versionName 1.0.18.

**Decisioni:** sul tema chiaro/scuro non c'era niente da fare e non e stato toccato niente: l'onboarding gira dentro `SaldoTheme` col tema risolto in `MainActivity` da `themePreferences` (default `ThemeMode.SYSTEM`, quindi `isSystemInDarkTheme()`), ogni superficie e ogni testo leggono i token del tema, `values-night/themes.xml` da il fondo scuro al window di avvio e le icone delle barre di sistema seguono il tema risolto. Gli unici colori fissi sono i due accenti dei badge (verde e rosso brand con glifo bianco), deliberati perche l'artwork dell'icona e a colori pieni e si legge su entrambi i fondi. Valutato e scartato di aggiungere pagine: nessun passo per il PIN (resta scelta esplicita in Impostazioni, ADR 39), nessuna scelta del tema (il default di sistema e la risposta giusta), nessun giro di presentazione. Il tipo del primo conto resta `CHECKING` non scelto: un selettore costerebbe un passo per un dato che pesa su icona e colore e che l'editor conto cambia subito dopo. Il fondo dell'onboarding resta `background` e non il `canvas` delle schermate a lista: e la stessa scelta delle altre superfici a modulo (gli editor).

**Prossimo:** invariato, la verifica su device della Fase 22 (il giro tocca anche l'onboarding, quindi le due pagine corrette si guardano in quel passaggio, in chiaro e in scuro).

---

## 2026-07-31 - Backup completo (ADR 45) e Fase 22: cifratura con passphrase (ADR 44)

**Fatto:** prima di aprire la Fase 22, review del backup su richiesta dell'utente. Sui dati nessuna lacuna: tutte e otto le tabelle del database sono nel file, campo per campo, unica esclusione voluta la cache dei tassi (ADR 40, ricostruibile). Lacuna vera altrove: nessuna impostazione. Da qui l'ADR 45 e la Fase 22.0, implementata prima della cifratura perche cambia cosa contiene il file. Oggetto `settings` additivo (nessun bump di `CURRENT_VERSION`, un'app precedente lo ignora) con conto predefinito, valuta principale, conversione valute, tema e dynamic color, promemoria pre-rinnovo e giorni, primo giorno della settimana, separatore CSV, cifratura del backup, le sette card della Dashboard e l'apertura del dettaglio conti. Chiavi del DataStore estratte in `UserPreferenceKeys` e condivise fra `UserPreferencesRepository` e il nuovo `SettingsBackupStore` (implementa `SettingsBackupRepository`, interfaccia di dominio accanto a `BackupRepository`): snapshot dei valori memorizzati e non di quelli risolti, ripristino in un solo `edit` che azzera le chiavi coperte, riscrive quelle presenti e sanifica i valori impossibili, lasciando intatta la storia dell'installazione. Poi la Fase 22: contenitore `EncryptedBackup` come envelope JSON (marker `saldo-backup-encrypted`, versione del contenitore distinta dallo schema, KDF, cifrario, iterazioni, salt e IV in chiaro, documento completo cifrato in base64), `BackupCrypto` con AES-256-GCM e PBKDF2-HMAC-SHA256 a 600.000 iterazioni su solo `javax.crypto`, header autenticato come associated data. `BackupCodec.read` diventa il punto unico di riconoscimento e restituisce `BackupContent.Plain` o `Encrypted` dal marker, mai dall'estensione; `ImportBackupUseCase` guadagna `Inspection.Locked` e `unlock`, con errori distinti per passphrase sbagliata, file danneggiato e contenitore troppo recente. UI: interruttore "Proteggi con una passphrase" attaccato sotto il bottone di export (con la nota che cambia insieme a esso), dialogo di scelta con doppia digitazione e minimo 8 caratteri, dialogo di sblocco con errore in linea e spinner sulla derivazione, righe "Impostazioni incluse" e "File cifrato" nel riepilogo del ripristino. L'onboarding apre anche i contenitori cifrati, con lo stesso dialogo. Stringhe IT/EN, piu la pagina della guida utente "Backup e ripristino" (prima assente) e README e VISION allineati. Test: nuovi `BackupCryptoTest` (14 casi) e `SettingsBackupStoreTest` (7 casi), `BackupRoundTripTest` esteso a 12 casi (round-trip completo, file senza impostazioni, cifrato end-to-end, passphrase errata, contenitore futuro), 4 casi nuovi in `BackupCodecTest`, 2 in `OnboardingViewModelTest`. Bump a versionCode 169, versionName 1.0.17.

**Decisioni:** tre scelte portate all'utente e confermate. Le impostazioni si ripristinano **sempre**, con una riga nel riepilogo, invece di una checkbox nel dialogo: un solo percorso e nessuno stato in piu nel gate del ripristino. PIN e blocco app restano **fuori** dal file (ADR 39): un hash di sei cifre esportato si forza offline in pochi secondi e la cifratura dell'export e opzionale, quindi l'esclusione non puo dipendere da essa. Contenitore come **envelope JSON con payload base64** invece che binario: mantiene il percorso di lettura testuale, l'estensione e il mime type, e lascia leggibile *cosa* e il file anche quando il contenuto non lo e, al prezzo del 33% di spazio. Aggiunte in corso d'opera: la passphrase si chiede prima del selettore di destinazione (nessuno arriva al file picker per un file che poi non si puo scrivere) e serializzazione, derivazione e cifratura passano sul dispatcher CPU, che sistema anche l'encode del JSON, prima sul main thread.

**Problemi:** un bug preesistente trovato mentre si aggiungeva la riga delle impostazioni al dialogo dell'onboarding: `backup_restore_dialog_counts` ha sette segnaposto e il dialogo dell'onboarding ne passava sei, quindi il ripristino guidato dal primo avvio sarebbe crollato con `MissingFormatArgumentException` all'apertura della conferma (la schermata Dati passa tutti e sette e non era interessata). Fixato passando anche il conteggio degli obiettivi. Nel refactor del codec la validazione semantica era finita fuori dal `try` che la mappa su `Corrupted`: rimessa dentro, e coperta dai test esistenti sui payload non validi. Verifica statica (nessun SDK locale): firme controllate sui sorgenti, build, test e lint delegati alla CI sulla PR.

**Prossimo:** CI verde sulla PR, poi la verifica su device della Fase 22 (export cifrato e ripristino, passphrase sbagliata, ripristino di un file in chiaro esportato da una versione precedente, giro dall'onboarding). Chiusa quella resta la Fase 23 (release v2.0).

---

## 2026-07-31 - Fix compilazione androidTest e run strumentato dei candidati ricorrenza

**Fatto:** il primo lancio del workflow "Instrumented tests" con filtro `TransactionDaoRecurrenceCandidatesTest` moriva su `compileDebugAndroidTestKotlin`, prima di eseguire qualunque test: il refactor 9fe796a aveva aggiunto `RecurrenceCandidateDao` come terzo parametro del costruttore di `RoomTransactionRepository`, ma `BalanceAdjustmentTest` (unico punto in androidTest che lo istanzia a mano) era rimasto alla firma a due parametri. Il filtro per classe agisce solo a runtime, Gradle compila comunque l'intero source set. Fix con PR #76 (mergiata): il test passa anche il nuovo DAO. Rilanciato il workflow sul branch: suite verde, i 9 casi di `TransactionDaoRecurrenceCandidatesTest` eseguiti e passati. Nessun bump di versione: la modifica tocca solo il source set di test, l'APK dell'app non cambia.

**Prossimo:** secondo l'ordine della roadmap v2.0, la Fase 22 (cifratura del backup con passphrase) e poi la Fase 23 (release v2.0).

---

## 2026-07-31 - Fase 19 verificata su device e chiusa

**Fatto:** dopo il fix detekt (CI verde sul commit 9fe796a, vedi la voce sotto), verifica su device dell'utente con una base dati di prova di 400 movimenti da gennaio 2026: la ricerca a comando risponde subito e ha proposto 5 ricorrenze suggerite. Spuntata la checkbox di misurazione: la Fase 19 e chiusa. Il vincolo "nessun lavoro senza il tap" vale per costruzione (nessun worker, nessun osservatore: le query dei candidati sono raggiungibili solo dall'azione esplicita, ADR 43).

**Prossimo:** merge della PR #75 da parte dell'utente; poi, secondo l'ordine della roadmap v2.0, la Fase 22 (cifratura del backup con passphrase) e infine la Fase 23 (release v2.0).

---

## 2026-07-31 - Fase 19: rilevamento ricorrenze su azione esplicita (ADR 43)

**Fatto:** scritto e approvato l'ADR 43, che irrigidisce il vincolo della fase su proposta dell'utente: la passata parte **solo** su azione esplicita, il ramo automatico a hub aperto (con la sua cache a firma del registro) e abbandonato per principio, il "piano B" della prima stesura diventa il piano unico. Poi implementata la fase. Selezione dei candidati in SQL con due query aggregate su finestra di 12 mesi (`RecurrenceCandidateDao`, DAO dedicato sul precedente di `ForeignFlowDao`: famiglia coesa che esiste solo per la passata): per importo esatto (abbonamenti) e per descrizione case-folded (bollette variabili, che non ripetono mai lo stesso importo tre volte), entrambe `HAVING COUNT(*) >= 3`, con esclusi pending, generati da regola, trasferimenti/rettifiche e movimenti fuori statistiche. Nel dominio: `RecurrenceDetector` puro (cadenze settimanale/mensile/annuale con tolleranze dichiarate 2/4/10 giorni, ancoraggio al giorno piu alto con clamp sui mesi corti, importi entro il 15% dalla mediana in aritmetica intera, serie ferme mai proposte) e `DetectRecurrenceSuggestionsUseCase` (tetti dichiarati: 25 gruppi per percorso, 60 righe per gruppo, 5 suggerimenti; sonda di troncamento a +1 riga; fusione dei gruppi che collassano sotto `SearchText`; dedup fra percorsi). Persistenza in DataStore dedicato `recurrence_scan` (codec JSON separato dal dominio, corruption handler, pruning delle chiavi di dismiss orfane, svuotato da "cancella tutti i dati"). Hub: riga "Cerca ricorrenze non registrate" nelle schede Spese ed Entrate (anche a tab vuota), spinner in linea, data dell'ultima ricerca dichiarata (con esito "nessuna ricorrenza trovata" quando vuoto), sezione "Suggerimenti" con card in tinta e dismiss, nota di risultato parziale sui tetti, snackbar sull'errore. CTA che apre l'editor regola precompilato via nuovi parametri della route (nome, importo riscalato alla valuta del conto, frequenza, `startDate` = prossima occorrenza prevista, conto, categoria, importo variabile con conferma forzata): il watermark seminato dall'editor a ogni creazione garantisce zero back-fill. Un suggerimento coperto da una regola esistente sparisce per costruzione. Stringhe IT/EN. Test: `RecurrenceDetectorTest` (17 casi), `DetectRecurrenceSuggestionsUseCaseTest` (5), `RecurrenceScanCodecTest` (2), 6 test nuovi su `RecurrencesViewModelTest`, 3 su `RecurringRuleEditorViewModelTest`, piu lo strumentato `TransactionDaoRecurrenceCandidatesTest` (9 casi, da workflow "Instrumented tests"). Bump a versionCode 168, versionName 1.0.16.

**Decisioni:** ADR 43 come sopra; la superficie di lancio e una riga visibile nell'hub e non una voce nell'overflow menu (proposta iniziale dell'utente, rivista insieme: stessa spesa a riposo, scoperta migliore, i risultati compaiono dove si lancia la ricerca); il `GROUP BY` sul solo importo della prima stesura non copriva le bollette variabili richieste dalla stessa checklist, da cui il secondo percorso per descrizione; esclusi anche i movimenti fuori statistiche (una regola genera movimenti statistici ordinari e non saprebbe riprodurre un prestito a persona, ADR 34).

**Problemi:** `MoneyInput.sanitize` su valute a zero decimali avrebbe letto "12.99" come 1299, il prefill dell'importo riscala con `setScale` come gia fa `onAccountSelected`. Primo giro di CI fermato da detekt: `LargeClass` su `TransactionDao`, che con le quattro query nuove superava la soglia. Risolto nel codice e non con una deroga, seguendo il precedente di `ForeignFlowDao`: le query della passata sono una famiglia coesa e vivono ora nel DAO dedicato `RecurrenceCandidateDao` (registrato in `SaldoDatabase` e nel modulo Hilt, iniettato in `RoomTransactionRepository` accanto agli altri due). Verifica statica (nessun SDK locale): firme controllate sui sorgenti, build/test/lint delegati alla CI sulla PR.

**Prossimo:** CI verde sulla PR, poi la checkbox di misurazione della fase (costo della passata su un registro di qualche migliaio di movimenti e verifica "nessun lavoro senza tap" sul device); dopo la 19 restano la Fase 22 (cifratura del backup) e la Fase 23 (release v2.0).

---

## 2026-07-30 - Fase 33 verificata su device e chiusa

**Fatto:** dopo il merge della PR #74 (CI verde al secondo giro, vedi la voce sotto), giro manuale sul device completato dall'utente: riga di testo dalla sheet di widget e tile, scambio di focus IME/tastierino, suggerimenti di categoria, salvataggio con data relativa. Tutto ok: la Fase 33 e chiusa.

**Prossimo:** secondo l'ordine della roadmap v2.0 restano la Fase 19 (rilevamento automatico delle ricorrenze) e la Fase 22 (cifratura del backup con passphrase), poi la Fase 23 (release v2.0).

---

## 2026-07-30 - Fase 33: inserimento rapido testuale nella sheet di widget e tile

**Fatto:** implementata la Fase 33 (ADR 42). Riga di testo in cima alla sheet rapida: "12,50 pizza ieri" viene scomposta live in importo, data e descrizione, con la categoria suggerita in due stadi. Nel dominio (`core/domain/quickentry`): `QuickEntryParser` puro (regole dichiarate sui separatori: virgola e punto accettati come decimale, migliaia validate a gruppi di tre, il caso conteso "1.234" deciso dal separatore di migliaia della locale, ambiguo = nessun importo; date "ieri/oggi/domani", giorno della settimana piu recente, "3/7" nell'ordine della locale; descrizione con maiuscole e ordine intatti) e `CategorySuggester` (stadio nomi con ambiguita = silenzio, stadio storia con soglie 3 occorrenze e 2/3 di maggioranza su query `descriptionUsage` con finestra 24 mesi e tetto 200 righe per parola, match parola-intera in Kotlin). Normalizzazione estratta in `SearchText` (`core/domain/search`), delegata dal motore filtri: una sola definizione di "stessa parola". Vocabolario del parser da dati di piattaforma (`QuickEntryVocabularyProvider`: ICU/CLDR per le parole relative, `java.time` per i giorni, pattern corto della locale per l'ordine di "3/7"), iniettato: nessuna parola chiave cablata, parser testabile su JVM. Nel ViewModel: parse a ogni keystroke (puro), stadio nomi immediato, stadio storia debounced (250ms) con cache per parola; precedenze esplicite (scelta manuale > testo > preselezione; il tastierino vince sul parser finche il testo non si svuota); salvataggio con descrizione e data del testo. UI: campo sopra il tastierino con focus IME/tastierino mutuamente esclusivi (ADR 31), categoria suggerita evidenziata, riga con la data dedotta, `imePadding`. Unit test: `QuickEntryParserTest` (18 casi), `CategorySuggesterTest` (12 casi), 7 test nuovi sul ViewModel. Bump a versionCode 167, versionName 1.0.15.

**Decisioni:** punto di ingresso unico nella sheet rapida (l'editor completo non guadagna il campo: li tutto e gia a un tap); il vincolo di fase applicato fino in fondo, ogni caso conteso degrada a "nessuna proposta" (importo ambiguo lascia il tastierino aperto, due categorie candidate non ne propongono nessuna); un match sul nome di categoria consuma la parola dalla descrizione solo quando ne sarebbe l'unico contenuto.

**Problemi:** primo giro di CI fermato da detekt sul parser (due `SpreadOperator` per `trim(*charArray)` e una `ComplexCondition` sulla guardia delle migliaia a spazio): risolti nel codice (punteggiatura come `String` con `trim { it in ... }`, guardia estratta in `looksLikeSplitThousands`), nessuna deroga in detekt.yml. Verifica statica (nessun SDK locale): build, test e lint delegati alla CI sulla PR.

**Prossimo:** verifica su device (checkbox residua della fase), poi secondo l'ordine della roadmap v2.0 restano la Fase 19 (rilevamento ricorrenze) e la Fase 22 (cifratura backup).

---

## 2026-07-30 - Fase 32 verificata su device e chiusa

**Fatto:** dopo il merge della PR #73 (CI verde al secondo giro, vedi la voce sotto), giro manuale sul device completato dall'utente: aggiunta della tile alla tendina, tap a schermo sbloccato e bloccato, chiusura della tendina, salvataggio. Tutto ok: la Fase 32 e chiusa.

**Prossimo:** secondo l'ordine della roadmap v2.0, la Fase 19 (rilevamento automatico delle ricorrenze); poi la 33 (inserimento rapido testuale, che nella tile ha ora il suo punto d'ingresso naturale) e la 22 (cifratura del backup).

---

## 2026-07-30 - Fase 32: tile delle Impostazioni rapide "Aggiungi spesa"

**Fatto:** implementata la Fase 32 (ADR 41). `QuickAddTileService` in `feature/widget`: tile statica che apre `QuickEntryActivity` sempre sul tipo spesa con soli null nell'intent, perche la risoluzione di conto (catena `DefaultAccountResolver`) e categoria (piu usata) era gia tutta nel `QuickEntryViewModel`. Chiusura della tendina con `startActivityAndCollapse(PendingIntent)` su API 34+ (per i target 34+ la variante `Intent` lancia `UnsupportedOperationException` su quei device) e con la variante deprecata solo sul ramo API 33; sul keyguard `unlockAndRun` chiede prima lo sblocco. Costo a riposo zero (ADR 37): `onStartListening` scrive solo lo stato statico della tile, nessuna lettura del database in alcun callback, `onStopListening` non implementato. Icona monocromatica nuova (`ic_tile_quick_add`, stesso glifo della shortcut spesa su viewport 24). La sheet guadagna la faccia di setup (`needsSetup` su `QuickEntryUiState`: nessun conto o nessuna categoria del tipo) con messaggio e bottone verso `MainActivity` (`FLAG_ACTIVITY_NEW_TASK`, la sheet vive in un task ad affinity vuota): il widget quel caso lo copre a monte con `NotReady`, la tile non ha cancelli, quindi il controllo sta nella sheet e vale per ogni ingresso. Stringhe IT/EN (etichetta tile, messaggio setup; il bottone riusa "Apri Saldo"). Unit test in `QuickEntryViewModelTest`: route vuota della tile che risolve conto di default e categoria piu usata, stato setup senza conti con `canSave` spento. Bump a versionCode 166, versionName 1.0.14.

**Decisioni:** la tile porta sempre a "spesa", nessuna scelta del tipo nella sheet (ADR 41): il conteggio dei tap premia il caso dominante, la scelta appartiene alla superficie d'ingresso come nell'ADR 32 e una tile di piattaforma fa una cosa sola dichiarata dall'etichetta; un'eventuale tile per le entrate sara una seconda `TileService` statica. Stato della tile fissato a `STATE_ACTIVE`: una tile azione e sempre pronta, il grigio di `STATE_INACTIVE` leggerebbe come spenta.

**Problemi:** primo giro di CI fallito su lint: la variante `Intent` di `startActivityAndCollapse` sul ramo API 33 non e coperta da `@Suppress("DEPRECATION")` (che parla al compilatore Kotlin) perche lint ha un check dedicato, `StartActivityAndCollapseDeprecated`, che segnala la chiamata a prescindere dal guard su `SDK_INT`. Chiusa con `@SuppressLint("StartActivityAndCollapseDeprecated")` sul metodo: la chiamata e deliberata, su API 33 l'overload `PendingIntent` non esiste. Verifica statica (nessun SDK locale): firme di `TileService` controllate sulla documentazione ufficiale, build/test/lint delegati alla CI sulla PR.

**Prossimo:** verifica su device della tendina (checkbox residua della fase): aggiunta della tile, tap a schermo sbloccato e bloccato, chiusura della tendina, salvataggio, sheet di setup su installazione senza dati.

---

## 2026-07-30 - Editor movimento: zona scorrevole unica sotto il blocco importo

**Fatto:** segnalazione utente con screenshot: nell'editor movimento la zona fissa (selettore tipo, importo, conto/conti, data/ora) più il tastierino aperto riducevano la zona scorrevole a una fessura, con le categorie decapitate a metà riga; nel caso trasferimento (due righe conto) era ancora peggio e su schermi piccoli la fessura rischiava di sparire. Ridisegnata la geometria di `EditorForm` (`TransactionEditorScreen.kt`): resta fisso solo il blocco importo (selettore tipo, importo hero, secondo importo cross-currency, controvalore), tutto il resto (chip conto e data/ora comprese) scorre in un'unica zona. Due accorgimenti a corredo: (1) una `NestedScrollConnection` sulla zona scorrevole chiude il tastierino al primo scroll verso il basso (`NestedScrollSource.UserInput`, delta negativo), come la IME di sistema con scroll-to-dismiss, così scorrere restituisce subito lo spazio del tastierino; (2) un fade di 24dp (`topEdgeFade`: `CompositingStrategy.Offscreen` + `drawRect` con `BlendMode.DstIn`, intensità proporzionale allo scroll) sul bordo superiore della zona, così il contenuto che scivola sotto l'importo legge come profondità e non come taglio. Flusso tipico invariato: importo, tocco sulla categoria, salva, zero tap in più. Verifica statica (nessun SDK locale): build e lint delegati alla CI, giro su device dell'utente. Bump a versionCode 165, versionName 1.0.13.

**Decisioni:** conto e data non hanno bisogno di visibilità permanente: i default (ultimo conto usato, oggi) sono quasi sempre giusti e stanno comunque in cima alla zona scorrevole, visibili all'apertura. Scartata l'alternativa a due step (schermata importo a tutto schermo, poi il form): aggiunge un passaggio all'inserimento rapido, che è il caso d'uso principale.

---

## 2026-07-30 - Fase 17: controvalore sulle righe dei movimenti

**Fatto:** confermati dall'utente i due controlli residui (disattivazione della preferenza e comportamento offline): la Fase 17 e chiusa. Su richiesta, aggiunto il controvalore alle righe dei movimenti in valuta estera: `TransactionListItem` porta `countervalue`/`countervalueCurrency` (calcolati nei ViewModel con `Transaction.countervalueIn`, helper puro in `TransactionsUiState.kt`: tasso del giorno del movimento, mai sui trasferimenti, null senza tassi) e `TransactionRowContent` mostra la seconda riga muta "≈ ..." sotto l'importo, solo sulle righe che ne hanno bisogno. Copre elenco Movimenti, drill-down filtrati (incluso "Altre valute" dalle statistiche, dove l'informazione mancava di piu) e recenti della Dashboard; la data del tasso resta dichiarata nell'editor. Unit test: `TransactionCountervalueTest` (segno conservato, stessa valuta, trasferimenti, senza tassi). Bump a versionCode 164, versionName 1.0.12.

---

## 2026-07-30 - Fase 17 verificata: MigrationsTest verde e giro su device completato

**Fatto:** dopo il merge delle PR #69 e #70, `com.callbackdev.saldo.core.database.MigrationsTest` verde sul workflow "Instrumented tests" (valida la catena 1 -> 4 contro gli schemi esportati e l'apertura via Room). La migration 3 -> 4 e passata anche sul device reale con dati veri: i giri di review sono stati aggiornamenti in place dalla 1.0.7 alla 1.0.11, e il giro manuale multi-valuta ha coperto backfill, controvalori su tutte le superfici, schermata Tassi di cambio (board, convertitore, dettaglio) e controvalore nell'editor. Restano due controlli puntuali (disattivazione della preferenza e comportamento offline), annotati come checkbox residua in PLANNING.

**Prossimo:** i due controlli puntuali di cui sopra, poi la Fase 17 e chiusa del tutto; a seguire, secondo la roadmap v2.0, la Fase 19 (rilevamento automatico delle ricorrenze) o la Fase 32 (tile delle Impostazioni rapide).

---

## 2026-07-30 - Fase 17, fix di compilazione dei test strumentati

**Fatto:** il workflow "Instrumented tests" lanciato dopo il merge della PR #69 falliva in `compileDebugAndroidTestKotlin`: `BalanceAdjustmentTest` costruisce `RoomTransactionRepository` a mano e il costruttore ha guadagnato `foreignFlowDao` con lo split del DAO. Aggiornata la costruzione con `database.foreignFlowDao()`. I test strumentati non compilano nella CI dei push (solo `assembleDebug testDebugUnitTest lint detekt`), per questo l'errore e emerso solo al lancio manuale del workflow: la verifica statica pre-push deve includere anche `androidTest` quando cambia la firma di una classe usata li. Nessun bump di versione: il fix non tocca l'APK dell'app.

---

## 2026-07-30 - Fase 17, due fix dal secondo giro su device

**Fatto:** (1) nell'header dei Movimenti il "Netto" delle valute aggiuntive stava sulla stessa riga di Spese/Entrate e con importi larghi andava a capo a meta testo: ogni valuta extra ripete ora la geometria del blocco principale (codice valuta a sinistra, Netto a destra, Spese/Entrate sotto), con `maxLines = 1` sul Netto. (2) Il controvalore per conto non compariva nella lista Conti: era collegato solo ad `AccountsCard` (sezione archiviati), mentre le righe attive passano da `AccountReorderableRow`, che ora riceve e mostra controvalore e valuta. Bump a versionCode 163, versionName 1.0.11.

---

## 2026-07-30 - Fase 17, estensioni della schermata tassi richieste dall'utente

**Fatto:** tre estensioni approvate dopo la verifica su device. (1) **Convertitore rapido** in testa alla schermata Tassi: importo digitato col tastierino dell'app (`HeroAmountField` + `AmountKeypadHost`, ADR 31), valuta sorgente a scelta con un menu fra tutte le valute scaricate, risultato "≈" nella valuta principale all'ultimo tasso noto e bottone di inversione; il default (valuta estera -> principale) e il caso d'uso in viaggio, un prezzo visto in negozio letto nella propria valuta. (2) **Dettaglio per valuta**: tap su una riga apre una sheet con grafico a 1 o 3 mesi (la finestra della query e passata da 21 a 92 giorni, un'unica query per board e dettaglio), minimo, massimo e variazione del periodo. (3) **Controvalore nell'editor movimento**: sotto l'importo di un movimento su conto in valuta estera compare "≈ X (tasso BCE del Y)" calcolato al tasso della data del movimento (regola dei flussi dell'ADR 40: retrodatare sposta la stima), mai sui trasferimenti perche il secondo campo porta gia l'importo ricevuto reale, e mai persistito. Unit test: `RateBoardTest` esteso (serie di dettaglio, dettaglio della base vuoto), test degli editor adeguati alla firma nuova. Bump a versionCode 162, versionName 1.0.10.

**Decisioni:** il selettore del convertitore governa sempre la gamba estera, da qualunque lato della conversione si trovi dopo un'inversione: un solo controllo, mai due menu. Il dettaglio e una sheet e non una route: e consultazione contestuale, non una destinazione.

---

## 2026-07-30 - Fase 17, rifiniture dal primo giro su device e schermata Tassi di cambio

**Fatto:** tre interventi dal feedback del giro su device (build 1.0.8). (1) La riga dei tassi sotto il saldo troncava la data su schermi stretti: copy piu corta ("Controvalori stimati ai tassi BCE del X") e a capo su due righe invece dell'ellissi, perche la data e l'informazione per cui la riga esiste. (2) Nel dettaglio della card Saldo totale la pill col codice ISO era diventata ridondante accanto a importo in valuta e controvalore: sparisce quando il controvalore c'e, resta quando e lei a spiegare perche la riga non entra nel totale (conversione spenta o valuta senza tassi). (3) La lista Conti porta ora l'informazione completa: controvalore sotto il saldo di ogni conto in valuta estera, sottototali di gruppo misti come stima convertita all'ultimo tasso (prima il gruppo misto non mostrava alcuna cifra; se una valuta non ha tassi, niente cifra parziale), nota di schermata con la data dei tassi. Nuova schermata "Tassi di cambio" (`feature/rates`, route `ExchangeRatesRoute`): valore di 1 unita della valuta principale in ogni valuta BCE scaricata, variazione percentuale sull'ultima pubblicazione e mini-grafico Canvas delle ultime 7 pubblicazioni (la BCE non pubblica nei weekend ne nei festivi TARGET: il grafico mostra pubblicazioni, non giorni di calendario; lo storico c'e gia perche il backfill parte almeno 30 giorni indietro), sezioni "Le tue valute" e "Altre valute BCE", banner quando la conversione e spenta. Tre ingressi: la riga dei controvalori in Dashboard (ora tappabile), la nota della lista Conti e una voce in Impostazioni > Preferenze sotto il toggle. Sola lettura sulla cache esistente: nessun fetch proprio, nessuna query nuova oltre a `observeRatesSince`. Unit test: `RateBoardTest` (cross rate via euro, base non euro con riga EUR, variazione, cap dello storico, base fuori paniere) e casi nuovi in `AccountsGroupingTest` (sottototale misto convertito, nessuna cifra parziale). Bump a versionCode 161, versionName 1.0.9.

**Decisioni:** l'ingresso principale alla schermata tassi e contestuale (la riga che nomina i tassi), non una card nuova in Dashboard: la Dashboard risponde a "quanto ho", i tassi sono un dettaglio da consultare. I sottototali di gruppo misti rifiutano la cifra parziale: o si converte tutto o non si mostra niente, lo stesso principio delle righe informative.

---

## 2026-07-30 - Fase 17: multi-valuta con conversione automatica (ADR 40)

**Fatto:** implementata la Fase 17. Nuovo ADR 40 (proposto e approvato prima di scrivere codice): provider API SDMX pubblica della BCE (verificata alla fonte: nessuna chiave, CSV, intervalli con `startPeriod`, un solo code path per aggiornamento quotidiano e backfill storico), download sempre dell'intero paniere (~30 valute contro EUR, cross rate derivate), cache in tabella Room `exchange_rates` (`MIGRATION_3_4`, `SALDO_DATABASE_VERSION` a 4) con il tasso come testo esatto, fetch al bisogno ad app in foreground (gate: conversione attiva + piu di una valuta in gioco + throttle 6h + cache davvero indietro; `RateSyncManager`, nessun worker nuovo, coerente con ADR 37), HTTP con `HttpURLConnection` di piattaforma (nessuna dipendenza nuova, permesso `INTERNET` dichiarato e motivato nel manifest). Dominio: `CurrencyConverter` (leg intermedio in euro a 12 decimali, arrotondamento half-up alla scala della valuta di arrivo), `RateTable` (lookup binario "tasso piu recente non successivo alla data", fallback dichiarato al tasso piu vecchio), `ConvertedAggregates` (fusione dei residui esteri negli aggregati primari). Query nuove sui residui esteri per (valuta, giorno locale) in `TransactionDao`, gemelle delle esistenti con il test di valuta invertito: dashboard, categorie, per conto, trend mensile, conteggi per valuta, spesa budget per (valuta, giorno). Superfici sbloccate: saldo totale e breakdown con controvalori, card Oggi/Mese, statistiche (con riga "convertiti al tasso del giorno" accanto a quella degli esclusi), budget (limite 2 della review chiuso: i budget in altre valute restano visibili, spesa convertita nella valuta del budget, soglie di notifica allineate), spendibile oggi, obiettivi, totali di In arrivo, sparkline e forecast. UI: "≈" su ogni cifra stimata, riga con la data del tasso sotto il saldo, toggle in Impostazioni (attivo di default) con dichiarazione del traffico di rete, banner contestuale nell'editor conto per valuta diversa dalla principale, card "Privacy e rete" nella schermata Informazioni. Stringhe IT/EN. Unit test: `CurrencyConverterTest`, `RateTableTest`, `ConvertedAggregatesTest`, `EcbRateFeedTest`, `RateSyncManagerTest`, piu l'adeguamento dei test esistenti alle firme nuove. VISION aggiornata (conversione consegnata, riga nella sezione privacy), README allineato. Bump a versionCode 160, versionName 1.0.8.

**Decisioni:** le tre condizioni della fase piu una generalizzazione della seconda, discussa e approvata: "ogni cifra al tasso della propria data", cioe flussi al tasso del giorno del movimento (giugno resta stabile per sempre) e stock al tasso del giorno a cui il saldo si riferisce (il saldo di oggi all'ultimo tasso noto: 1.200 USD valgono 1.200 per il tasso di oggi, non la somma dei movimenti ai tassi storici). Default attivo con fetch lazy: la fase ripara una cifra sbagliata e un default spento la lascerebbe sbagliata per chi non scopre il toggle, mentre per chi non ha valute estere il default attivo equivale a zero traffico per costruzione. Cache fuori dal backup (ricostruibile); erase-all la svuota, il ripristino la conserva. Le query in valuta principale restano intatte: il caso mono-valuta e invariato per costruzione e i residui esteri viaggiano in query gemelle che con conversione spenta non vengono nemmeno sottoscritte.

**Problemi:** senza SDK locale lo schema Room `4.json` non si puo generare in macchina: aggiunto al workflow CI l'upload di `app/schemas` come artifact permanente, e il `4.json` generato dal primo run verde e stato scaricato e committato (il `createSql` generato da Room coincide con la `MIGRATION_3_4`). Tre giri di detekt in CI prima del verde (LargeClass su `TransactionDao`, risolto spostando le query dei residui esteri in un `ForeignFlowDao` dedicato; LoopWithTooManyJumpStatements, ReturnCount e ComplexCondition sul parser CSV, risolti con una catena di guardie); nessun errore di compilazione o di test al primo colpo.

**Prossimo:** eseguire `MigrationsTest` dal workflow "Instrumented tests"; verifica manuale su device con un conto in valuta estera (backfill al primo avvio, controvalori, disattivazione, offline): e l'ultima checkbox della fase.

---

## 2026-07-29 - Fase 16 verificata: giro manuale sul device e TagDaoTest verde

**Fatto:** chiusa l'ultima checkbox della Fase 16. Giro manuale sul device dell'utente dopo il merge della PR #68 (rinomina con collisione, unione con dedup, eliminazione, pulizia del chip del tag assorbito nel registro): tutto ok. `TagDaoTest` eseguito sul workflow "Instrumented tests" (emulatore API 34): verde.

**Problemi:** il primo lancio del workflow e fallito con `initializationError: Failed loading specified test class 'TagDaoTest'` prima di eseguire qualsiasi test: l'input `tests` del workflow finisce tale e quale in `-Pandroid.testInstrumentationRunnerArguments.class=`, e il runner fa un `Class.forName` letterale, quindi il filtro vuole il **nome qualificato completo** (`com.callbackdev.saldo.core.database.TagDaoTest`), come nell'esempio della descrizione dell'input. Rilanciato col nome completo, tutto verde. Possibile miglioramento futuro: passare il filtro come `tests_regex` invece di `class`, cosi anche il nome semplice funzionerebbe; per ora resta com'e.

**Prossimo:** Fase 32 (tile delle Impostazioni rapide), secondo l'ordine della roadmap v2.0; restano aperte le verifiche su device con dati reali delle Fasi 12 e 13 (aggiornamento in place con le migration 1 -> 2 e 2 -> 3).

---

## 2026-07-29 - Fase 16: gestione tag dedicata

**Fatto:** implementata l'intera Fase 16 senza toccare lo schema (tabelle `tags` e `transaction_tag_cross_ref` esistono dalla Fase 1, `SALDO_DATABASE_VERSION` resta 3). Nuova schermata "Tag" in Impostazioni > Gestione (`feature/tags`: `TagsScreen`, `TagsDialogs`, `TagsViewModel`, `TagsUiState`; route `TagsRoute` registrata in `SaldoApp`): una riga per tag con avatar a iniziali (tinta stabile derivata dal nome, come le controparti), conteggio dei movimenti da una nuova query aggregata (`TagDao.observeUsageCounts`, GROUP BY sulla cross-ref), ordinamento per uso o alfabetico con controllo segmentato e ricerca in testa da 8 tag in su. Il tap apre la sheet delle azioni: rinomina (dialog con campo precompilato e autofocus), "Unisci qui altri tag" (dialog con checkbox e conteggi, piu tag in un colpo solo) ed elimina (dialog con il conteggio, il testo dice che i movimenti restano). Esiti comunicati con snackbar; fallimenti di scrittura con la stringa generica esistente.

**Decisioni:** nessun ADR nuovo: la fase non tocca schema, rete, dipendenze o semantica di dominio, e le sue scelte di design erano gia scritte nei punti della fase. Tre scelte da annotare. **Normalizzazione in un posto solo**: nuovo `TagNames` in `core/domain/tag` (trim, collasso degli spazi interni, chiave di confronto case-insensitive con `Locale.ROOT`, accenti deliberatamente non foldati: "perù" e "peru" possono essere due tag, a differenza di due grafie della stessa persona in `CounterpartyNames`); `onCreateTag` dell'editor ora la riusa, l'importer CSV no perche il suo `normalizeName` serve anche a conti e categorie. **Collisione risolta nel dialog di rinomina**: l'indice unico su `tags.name` e byte-wise, quindi "Spesa" e "spesa" per il database sono due righe; la collisione si controlla con la chiave di `TagNames` su uno snapshot degli altri tag preso all'apertura del dialog, il testo sotto il campo propone l'unione e il bottone diventa "Unisci". **Merge come transazione DAO** (`mergeInto`): `UPDATE OR IGNORE` sposta le cross-ref sul target saltando le collisioni della PK composita (movimento che aveva entrambi i tag), poi si eliminano le righe residue dei sorgenti e i sorgenti stessi; il repository esclude difensivamente il target dai sorgenti. Il registro si difende da solo dai chip orfani: `TransactionsViewModel` osserva la lista dei tag e toglie dal filtro attivo gli id che non esistono piu (la rinomina e trasparente perche il filtro e per id). Dialog senza undo per unione ed eliminazione, come da fase (stesso ragionamento della Fase 10.13). Unione e eliminazione confermate mostrano una snackbar, perche la riga sparisce dalla lista e un esito silenzioso lascerebbe il dubbio.

**Verifica:** statica e delegata alla CI (niente SDK locale): riletti i diff, firme controllate sui sorgenti del repo, pattern clonati da schermate esistenti (Counterparties per la struttura, AccountsDialogs per sheet e dialog host, Upcoming per i bottoni segmentati), piu una review incrociata con un agente separato. Unit test JVM nuovi: `TagNamesTest`, `TagsViewModelTest` (ordinamenti, ricerca, soglia della ricerca, rinomina libera e con collisione, esclusione di se stesso dalla collisione, merge con selezione, delete con conteggio, evento di errore) e un caso nuovo in `TransactionsViewModelTest` sulla rimozione del filtro orfano. Test strumentati nuovi (`TagDaoTest`, non girano in CI, ADR 26): merge che sposta le assegnazioni, dedup sulla PK composita, sorgenti eliminati e movimenti preservati, assegnazioni estranee intatte, conteggi GROUP BY, eliminazione che preserva i movimenti. Bump a `versionCode` 159 / `versionName` 1.0.7.

**Prossimo:** verifica su device della fase (checkbox dedicata in PLANNING) insieme alle verifiche gia aperte delle Fasi 12 e 13; poi Fase 32 secondo l'ordine della roadmap.

---

## 2026-07-29 - Primo giro del workflow strumentato: il source set androidTest non compilava

**Fatto:** primo lancio di "Instrumented tests" su `main`, API 34, suite intera. Fallito in 49 secondi su `:app:compileDebugAndroidTestKotlin`, prima ancora di installare l'APK, quindi nessun test eseguito. Causa unica: `TransactionDaoUpcomingTest:218` chiamava `transactionDao.updateReminderWatermark(id, date)` passando un `LocalDate` a un parametro `Long`. Corretto in `date.toEpochDay()`, una riga.

**Decisioni:** e uno scambio di livello, non un errore di logica: il repository di dominio espone `updateReminderWatermark(transactionId: Long, date: LocalDate)` e converte lui, il DAO vuole gia l'epoch day. Che l'intenzione fosse quella lo dimostra l'asserzione tre righe sotto, che gia usa `date.toEpochDay()`. Verificate tutte le altre chiamate del source set androidTest ai parametri epoch day (`observeAfter`, `getDueReminders`, `observeAllBalancesAsOf`, `observeNetChangeBefore`): usano tutte `.toEpochDay()`, quindi quello era l'unico punto.

**Problemi:** il fatto in se: quel test e della Fase 13, del 28 luglio, e **non era mai stato compilato da nessuno**. `testDebugUnitTest` non tocca il source set androidTest e su device non era stato lanciato, tanto che la verifica su device della Fase 13 e ancora aperta: un errore di compilazione e rimasto in `main` per un giorno senza che niente lo segnalasse. Il workflow ha fatto esattamente il lavoro per cui e stato scritto, al primo giro. Buona notizia collaterale: l'infrastruttura ha funzionato subito (KVM abilitato, emulatore avviato, 33 task dalla cache Gradle), quindi la scelta runner Linux piu immagine `aosp_atd` regge. Nessun bump di versione: il source set androidTest non entra nell'APK.

**Secondo giro, con la correzione:** i test girano. **69 su 73 verdi, `MigrationsTest` compreso**: e la prima verifica automatica che le migration 1 -> 2 -> 3 si applicano e validano contro gli schemi esportati su un runtime Android vero, cioe esattamente cio per cui esiste l'ADR 26. I quattro fallimenti sono due difetti reali dei test, nessuna instabilita dell'emulatore, contro la mia previsione.

**Difetto A, `BudgetDaoTest` non si istanzia** (`initializationError`, sei test mai eseguiti): `uniqueIndexRejectsASecondBudgetForTheSameCategory` ha corpo-espressione `= runBlocking { ... }` e l'ultima espressione e `assertThrows`, che **restituisce l'eccezione catturata**. Il tipo di ritorno inferito diventa `SQLiteConstraintException`, JUnit 4 pretende metodi `void` e boccia l'intera classe in fase di costruzione. Corretto con `runBlocking<Unit>`. Gli altri DAO test usano lo stesso idioma ma chiudono con `assertEquals` o `assertTrue`, che tornano `Unit`: `assertThrows` compare solo qui, in un punto solo.

**Difetto B, i tre test di `SaldoAppNavigationTest`**: su un emulatore pulito l'app non ha conti ne il flag `onboarding_completed`, quindi il gate di `MainViewModel` mostra l'onboarding e non c'e nessuna bottom bar da cercare. Il test non e mai stato deterministico: passava solo perche il device dello sviluppatore ha dati, e sarebbe fallito anche li su un'installazione pulita. Corretto facendo controllare al test la propria precondizione: `RuleChain` con una `ExternalResource` esterna che marca l'onboarding come completato prima che la Compose rule lanci l'activity (le `@Before` sono troppo tardi, la rule lancia l'activity quando viene valutata). Il seeding passa dal grafo Hilt con un `UserPreferencesEntryPoint` nuovo, stesso pattern del `WidgetEntryPoint`: il DataStore delle preferenze e un delegate di `Context`, quindi una seconda istanza costruita dal test sullo stesso file andrebbe in conflitto con quella dell'app. Basta il flag, senza seminare conti: si atterra sulla Dashboard in stato vuoto, che la bottom bar ce l'ha.

**Terzo giro:** i due fix reggono. I test avviati passano da 73 a **78**, cioe i sei di `BudgetDaoTest` ora girano, e `bottomBar_showsAllTopLevelDestinations` passa, quindi il seeding dell'onboarding funziona. Restano due fallimenti, con un messaggio diverso e piu preciso: "The component ... contains 'Categories' **is not displayed**", non piu "could not find any node". Il nodo esiste nell'albero ma non e visibile: la schermata Impostazioni e un `Column` con `verticalScroll` e la sezione Gestione sta **sotto la piega** sullo schermo dell'emulatore. Corretto con `performScrollTo()` prima dell'asserzione e prima del tap, che e anche cio che farebbe un utente. Nessun bump: modifica di soli test.

**Prossimo:** rilanciare il workflow e verificare che la suite sia interamente verde.

---

## 2026-07-29 - Test strumentati su emulatore in CI (workflow manuale)

**Fatto:** nuovo workflow [`.github/workflows/instrumented-tests.yml`](../.github/workflows/instrumented-tests.yml), avviabile a mano dalla scheda Actions, che esegue `:app:connectedDebugAndroidTest` su un emulatore. Le 15 classi di test strumentati del repo (`MigrationsTest`, `DatabaseCreationTest`, i sei `TransactionDao*Test`, `BudgetDaoTest`, `BalanceAdjustmentTest`, `SaldoDatabaseTest`, `CategoryIconBitmapsTest`, `QuickAddWidgetThemeTest`, `AppShortcutIconTest`, `SaldoAppNavigationTest`) finora giravano solo a mano sul device dell'utente. Due input: livello API a scelta fra 33 (il minSdk) e 34, e un filtro opzionale per classe, cosi si puo lanciare il solo `MigrationsTest` dopo un cambio di schema. I report vengono caricati come artefatto sempre, non solo in caso di fallimento.

**Decisioni:** la richiesta partiva da un workflow di esempio per il **baseline profile**, e non l'ho creato: `:app:generateBaselineProfile` non esiste in questo repo, perche il task lo crea il plugin `androidx.baselineprofile` che richiede un modulo generatore dedicato (oggi c'e solo `:app`), un `BaselineProfileGenerator` che pilota l'app con UiAutomator, un build type non-debuggable e tre dipendenze nuove nel version catalog. Creare il workflow prima di quel lavoro avrebbe prodotto un bottone che fallisce sempre; resta un punto della Fase 23. I test strumentati invece **non chiedono nulla di nuovo**: schemi Room esportati (1, 2, 3), `room-testing` e gli asset dell'androidTest sono gia a posto, serviva solo un emulatore.

Tre scelte tecniche che divergono dall'esempio ricevuto, con la ragione. **Runner Linux e non macOS**: i runner Linux espongono la virtualizzazione annidata, quindi l'emulatore prende l'accelerazione KVM senza pagare un runner macOS, e soprattutto l'immagine `aosp_atd` (quella leggera, senza Play services ne setup wizard, che l'esempio giustamente sceglieva) esiste solo per x86_64, che i runner macOS arm64 non eseguono. **Nessun commit automatico dai runner**: l'esempio faceva `git push` dal workflow, cosa che contrasta col flusso del progetto (PR aperte via API, merge fatto dall'utente) e che con un branch protetto fallirebbe; i risultati escono come artefatto. **JDK 21 temurin e `gradle/actions/setup-gradle`** come in `ci.yml`, non zulu con la cache manuale: il build produce bytecode Java 17 ma Gradle gira su 21, e la configurazione resta una sola per tutti i workflow.

**Problemi:** nessuno in scrittura (YAML validato), ma il workflow non e ancora stato eseguito e va considerato non verificato finche non parte una volta. Due cose sono probabili al primo giro: qualche test strumentato non gira da un po' e potrebbe fallire per davvero, che e esattamente il valore del workflow, e `SaldoAppNavigationTest`, essendo un test Compose, e il candidato piu probabile a risultare instabile su emulatore. Il workflow **non** chiude le due verifiche su device aperte delle Fasi 12 e 13: l'ADR 26 chiede l'aggiornamento in place su dati reali, che un emulatore pulito non riproduce. Nessun bump di versione: nessun file dell'app e stato toccato.

**Prossimo:** lanciare il workflow una prima volta e sistemare cio che emerge; poi verifica su device delle migration 1 -> 2 e 2 -> 3 (Fasi 12 e 13) e Fase 16.

---

## 2026-07-29 - Roadmap v2.0 riselezionata: sei fasi parcheggiate, due promosse, 17 e 19 riscritte

**Fatto:** passata completa sulle fasi rimaste con un criterio nuovo, deciso con l'utente: **una fase resta in roadmap se serve spesso o se la sua assenza si paga** (un dato sbagliato, un dato che si puo creare e non correggere, un backup perso), valutata sull'utilita generale in vista di una pubblicazione sullo store e non sull'uso personale. Il criterio e ora scritto nell'intro della Roadmap v2.0.

Sei fasi passano in "Fasi da valutare", **ognuna con la propria motivazione in testa** e conservando il proprio numero: 18 commissioni sui trasferimenti, 20 analisi avanzate, 21 export PDF/Excel/Sheets, 27 pagamento parziale dell'estratto, 28 arrotondamento spiccioli, 29 report periodico. Due idee delle "Note e appunti" diventano fasi da fare: **Fase 32** (tile delle Impostazioni rapide, il punto di ingresso piu frequente possibile, riusa la sheet di `QuickEntryActivity` dell'ADR 32) e **Fase 33** (inserimento rapido testuale, con il vincolo non negoziabile che il parser precompila e non salva mai da solo). La roadmap v2.0 resta 16, 17, 19, 22, 32, 33, piu la Fase cloud opzionale e la 23 di rilascio; la v3.0 resta 24, 25, 26.

Riscritte due fasi. **Fase 17 multi-valuta**: aggiunte le tre condizioni di progetto da fissare nell'ADR (nessun importo convertito persistito, conversione al tasso della data del movimento, stima sempre dichiarata con la data del tasso), il paragrafo su rete e filosofia e la riga di privacy da portare in VISION. **Fase 19 rilevamento ricorrenze**: riscritta intorno al vincolo "zero lavoro a riposo e minimo anche a hub aperto", con la selezione dei candidati fatta da SQL e non in Kotlin, tetti dichiarati, cache con firma del registro e l'azione esplicita come primo cittadino.

**Decisioni:** la Fase 25 (acquisti a rate) resta da fare, contro la mia valutazione precedente: il pagamento a rate e ordinario e il costo e una colonna additiva piu un contatore. La Fase 19 era stata omessa dallo scan precedente, errore mio, e rientra. La Fase 24 resta in v3.0 pur non servendo all'utente (il suo mese e quello di calendario): la motivazione e generale, lo stipendio a fine mese e la norma. La Fase 16 resta, ma con la motivazione cambiata: non e uso quotidiano, e la chiusura di un buco **create-only**, perche l'app fa creare tag che poi non fa correggere, ed e la fase piu economica rimasta. Scartata invece l'idea di mostrare i tag sulle righe del registro: la riga porta gia avatar, categoria, descrizione, importo, icona ricorrenza ed etichetta rimborso, e le Fasi 10.12 e 10.17 hanno lavorato per tenerla pulita. Le sei fasi parcheggiate **non vengono rinumerate**: rinumerarne sei rifarebbe la mappa riga-per-riga del documento di review e le voci storiche del devlog senza guadagno, e le due sezioni restano comunque in ordine crescente.

**Verificato:** lint strutturale su PLANNING (nessuna riga vuota doppia, nessun heading senza spaziatura, link relativi tutti risolti, line ending uniformi), struttura delle sezioni riletta a valle dell'assemblaggio. Allineati il gate della Fase 23, l'intro della v3.0, "Note e appunti", VISION (roadmap v2.0, sezione Export, nota sulle commissioni nel modello del trasferimento), README e il documento della review, dove la tabella dei candidati marca le sei righe parcheggiate e la sezione di smistamento riporta l'esito nuovo. Nessun bump di versione: modifica di sola documentazione.

**Prossimo:** verifica su device delle migration 1 -> 2 e 2 -> 3 (Fasi 12 e 13), poi Fase 16 (gestione tag), la piu economica della roadmap.

---

## 2026-07-29 - Rimborsi collegati fra le fasi da valutare, riscritti e divisi in due parti

**Fatto:** i rimborsi collegati alla spesa originale escono dalla roadmap v2.0. La fase diventa la **Fase 31** in "Fasi da valutare" e viene riscritta a partire da una lettura del codice che toccherebbe, divisa in due parti da decidere separatamente: **A**, il collegamento e l'allineamento della categoria, e **B**, la riattribuzione al mese e alla categoria della spesa madre. Riferimenti aggiornati: ordine di esecuzione delle fasi v2.0, gate della Fase 23 (le migration reali sono solo delle Fasi 12 e 13), VISION (sezione Rimborsi e roadmap v2.0), README e il documento della review, dove la riga 5 e il limite 3 della sezione 3 riportano il nuovo esito. Nell'occasione, dal README e stata tolta la voce "movimenti futuri con promemoria" dalla roadmap futura: e implementata dalla Fase 13 ed e gia descritta fra le funzionalita.

**Decisioni:** decisione di prodotto dell'utente, con un criterio dichiarato: prima le funzionalita di uso quotidiano, poi quelle di nicchia. Concordata dopo una correzione di rotta mia: avevo proposto di consegnare la sola parte A perche "riparava un difetto frequente", e alla verifica nel codice l'argomento non tiene. Con il flag rimborso attivo `TransactionEditorViewModel` restringe gia il picker alle sole categorie di spesa, quindi non c'e un comportamento sbagliato dell'app: resta il caso in cui l'utente scelga una categoria di spesa diversa da quella originale, cioe un errore di classificazione su un'operazione da poche volte l'anno. La fase si sposta intera perche nessun pezzo e consegnabile da solo (validazione, indicatore di riga, elenco dei rimborsi ricevuti e allineamento della categoria dipendono tutti dal collegamento): la divisione vive dentro la fase parcheggiata, non fra roadmap e sezione da valutare. Nessun ADR nuovo, e la fase non ne aveva uno da sospendere.

**Problemi:** nessuno, ma la rilettura del codice ha fatto emergere quattro cose che la checklist originale non nominava e che ora sono scritte nella fase: la FK self-referenziale rompe il `insertAll` unico del restore se un rimborso precede la propria spesa madre nella lista (oggi funzionerebbe solo perche gli id crescono nel tempo); l'undo reinserisce la spesa madre ma non ripristina i link dei figli, che la FK ha azzerato, e vale anche per l'eliminazione in blocco; la parte B tocca una dozzina di query aggregate con self-join e `COALESCE` sia nella finestra temporale sia nella chiave di raggruppamento, spostando la finestra da colonna indicizzata a espressione su join; e il watermark mensile delle notifiche di soglia resta appeso se il consumato di un mese chiuso cala. La parte B porta anche tre obiezioni di merito, ora scritte nella fase: contraddice il precedente della Fase 10.14 (le statistiche non si riscrivono retroattivamente), rompe l'invariante dell'ADR 18 se si prova a separare budget e statistiche, e il suo beneficio riguarda il solo caso del rimborso a cavallo di due mesi. Nessun bump di versione: modifica di sola documentazione.

**Prossimo:** verifica su device delle migration 1 -> 2 e 2 -> 3 (Fasi 12 e 13), poi Fase 16 (gestione tag dedicata), che e la prima della roadmap v2.0 dopo lo spostamento.

---

## 2026-07-29 - PLANNING sfoltito: da 1065 a 947 righe

**Fatto:** giro di pulizia su PLANNING, che aveva raggiunto 1065 righe e 222 KB. Il file scende a 947 righe e 187 KB (-16% in byte) senza perdere una decisione. Interventi, nell'ordine del peso tagliato: le cinque fasi widget (10.18-10.21 e 11.1), che da sole erano il 17% del file, sono consolidate da 104 a 53 righe, tenendo com'e il widget oggi e lasciando al devlog i sei giri di fix su device e i percorsi abbandonati (Responsive -> Exact -> Responsive, opacita aggiunta e rimossa due volte, colore di sfondo custom valutato e scartato due volte); rimosse le 54 annotazioni `versionCode X -> Y, versionName Z -> W` dalle fasi chiuse (restano dove la versione e il deliverable, Fasi 11.5 e 23), le 10 ripetizioni del gate di build e gli 8 hash di commit; rimosse le 12 note "(da eseguire su device)" dentro fasi spuntate, chiuse dalla verifica della Fase 11.5; tabella ADR riordinata per numero (era 1-23, 26, 25, 27-30, 32, 24, 33-36, 31, 37-39) e riga dell'ADR 16, interamente barrata, ridotta a un rimando all'ADR 31; backlog della Roadmap v2.0 (25 righe di puntatori alle fasi) ridotto alle due voci senza fase propria e unificato sotto un solo titolo con le fasi; "Strategia di test" e le checkbox mai spuntate della Definition of Done sostituite da un rimando a CLAUDE.md; da "Note e appunti" via le cinque voci barrate gia implementate; Fase 9.16 ridotta all'import CSV, l'unica voce con contenuto; checklist di release della Fase 11.5 (48 righe, tutte spuntate) compressa in tre voci di esito, dato che la procedura viva e quella della Fase 23; compressi i racconti dei bug gia fixati della Fase 10.14 e la diagnosi al bytecode del `DatePickerDialog` nella 10.17.

**Decisioni:** il criterio e stato: le fasi ancora da implementare non si toccano, e non si cancella niente che non sia ridondante, superato o gia scritto altrove. Quello che ha reso possibile il taglio grosso e la verifica che le fasi completate fossero diventate un secondo devlog: le diagnosi al bytecode del widget (`AppWidgetSession` che non richiama `provideGlance`, `taskAffinity`, `DatePickerDialog` che dispone in un `Box`) stanno tutte in [devlog-2026-07-28.md](devlog-2026-07-28.md), e le conclusioni permanenti di quel lavoro sono negli ADR 32 e 37, quindi in PLANNING erano copie. Due titoli di fase sono stati cambiati perche nominavano cose poi rimosse (10.19 non parla piu di opacita, 10.20 non parla piu di totale per conto); i numeri restano. Corrette due affermazioni diventate false: l'ADR 16 e citato come vigente in Fase 6.5 e 10.12 mentre l'ADR 31 lo ha ritirato, e l'ADR 5 dichiarava Drive come destinazione del backup, superato dagli ADR 13 e 17. La separazione degli ADR in un file dedicato resta da fare: sono 33 KB, il 18% di quel che rimane, ed e il prossimo taglio strutturale.

**Verificato:** lint strutturale sul file (nessuna riga vuota doppia, nessun heading senza spaziatura, tabella ADR a 39 righe, 68 fasi tutte presenti con numerazione contigua), tutti i link relativi risolvono a file esistenti, nessun riferimento a fasi inesistenti, line ending uniformi. Presenti dopo il taglio tutti i termini portanti campionati (ADR 32/37, deroga a `MoneyColors`, `taskAffinity`, ALPHA_8, `distinctTypesForCategory`, le sei "Decisione di prodotto"). Nessun bump di versione: modifica di sola documentazione.

**Prossimo:** verifica su device delle migration 1 -> 2 e 2 -> 3 (Fasi 12 e 13), poi Fase 15 (rimborsi collegati alla spesa originale).

---

## 2026-07-29 - Allegati fuori dal piano: nuova sezione "Fasi da valutare"

**Fatto:** gli allegati fotografici ai movimenti non si implementano. La fase esce dalla roadmap v2.0 e diventa la **Fase 30** in una sezione nuova di PLANNING, "Fasi da valutare", in fondo al documento: checklist integrale, con in testa il motivo per cui non è pianificata. La Fase 14.5 (blocco app) diventa **Fase 14**, così la numerazione della roadmap resta contigua senza buchi. Riferimenti allineati: voce del backlog v2.0 rimossa, intro delle fasi v2.0, Fase 21 (export), Fase 22 (cifratura: non ha più il vincolo d'ordine e i suoi test perdono lo zip), Fase 23 (migration reali dalle Fasi 12, 13 e 15), nota della review in "Note e appunti", più VISION (sezione Allegati, campo del modello, roadmap), README e i numeri di fase nel documento della review.

**Decisioni:** decisione di prodotto. I due dubbi di partenza (libreria nuova, permesso fotocamera) erano già risolti dall'ADR 35, che esclude entrambi; quello che resta è che un allegato è archiviazione e non risponde alle due domande dell'app, con il rischio concreto di restare inutilizzato, e che il costo non è riducibile, perché il backup diventa uno zip e senza quello un ripristino restituirebbe foto morte. L'ADR 35 **non** viene toccato: resta la decisione di design della fase, come gli ADR delle altre fasi non ancora implementate, e non si aggiunge un ADR per l'esclusione. Il motivo sta scritto in un punto solo, la fase stessa: nessun rimando né spiegazione dello spostamento sparsa nel documento, per tenere la roadmap cronologica e leggibile. Il punto sulla cifratura dello zip è stato spostato dalla Fase 22 alla checklist della Fase 30, dove serve solo se la fase verrà ripresa.

**Problemi:** nessuno. Le voci precedenti di questo devlog citano la fase del blocco app col numero vecchio (14.5) e le note di rilascio della 1.0.0 elencano gli allegati fra le cose in roadmap: sono documenti storici e non si riscrivono. Nessun bump di versione: modifica di sola documentazione.

**Prossimo:** verifica su device delle migration 1 -> 2 e 2 -> 3 (Fasi 12 e 13), poi Fase 15 (rimborsi collegati alla spesa originale).

---

## 2026-07-29 - CSV: controparte, esclusione dalle statistiche e rimborso

**Fatto:** chiusa la nota lasciata aperta dalla Fase 12, allargando il perimetro ai tre flag del movimento che il CSV perdeva. Tre colonne nuove dopo "Nota" e prima di "Ricorrente": **Controparte**, **Escluso dalle statistiche**, **Rimborso**. Export: `CsvColumnLabels` e `TransactionCsvBuilder` estesi, il parametro `recurringMark` diventa `yesMark` perché ora quattro colonne condividono lo stesso valore (`csv_value_recurring` sostituita da `csv_value_yes`); la controparte passa da `CsvFormulaGuard` come gli altri campi di testo. Import: tre voci nuove in `CsvField` con i rispettivi alias IT/EN, `CsvFieldParsers.parseFlag` (tollerante su `Sì`/`Yes`/`X`/`1`/`true`, falso su tutto il resto), tre campi nuovi su `PendingMovement`, `TransactionCsvAnalyzer.resolveMarks` e la scrittura dei tre valori in `TransactionsCsvImporter.insertMovement`, che finora non impostava mai `isExcludedFromStats`. Nuovo `RowAdjustmentCode.COUNTERPARTY_DROPPED`. Guida utente aggiornata ([esportazione-importazione-csv.md](../docs/guida-utente/esportazione-importazione-csv.md) e [crediti-e-debiti.md](../docs/guida-utente/crediti-e-debiti.md), che dichiarava l'assenza della colonna). Bump a versionCode 157, versionName 1.0.5.

**Decisioni:** l'import applica le stesse regole dell'editor invece di fidarsi del file: una controparte forza `isExcludedFromStats` a on (ADR 34, prestare non è spendere), e solo spese ed entrate possono averne una. Su un trasferimento o una rettifica il nome viene lasciato cadere **e segnalato**, perché lì si perde davvero un'informazione; i due flag sui tipi che non li ammettono sono invece normalizzati in silenzio, dato che non ne portano (trasferimenti e rettifiche sono già fuori dalle statistiche per costruzione, e solo un'entrata può essere un rimborso). `MovementSignature` resta invariata di proposito: infilarci la controparte farebbe sì che un file esportato prima delle colonne nuove non riconosca più i movimenti da cui proviene e li reimporti in doppio. Nessuna opzione nuova nel foglio di import: la controparte è testo libero sul movimento, non un'entità da creare come conti, categorie e tag (ADR 34, niente anagrafica). Un token non riconosciuto in una colonna flag vale sempre "no", così un contenuto inatteso non attiva mai un flag per sbaglio. La colonna dell'esclusione viene scritta anche quando è implicata dalla controparte: deve reggere da sola per i movimenti esclusi a mano, che la colonna della controparte non descrive.

**Problemi:** nessuno. Il timore annotato alla fine della Fase 12 ("tocca il mapping automatico delle colonne") si è ridimensionato alla rilettura: `CsvHeaderMapper` associa per nome normalizzato contro un set di alias per campo e richiede solo data e importo, quindi aggiungere campi è additivo e nessun file esistente cambia comportamento.

**Verificato:** `assembleDebug`, `testDebugUnitTest` (793 test, 0 falliti), `lint` e `detekt` verdi in locale. Nuovi test: quattro casi in `TransactionCsvBuilderTest` (prestito con controparte ed esclusione, movimento ordinario con le tre colonne vuote, rimborso, controparte che sembra una formula) più l'aggiornamento delle righe attese; sette in `TransactionCsvAnalyzerTest` (esclusione forzata dalla controparte, rientro in entrata, controparte scartata su un trasferimento con la segnalazione, flag di esclusione da solo, rimborso letto solo sulle entrate, token non riconosciuto, firma del duplicato invariata); due in `CsvFieldParsersTest` e due in `CsvHeaderMapperTest` (intestazioni nuove nelle due lingue, file senza le colonne nuove che continua a mappare).

**Prossimo:** invariato rispetto alla voce precedente: verifica su device delle migration, poi Fase 14 (allegati ai movimenti).

---

## 2026-07-28 - Fase 13: movimenti futuri, scadenze e stime allineate

**Fatto:** ADR 36 implementato. Due colonne nuove su `transactions` (`hasReminder`, `lastReminderEpochDay`) con `MIGRATION_2_3`, `SALDO_DATABASE_VERSION` a 3 e `3.json` esportato; campi additivi anche nel backup, versione del file invariata. Nuova query `TransactionDao.observeAfter(startEpochDay)` per i movimenti confermati con data futura (giorno locale per riga, ADR 7), più la scansione dei promemoria dovuti e l'avanzamento del watermark con un `UPDATE` mirato. Dominio: `UpcomingMovement`/`UpcomingOrigin`/`UpcomingLedger`, `ObserveUpcomingMovementsUseCase` (futuri confermati + pending in una lista sola) e `CheckDueMovementRemindersUseCase`. `BalanceForecastCalculator` riscritto: parte dal saldo "ad oggi" invece che dal saldo di testata e applica alla loro data i movimenti futuri, le occorrenze pending e le regole ricorrenti, con `upcomingNetByDay` per la riduzione a effetto netto sul totale e `materializedOccurrences` come guard sul doppio conteggio. Nuova `feature/upcoming` (schermata "In arrivo") che assorbe la coda di conferma: `PendingMovementsScreen`/`PendingMovementsViewModel` rimossi, sheet di conferma e skip spostati. Card Dashboard opzionale dietro il nuovo switch, editor movimento con l'interruttore "Ricordamelo" visibile solo con data futura, riga di collegamento nell'hub Ricorrenze, worker giornaliero esteso. Stringhe IT/EN, pagina di guida utente [in-arrivo.md](../docs/guida-utente/in-arrivo.md), righe nel README. Bump a versionCode 156, versionName 1.0.4.

**Decisioni:** la collocazione dell'elenco era l'unico punto aperto della fase, e la premessa scritta in PLANNING non ha retto alla verifica: l'hub Ricorrenze **non** ospitava la coda "Da confermare" (`PendingMovementsScreen` era una route a sé raggiunta solo dalla card della Dashboard, e viveva in `feature/recurring`, da cui l'impressione). Tolto quell'argomento la tab non si giustifica: le tre tab dell'hub sono una sola tassonomia, regole per tipo di movimento, e una quarta metterebbe istanze accanto a regole nella stessa riga; l'hub sta inoltre in Impostazioni > Gestione, troppo in profondità per una cosa da consultazione quotidiana. Da qui la schermata propria, e soprattutto l'assorbimento della coda di conferma: il contenuto era lo stesso, e consegnare la fase senza toccarla avrebbe lasciato due schermate con gli stessi movimenti raggiunte da due card della stessa Dashboard. La camminata del forecast è stata riancorata al saldo "ad oggi": prima partiva dal saldo di testata, che porta già i movimenti futuri, quindi li applicava tutti insieme al primo giorno della coda e staccava la coda dal punto in cui finisce la linea continua. Il guard sulle occorrenze materializzate è esplicito e non si affida al solo floor `lastGeneratedDate`: costa poco ed è l'unico punto in cui un movimento e la regola che lo ha prodotto possono contarsi due volte. Il promemoria riusa l'anticipo del radar pre-rinnovo invece di introdurne uno proprio, il suo interruttore globale lo governa, e con i promemoria disattivati l'editor lo dichiara invece di promettere una notifica che non arriverebbe. I due totali della schermata restano separati, come nei crediti e debiti: 300 in uscita e 300 in entrata non sono "non succederà niente".

**Problemi:** nessuno bloccante. Un punto di attenzione risolto per scelta: una pending datata nel passato non ha un giorno futuro su cui cadere, e viene applicata al primo giorno della coda invece di essere scartata, perché è denaro impegnato che non ha ancora lasciato il conto; scartarla renderebbe la stima ottimista esattamente del suo importo.

**Verificato:** `assembleDebug`, `testDebugUnitTest` (778 test, 0 falliti), `lint` e `detekt` verdi in locale. Nuovi test: 11 casi in `BalanceForecastCalculatorTest` (ancoraggio, movimento futuro isolato, nessun doppio conteggio più il contro-test senza guard, pending del mese, oltre il mese, gambe dei trasferimenti, conti esclusi, pending nel passato, finestra vuota), `UpcomingViewModelTest` (ordinamento, origini, data dell'occorrenza, totali per tipo e valuta, filtro dalla route, filtrato-vuoto, più i quattro casi di conferma ereditati dalla schermata rimossa), `CheckDueMovementRemindersUseCaseTest` (finestra, giorni residui, watermark, promemoria disattivati), tre casi in `DashboardViewModelTest` (ancoraggio al saldo di oggi, conto fuori dal totale, preview della card), sei in `TransactionEditorViewModelTest` (sezione condizionata alla data futura, salvataggio, watermark conservato e riarmato, dirty detection), round-trip del backup. Strumentato nuovo `TransactionDaoUpcomingTest`, che copre anche la promessa esplicita della fase: il movimento futuro entra nel saldo del conto ma resta fuori dal saldo "ad oggi", dalle statistiche e dalla spesa di budget del mese. Resta da fare su device: `MigrationsTest` strumentato e aggiornamento in place sopra la 1.0.3, per vedere la migration 2 -> 3 applicata su un database vero.

**Prossimo:** verifica su device della migration, poi Fase 14 (allegati ai movimenti, l'unica delle quattro che tocca il formato di backup).

---

## 2026-07-28 - Fase 12: crediti e debiti verso persone

**Fatto:** ADR 34 implementato. Un solo campo nuovo sullo schema (`transactions.counterparty`, TEXT nullable con indice) e la prima migration reale del progetto: `MIGRATION_1_2`, `SALDO_DATABASE_VERSION` a 2, `2.json` esportato, `MigrationChainTest` che ora verifica una catena non vuota. Dominio: `CounterpartyTotal` (aggregato grezzo per grafia e valuta, dalla nuova query `observeCounterpartyTotals`), `CounterpartyBalance`/`CounterpartyLedger` (persona, posizioni per valuta, totali separati) e `ObserveCounterpartyBalancesUseCase`, che fonde le grafie della stessa persona con `CounterpartyNames`. Editor movimento: sezione "Prestito o debito" con interruttore, campo controparte con suggerimenti dai nomi già usati e banner che spiega il verso; l'attivazione forza l'esclusione dalle statistiche e disabilita il relativo interruttore, la disattivazione restituisce all'utente il valore che aveva scelto prima. Nuova schermata `feature/counterparties` (Impostazioni > Gestione): hero con i due totali separati, riga per persona con posizione aperta, numero di movimenti, ultima attività e azione di rientro precompilata nel verso opposto; il tap apre il drill-down dei movimenti di quella persona. Card Dashboard opzionale dietro il nuovo switch della sezione Dashboard. Filtri: nuovo termine `counterparty` nel motore (confronto sulla chiave normalizzata) e controparte inclusa nella ricerca testuale del registro. Backup: campo additivo, versione del file invariata. Stringhe IT/EN, pagina di guida utente [crediti-e-debiti.md](../docs/guida-utente/crediti-e-debiti.md), riga nel README. Bump a versionCode 155, versionName 1.0.3.

**Decisioni:** la controparte resta una stringa e non diventa una tabella "persone" (ADR 34), quindi la fusione delle grafie è lavoro di dominio: `CounterpartyNames.key` normalizza maiuscole, accenti e spazi, e la grafia mostrata è quella del movimento più recente, così correggere un nome una volta lo corregge ovunque. Le valute non si sommano mai: una persona può avere una posizione per valuta, i due totali contano solo la valuta principale e il resto è segnalato con una riga, come già fanno gli obiettivi di risparmio. I due totali non si compensano mai fra loro: 200 prestati a uno e 200 ricevuti da un altro non sono "non devo niente". `FilteredTransactionsRoute` accetta ora estremi temporali nulli, che valgono "tutto lo storico": il drill-down di una persona non ha senso con una finestra, e riusare la schermata esistente costava meno di scriverne una nuova. La card in Dashboard non ha lo stato vuoto con invito che hanno budget e obiettivi: senza niente di aperto sparisce, perché una card sui prestiti è rumore per chi non presta denaro. L'azione di rientro precompila e basta: importo residuo e verso opposto, ma la scrittura la conferma l'utente, che è l'unico a sapere quanto e quando è rientrato davvero.

**Problemi:** nessuno bloccante. Un punto di attenzione: la validazione richiede un nome quando l'interruttore è attivo, altrimenti il movimento resterebbe fuori dalle statistiche e fuori anche dalla schermata dei crediti, cioè invisibile ovunque.

**Verificato:** `assembleDebug`, `testDebugUnitTest` (744 test, 0 falliti), `lint` e `detekt` verdi in locale. Nuovi test: `ObserveCounterpartyBalancesUseCaseTest` (rientri parziali, sole restituzioni, grafie diverse, multi-valuta, ordinamento, valuta principale esplicita), `CounterpartyActionsTest` (verso e importo del rientro, drill-down senza finestra), sei casi nuovi in `TransactionEditorViewModelTest` (flag forzato e restituito, validazione, trasferimento che azzera la controparte, precompilazione, suggerimenti, dirty detection), tre in `TransactionFilterEngineTest`, round-trip di backup e mapper. Resta da fare su device: `MigrationsTest` strumentato e aggiornamento in place sopra la 1.0.2 con dati reali, per vedere la migration 1 -> 2 applicata su un database vero.

**Prossimo:** verifica su device della migration, poi Fase 13 (movimenti futuri, scadenze e stime allineate).

---

## 2026-07-28 - Smistamento completo della review finanziaria: Fasi 15-22 e Roadmap v3.0

**Fatto:** la tabella dei candidati di [docs/review-funzionalita-finanziarie-2026-07-27.md](../docs/review-funzionalita-finanziarie-2026-07-27.md) è ora interamente smistata in PLANNING, su decisione esplicita dell'utente. Le voci della review già presenti nel backlog v2.0 diventano fasi dettagliate da eseguire prima della release: Fase 15 rimborsi collegati alla spesa originale, 16 gestione tag dedicata, 17 multi-valuta con conversione automatica, 18 commissioni sui trasferimenti, 19 rilevamento automatico delle ricorrenze, 20 analisi avanzate, 21 export PDF/Excel/Google Sheets, 22 cifratura del backup con passphrase. I candidati restanti sono pianificati in una nuova sezione "Roadmap v3.0", dopo la fase di release: Fase 24 budget con periodo personalizzato e riporto, 25 acquisti a rate e numero di ripetizioni, 26 split su più categorie, 27 pagamento parziale dell'estratto carta, 28 arrotondamento degli spiccioli, 29 report periodico ricorrente. La fase di release v2.0 passa da "Fase 15" a "Fase 23" (riferimenti aggiornati nelle Fasi 9 e 11.5 e nel gate della release, che ora richiede le Fasi 12-22); ogni riga della tabella e ogni nota della review (funzioni esistenti da riusare, cose da non implementare) è riportata nella fase corrispondente. Aggiornati anche il backlog v2.0 (puntatori alle fasi), la nota in "Note e appunti", la sezione roadmap del README e il documento di review, che ora chiude con la sezione "Smistamento completato" e l'esito riga per riga.

**Decisioni:** distinzione v2.0/v3.0 scelta dall'utente: in v2.0 solo i candidati che erano già nel backlog, tutto il resto dettagliato subito ma collocato dopo la release, così nessuna nota della review va persa e la v2.0 resta finita. Il documento di review si tiene (contiene la tabella "già coperte, da non implementare" e la mappa delle semantiche del denaro, che non vivono altrove) e prende la data nel nome del file, `review-funzionalita-finanziarie-2026-07-27.md`: una review futura sarà un documento nuovo con la propria data, questo non si riapre. Restano esclusi payee e sottocategorie, come raccomanda la review stessa; il backup cloud resta nella sua fase da valutare. Le nuove fasi non hanno ADR: ogni fase elenca le decisioni di design da proporre come ADR all'avvio (le più delicate: attribuzione temporale dei rimborsi collegati nelle query statistiche, provider e cache dei tassi nella Fase 17, che è l'unica a portare la rete fuori dal perimetro backup/export, spesa collegata vs campo fee nella Fase 18, tabella delle fette nella Fase 26).

**Problemi:** nessuno. Verificato prima dello smistamento che nessun candidato fosse già stato implementato nel frattempo (il PIN della riga 20 sì, Fase 14.5) e riverificato nel codice il limite 2 della sezione 3 della review: i budget filtrano per valuta in `ObserveBudgetProgressUseCase` e l'unica traccia in UI è l'hint dell'editor, quindi la segnalazione è corretta e la chiusura è un punto della Fase 17. Nessun bump di versione: modifica di sola documentazione.

**Prossimo:** Fasi 12-14 nell'ordine pianificato, poi le nuove 15-22.

---

## 2026-07-28 - Fase 14.5: blocco app con PIN, biometria e FLAG_SECURE

**Fatto:** primo punto della Roadmap v2.0 consegnato dopo la release 1.0.0 (ADR 39, nuova Fase 14.5 in PLANNING). Layer `core/common/applock`: `PinHasher` (PBKDF2-HMAC-SHA256, salt casuale, 150k iterazioni salvate accanto all'hash), `AppLockRepository` su un DataStore dedicato `app_lock` con corruption handler, `AppLockManager` (stato EVALUATING/LOCKED/UNLOCKED, cooldown progressivo persistito: 30s dopo 5 errori, raddoppio, tetto 5 minuti), `ForegroundTracker` puro + `AppLockLifecycleObserver` per il re-lock all'uscita dal foreground. UI in `feature/applock`: lock screen come overlay sopra il Crossfade di MainActivity (i back stack Nav3 sopravvivono al re-lock), `PinKeypad` dedicato con slot biometrico, `PinIndicator` a 6 pallini con shake e haptic, `PinEntryPane` condiviso, schermata Sicurezza raggiunta da una nuova sezione delle Impostazioni (setup crea+conferma, cambio PIN, switch biometrico confermato da un prompt reale, blocco automatico Subito/1 min/5 min, FLAG_SECURE indipendente). Biometria con il `BiometricPrompt` del framework (`BIOMETRIC_STRONG`), permesso normale `USE_BIOMETRIC` nel manifest. La sheet del widget è bloccata dallo stesso manager; FLAG_SECURE applicato a tutte e tre le activity. `EraseAllDataUseCase` rimuove il lock con una chiamata esplicita. Le primitive delle righe impostazioni sono state estratte in `core/designsystem/component/SettingsRows.kt` e riusate da Impostazioni e Sicurezza. Bump a versionCode 153, versionName 1.0.1.

**Decisioni:** zero dipendenze nuove: il framework `BiometricPrompt` esiste da API 28 e minSdk 33 lo copre con un solo code path, mentre la androidx stabile avrebbe richiesto `FragmentActivity` (e il supporto ComponentActivity è solo in alpha); `lifecycle-process` sostituita da un tracker di ~20 righe su `ActivityLifecycleCallbacks`, che esclude i cambi di configurazione via `isChangingConfigurations`. Store separato così "cancella tutti i dati" rimuove il PIN per decisione scritta e non per effetto collaterale di `clear()`, e l'hash non entra mai nel backup JSON. Fail-closed all'avvio (superficie opaca finché il gate non decide, inversione dichiarata del fail-open dell'onboarding) ma con il limite onesto: store corrotto = lock disattivato, mai app brickata. PIN fisso a 6 cifre con auto-submit (scelta utente, come biometria framework e widget bloccato). Nessun recupero PIN: app offline, la biometria è la via alternativa, altrimenti si cancellano i dati dell'app; scritto nell'hint di attivazione e nella guida utente, non sul lock screen. Il PIN in corso di digitazione vive solo nel ViewModel, mai in SavedStateHandle.

**Problemi:** nessuno bloccante. Due dettagli da conoscere: una Surface overlay non consuma i tocchi da sola, serve un `pointerInput` che ingoia il gesto (altrimenti i tap sulle aree vuote passerebbero all'app sotto); il contenuto coperto perde anche la semantica (`clearAndSetSemantics`) così TalkBack non attraversa la UI dietro il lock.

**Verificato:** verifica statica in locale (nessun SDK Android sulla macchina), build e test demandati alla CI GitHub al push (`assembleDebug testDebugUnitTest lint detekt`). Nuovi unit test JVM: `PinHasherTest`, `AppLockManagerTest`, `ForegroundTrackerTest`, `LockViewModelTest`, `SecurityViewModelTest`, più l'estensione di `EraseAllDataUseCaseTest`. Resta la checklist su device elencata nella Fase 14.5 (biometria, cooldown, re-lock, FLAG_SECURE, widget, TalkBack).

**Prossimo:** verifica su device della checklist della Fase 14.5; poi le Fasi 12-14 nell'ordine pianificato.

---

## 2026-07-28 - Fase 11.1: anteprime del picker statiche, residuo a zero

**Fatto:** dalla prova sul launcher e emerso che le card del picker mostravano le anteprime **generate** (`setWidgetPreviews`, API 35): categorie reali dell'utente, ma tile senza icone e bottoni della barra con i glifi mancanti. Rimosso l'intero percorso generato: `WidgetPreviews` e il suo `WidgetPreviewWorker`, la chiamata in `SaldoApplication.onCreate`, gli override `previewSizeMode` e `providePreview` dei due widget, `provideQuickAddPreview`, i bucket `PreviewBucket`/`PreviewRowBucket` e `WidgetEntryPoint.userPreferences()`, rimasto senza chiamanti. Il picker torna al solo `previewLayout`, e quello della griglia e stato ridisegnato come mock statico: selettore Spesa/Entrata piu due file di quattro tile arrotondate, quattro tinte dai token `system_accent*` con variante `values-night`. Nessuna icona, nessun nome di categoria, niente letto dal database. Bump a versionCode 152, versionName fermo a 1.0.0.

**Decisioni:** scelta utente fra quattro alternative, presa quella che azzera il costo e tiene un'anteprima somigliante. La ragione tecnica per cui il percorso generato non era sanabile a buon mercato: l'anteprima non e una risorsa dell'app ma stato tenuto da `system_server`, che la butta via a ogni aggiornamento in place e a ogni riavvio, mentre `setWidgetPreview` accetta circa due chiamate l'ora per provider. Da qui il check al cold start, la lettura del DB per comporla e il worker di retry, cioe tutto cio che l'ADR 37 aveva dovuto ammettere come "unico residuo": ora quel residuo non c'e piu. L'ADR e stato riscritto di conseguenza e in modo piu vincolante: il livello raggiunto e dichiarato un tetto e non un traguardo, il punto (a) elenca cosa l'app non deve fare a riposo con un criterio verificabile, e un punto (b) nuovo mette le anteprime generate fuori scope in modo definitivo, con la causa tecnica scritta nella colonna delle motivazioni. Quella causa viveva nel KDoc di `WidgetPreviews`, che con questo giro sparisce: senza trascriverla, la prima persona che rilegge il piano fra sei mesi rifarebbe esattamente il lavoro appena tolto. Il mock e volutamente povero di elementi: il picker inflaziona il `previewLayout` come RemoteViews, e le due volte in cui questa superficie ha sbagliato a disegnare era per un drawable troppo furbo (adaptive icon), quindi shape drawable e viste dell'allow-list e nient'altro. Le anteprime generate gia pubblicate sul device spariscono da sole al primo aggiornamento: azzerando `generatedPreviewCategories`, il sistema fa ricadere il launcher sul `previewLayout`.

**Problemi:** nessuno. Da sapere: l'anteprima della griglia ora e dichiaratamente un segnaposto e non mostra le categorie vere, il che e anche l'unica scelta onesta per una card che il sistema disegna prima che un utente esista.

**Verificato:** `assembleDebug testDebugUnitTest lint detekt` in locale. Su device restano da confermare le due card del picker in chiaro e scuro e la sparizione delle vecchie anteprime dopo l'aggiornamento (checklist della Fase 11.1).

**Prossimo:** checklist di verifica su device, poi il tag `v1.0.0`.

---

## 2026-07-28 - Riga di copyright nella schermata Informazioni

**Fatto:** sotto "Sviluppata da Callback Dev" compare `© 2026 Fiorenzo Brioni`, come nell'About di Snake (l'altro progetto Android dello stesso autore). Nuova stringa `about_copyright` in `values/strings.xml` con `translatable="false"`, `bodySmall` in `onSurfaceVariant` dentro `AppIdentity`, due dp di spazio sopra: sta sotto la riga dell'autore come una didascalia, senza contendere gerarchia al nome dell'app.

**Decisioni:** stringa non traducibile e presente nel solo `values`, come gia si fa per `about_library_names`: un nome proprio e un anno sono identici in ogni lingua, e duplicarli in `values-it` creerebbe due punti da tenere allineati per niente. Anno fisso nella risorsa e non calcolato a runtime: il copyright si riferisce all'anno di pubblicazione, non alla data in cui l'utente apre la schermata. `versionCode` a 151 con `versionName` fermo a 1.0.0: il codice identifica la build e deve avanzare perche il device di test aggiorni in place, il nome identifica il rilascio e resta quello che verra taggato.

**Problemi:** nessuno.

**Verificato:** `assembleDebug testDebugUnitTest lint detekt` in locale. Resa della riga da confermare su device insieme al resto della checklist della Fase 11.5.

**Prossimo:** invariato, la checklist di verifica su device e poi il tag `v1.0.0`.

---

## 2026-07-28 - La fase di release v1.0 diventa la 11.5

**Fatto:** rinumerata la fase di rilascio da "Fase 10" a "Fase 11.5" e aggiornati i riferimenti in PLANNING (nota dell'H1 delle fasi anticipate, riga del baseline profile nella Fase 9, nota sulle transizioni nella Fase 9.6, nota della Fase 15). Ora l'ordine di lettura del documento coincide con l'ordine dei numeri: 9.16, 10.0-10.21, 11, 11.5, 12, 13, 14, cloud, 15.

**Decisioni:** rilievo dell'utente, corretto: dopo lo spostamento della fase di release in fondo al blocco implementato, il documento passava da "Fase 11" a "Fase 10" andando in avanti, e "Fase 10" accanto a venti fasi numerate 10.x lasciava intendere una gerarchia che non esiste (le 10.x non sono sotto-passi del rilascio, sono funzionalita anticipate che hanno occupato quel numero prima che il rilascio arrivasse). Il suffisso .5 e gia la convenzione del file per le fasi inserite a valle (6.5, 9.5), quindi 11.5 dice esattamente la cosa giusta: il rilascio viene subito dopo l'ultima fase che rilascia. Regola ora esplicita nella nota della fase. Il costo e limitato ai riferimenti interni del piano: devlog archiviati e messaggi di commit precedenti continuano a dire "Fase 10", e restano come sono perche sono registri datati; la nota della fase lo dichiara, cosi il riferimento resta rintracciabile.

**Problemi:** nessuno.

**Verificato:** nessun riferimento residuo a "Fase 10" fuori dalla nota storica della fase e dai devlog archiviati; sequenza delle intestazioni verificata in ordine.

**Prossimo:** invariato, la checklist di verifica su device e poi il tag `v1.0.0`.

---

## 2026-07-28 - VISION riallineata alla release 1.0.0

**Fatto:** VISION.md portata in pari con la roadmap dopo la chiusura della v1.5 in PLANNING. Le etichette di versione inline seguono ora quello che e davvero uscito: budget e obiettivi di risparmio passano a v1.0, import CSV a v1.0 con la descrizione reale della funzione (riconoscimento del formato, anteprima, duplicati), i widget non sono piu "anticipati rispetto alla v1.5"; PIN, biometria, FLAG_SECURE, Excel e Google Sheets passano a v2.0. La sezione Roadmap perde il blocco v1.5 e diventa v1.0 (rilasciata, con l'elenco diviso tra perimetro MVP e anticipi) piu v2.0, con in testa la nota del rilascio su GitHub. Corretta anche la parte backup, che presentava Google Drive come "strategia principale" mentre la v1.0 ha il solo backup manuale su file: Drive e ora dichiarato rimandato (ADR 17), e il file di backup e presentato come il backup della versione, non come una seconda strada.

**Decisioni:** nessuna decisione di prodotto nuova, solo allineamento del documento a decisioni gia prese (ADR 17 e 38). Subito dopo, su richiesta utente, il termine "v1.5" e stato eliminato del tutto da PLANNING e VISION: dove serviva il concetto si parla di "rilascio intermedio fra l'MVP e la v2.0" o di "anticipi alla v1.0", cosi il documento non rimanda piu a una roadmap che non esiste. Allineate anche le due celle della review delle funzionalita finanziarie che rimandavano a quella roadmap (voci 18 e 20 della tabella dei candidati, ora "gia in roadmap v2.0"). Il termine resta solo nel devlog, che e un registro datato e non si riscrive.

**Modifiche puntuali della rimozione:** ADR 10 senza la nota storica; Fase 9.5 "anticipata alla v1.0" e il widget descritto come rimandato alla Fase 10.18 invece che "alla v1.5"; Fase 9.16 rinominata "Anticipi alla v1.0: budget, import CSV e widget"; note delle Fasi 10.18 e 10 riscritte; intestazione della Roadmap v2.0 che spiega il riassorbimento senza nominare la versione.

**Problemi:** nessuno.

**Verificato:** modifica di sola documentazione, nessun bump di versione (regola in CLAUDE.md). Nessun riferimento residuo alla v1.5 fuori dalla nota storica.

**Prossimo:** la checklist di verifica su device della fase di release (rinumerata 11.5 subito dopo, vedi la voce sopra), poi il tag `v1.0.0`.

---
