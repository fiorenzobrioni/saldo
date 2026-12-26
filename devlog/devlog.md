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

## 2026-12-26 - Il consiglio di esportare, sotto la copia di Android (2.4.35)

**Fatto:** in Backup, quando Android ha preso la copia, una riga consiglia di esportare ogni tanto un file. La guida spiega lo smarrimento, il backup avviato a mano e l'uso su più dispositivi.

**Decisioni:** nessuna notifica e il promemoria resta com'era, che tace quando Android ha preso la copia da poco. Una notifica arriverebbe al mattino, lontano da Saldo, per dire che il backup è fatto e che ne serve un altro.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa. La card guardata in Robolectric a 360 dp. Non provato su telefono.

---

## 2026-12-26 - Il piano ripulito

**Fatto:** tolte da PLANNING le Fasi 27, 28, 29, 30, 31 e 34 e quella di Google Drive, con i loro rimandi in VISION e README. Riscritte la 18 (costo collegato a un trasferimento, interessi della rata compresi), la 20 (solo anno su anno) e la 21 (solo PDF); estesa la 26 alla quota anticipata per una persona; ridotta la 35. Ritirati gli ADR 10 e 35. La Fase 60 è passata nella roadmap, dov'era il suo posto.

**Decisioni:** approvate dal committente sui pareri della review del 25 dicembre. Restano prima della 3.0 le Fasi 25, 26, 35 e 65. Una riga nelle note di PLANNING elenca ciò che è stato scartato, perché la review di luglio e la storia lo citano per numero.

**Prossimo:** la verifica su telefono di quanto fatto dal 21 dicembre.

---

## 2026-12-25 - Le rate dei prestiti nelle Statistiche (2.4.34)

**Fatto:** Fase 64. Le Statistiche dicono quanto è andato ai prestiti accanto a entrate e spese, il recap pure.

**Decisioni:** la riga segue la sua card, che copre 12 mesi, e il mese toccato nel grafico, invece del periodo scelto in alto come diceva il piano: accanto a due colonne di 12 mesi una cifra di un altro periodo si sarebbe letta male.

**Problemi:** il recap diceva "Hai messo da parte il X% delle entrate" senza togliere le rate: con 2.450 € di entrate, 1.234 € di spese e 700 € di rata dava 49% invece di 21%. Corretto.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa. Statistiche, elenco delle rate e pagina del recap guardati in Robolectric a 360 dp in italiano. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi da 61 a 64 e della 66.

---

## 2026-12-25 - Saldo nel backup di Android, per scelta (2.4.33)

**Fatto:** Fase 66, ADR 68. Un interruttore spento di default fa entrare una copia di Saldo nel backup cifrato del telefono; su un telefono nuovo la copia viene proposta al primo avvio.

**Decisioni:** Android prende un documento solo e non il database, così il ripristino è quello di sempre e lo stato del telefono vecchio non viaggia. Spegnendo, la copia si svuota invece di sparire, perché quella nel cloud venga sostituita. Una copia arrivata da un altro telefono non viene mai sovrascritta senza una risposta.

**Problemi:** nella prova sull'emulatore Android rifiutava il backup di un'app installata e mai aperta, e poi il servizio non era ancora partito: lo script apre l'app, aspetta il servizio e fallisce se il backup non avviene, altrimenti "non è uscito niente" sarebbe stato vero per il motivo sbagliato. `lint` insieme al resto si ferma a volte per un errore interno dell'analizzatore sui test strumentati; rilanciato passa.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1411 test di cui 5 saltati. `tools/check_system_backup.sh` su un emulatore API 34 col trasporto locale di Android: senza cifratura non parte niente; con la cifratura, dopo disinstallazione e reinstallazione, torna la copia identica e nient'altro; il primo avvio la propone; spenta, la copia vuota sostituisce quella presa. Non provato con un account Google né su un telefono.

**Prossimo:** la verifica su telefono delle Fasi da 61 a 63 e della 66, poi la Fase 64.

---

## 2026-12-25 - Backup automatico in una cartella (2.4.32)

**Fatto:** Fase 63. Copia giornaliera nella cartella scelta dall'utente, facoltativamente cifrata, con avvisi quando si ferma e una proposta sola in Dashboard.

**Decisioni:** oltre agli ultimi cinque giorni si tiene una copia per mese, perché cinque giorni d'uso basterebbero a sostituire tutte le copie precedenti a un errore. L'elenco delle copie scritte sta nell'app, così un telefono nuovo non sfoltisce quelle del vecchio. Il promemoria manuale continua se la cartella è sul telefono.

**Problemi:** il piano dava per possibile una cartella di Google Drive. Drive non risulta offrire le sue cartelle alle altre app, e la wiki di KeePassDX segnala link che scadono e perdite di dati scrivendo più volte su un suo file: il caso è dichiarato nella schermata e nella guida, e una strada per coprirlo è nelle note di PLANNING. In Robolectric la vecchia forma di `ContentResolver.query` non arriva a un `DocumentsProvider`: si usa quella attuale.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa. La card guardata in Robolectric in tutti gli stati, chiaro e scuro. Non provato su telefono, né con un servizio che sincronizza.

**Prossimo:** la verifica su telefono delle Fasi 61, 62 e 63.

---

## 2026-12-25 - Import dell'estratto conto e spese per tag (2.4.31)

**Fatto:** Fase 62, ADR 67. L'import CSV riconosce i movimenti già registrati con altre parole e propone le categorie dalle descrizioni passate. Le Statistiche hanno le spese per tag.

**Decisioni:** i probabili duplicati si saltano mostrando la coppia, con una spunta per importarli: né il salto silenzioso né l'importazione silenziosa sono accettabili. Le categorie chiedono che tutte le parole concordino, non solo la più forte come nella riga di testo rapida, perché una parola della banca come «pos» sarebbe sempre la più forte. La card dei tag compare solo a chi li usa.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa. Anteprima dell'import e card dei tag guardate in Robolectric a 360 dp, in italiano, l'anteprima anche nel tema scuro. Non provato su telefono, né con l'estratto di una banca vera.

**Prossimo:** la verifica su telefono delle Fasi 61 e 62, poi la Fase 63.

---

## 2026-12-25 - «Speso» è una cifra sola, la stima di fine mese corretta (2.4.30)

**Fatto:** Fase 61, dalla review di regole e funzionalità chiesta dal committente. Dashboard, Confronto mensile e widget «A colpo d'occhio» contano le spese come le Statistiche. La stima di fine mese conta le rate dei prestiti e usa il ritmo dei mesi completi. ADR 66 nuovo, dieci ADR emendati, Fasi 63, 64 e 65 scritte e non iniziate.

**Decisioni:** i totali di Movimenti e del dettaglio di un conto restano la somma delle righe mostrate: cercando «Marco» un totale a zero sopra i suoi prestiti sarebbe assurdo. Senza una settimana di spese registrate la stima non compare, invece di mostrare una cifra presa da due giorni. Il backup automatico va in una cartella scelta dall'utente e non su Google Drive.

**Problemi:** il primo giro di `lint` si è fermato per un errore interno dell'analizzatore sui test strumentati; rilanciato da solo passa.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa. Screenshot della Dashboard rigenerati e guardati: il mese (1.704,65 €) ora coincide con lo speso del budget, prima erano 1.764,65 € per una cena prestata. Non provato su telefono; i test strumentati compilano ma non sono stati eseguiti.

**Prossimo:** Fase 62, l'import CSV e i tag nelle Statistiche.

---

## 2026-12-25 - Impostazioni riordinate e Guida a capitoli (2.4.29)

**Fatto:** Fase 60, secondo passaggio. "Gestione" è il primo gruppo delle Impostazioni, gli interruttori delle schede della Dashboard hanno una pagina propria, "Sicurezza" e "Dati" sono un gruppo solo. La Guida nell'app si apre sui titoli dei capitoli.

**Decisioni:** le tavole prima e dopo sono state approvate dal committente prima di scrivere il codice. La pagina delle schede si apre da Aspetto e non da Gestione, perché dice come si presenta una schermata e non amministra dati.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1356 test di cui 5 saltati. Impostazioni, Guida e pagina delle schede guardate in Robolectric a 360 dp, nel tema scuro e con il testo al 180%. Non provato su telefono.

**Prossimo:** la verifica su telefono della Fase 60.

---

## 2026-12-25 - Impostazioni più brevi (2.4.28)

**Fatto:** Fase 60, primo passaggio. La privacy è una riga che si apre, Informazioni ha tre righe, i riconoscimenti hanno una pagina propria, i testi accanto agli interruttori sono più corti e le schede della Dashboard hanno un nome solo.

**Decisioni:** il testo di "Conversione automatica" continua a dichiarare l'uso della rete, come chiede l'ADR 40: si accorcia, non si toglie. Lo stato della riga che si apre passa a TalkBack con le azioni apri e chiudi, non con una frase in più.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1356 test di cui 5 saltati. Impostazioni e Riconoscimenti guardati in Robolectric a 360 dp, tema chiaro, in italiano. Non provato su telefono.

**Prossimo:** la verifica su telefono e il secondo passaggio (disposizione delle Impostazioni, Guida).

---

## 2026-12-24 - Testi della Guida e del Backup (2.4.27)

**Fatto:** Guida nell'app riletta dopo le Fasi da 56 a 59. Nulla era diventato falso; corretto un testo sui prestiti che si leggeva al contrario, aggiunti il confronto mensile e la ricerca su tutto lo storico. Nella schermata Backup l'indicazione per esportare in CSV nomina il menu di Movimenti e non più un'icona che non c'è. La Guida in inglese chiama «Credits and debts» la schermata, come l'app.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1356 test di cui 5 saltati.

**Verifica su telefono:** il committente ha provato la 2.4.27 e l'ha confermata, con le Fasi da 56 a 59. Restano da guardare il testo grande e TalkBack.

**Prossimo:** la pull request.

---

## 2026-12-24 - Icone su fondo tenue in tutta l'app (2.4.25)

**Fatto:** Fase 59, ADR 65. Icone di conti, categorie, budget, obiettivi e regole con un componente solo, su fondo tenue; iniziali di persone e tag allo stesso modo. Corretto «Google Sans» troncato nella scelta del carattere.

**Decisioni:** il contrasto si calcola invece di scegliere a mano un secondo colore per ogni voce della tavolozza: `readableInk` sposta il colore scelto dall'utente del minimo che basta, e un colore che si legge già resta com'è. La scelta del carattere perde il segno di spunta, come la scelta Spesa o Entrata nell'editor: il fondo pieno dice già quale è selezionato.

**Problemi:** visto guardando il testo al 150% e non corretto qui: «Sistema» si spezza nella scelta del tema («Bug conosciuti»).

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1356 test di cui 5 saltati. Aspetto guardato in Robolectric a 360 dp, chiaro e scuro. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi da 56 a 59.

---

## 2026-12-24 - Impostazioni e schermate secondarie allineate (2.4.24)

**Fatto:** Fase 58, ADR 64. Barra in alto, sfondo, angoli e margini delle card uguali in tutta l'app. Nessun cambio di comportamento.

**Decisioni:** i valori diventano predefiniti e non scelte di ogni schermata: `SaldoCard` perde il parametro dell'angolo, il margine è uno solo, la barra di Material è vietata da detekt. Gli editor avevano lo sfondo di Material, uguale alla loro barra: passano a quello comune insieme alla barra, altrimenti lo stacco sarebbe nato lì.

**Problemi:** visto nel confronto e non corretto qui, perché c'era già: «Google Sans» troncato nella scelta del carattere a 360 dp («Bug conosciuti»).

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1354 test di cui 5 saltati. Aspetto confrontato in Robolectric, prima e dopo, su Impostazioni e sulle schermate che se ne aprono, editor compresi, a 360 dp nel tema chiaro e tre anche nello scuro. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi 56, 57 e 58.

---

## 2026-12-24 - Movimenti e Statistiche riviste (2.4.23)

**Fatto:** Fase 57, ADR 63. La review della Dashboard estesa alle altre due schermate principali. L'elenco è nella fase.

- La ricerca guarda tutto il registro e non solo il mese in corso; chiudendola torna il periodo di prima.
- I grafici dicono i numeri che hanno accanto: anello con le proporzioni vere, 12 mesi su 12, conti in quota sul totale, saldo dal primo mese registrato. Tolto il grafico delle sole spese, che era un doppione.

**Decisioni:** l'asse degli importi si calcola in `amountScale` (passi di 1, 2 o 5 per una potenza di dieci) invece di lasciarlo a Vico, che con 12 mesi in vista metteva sei linee. Il grigio delle colonne delle spese è scelto con un verificatore dei contrasti: turchese e grigio medio accanto al verde delle entrate erano sotto la soglia. Con un solo mese registrato il saldo è un punto, perché una linea non c'è.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1354 test di cui 5 saltati. Aspetto guardato in Robolectric: chiaro e scuro, 360 e 393 dp, testo al 150%, ricerca aperta, saldo con un solo mese e sotto zero. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi 56 e 57; decidere se allineare le schermate secondarie.

---

## 2026-12-24 - La Dashboard rivista (2.4.22)

**Fatto:** Fase 56, ADR 62. Review della schermata principale e rifinitura: l'impianto non cambia, cambiano ordine, ripetizioni e allineamenti. L'elenco è nella fase.

- Sulla prima schermata stanno ora saldo, spendibile, oggi, mese e i primi movimenti; ciò che aspetta una risposta viene subito dopo il saldo.
- Il confronto mensile dice la differenza in una frase e disegna le spese, non più la variazione del saldo.

**Decisioni:** il confronto usa la spesa di cassa della card del mese e non quella delle statistiche, perché le due card stanno nella stessa pagina e devono dire la stessa cifra; la query nuova ha lo stesso predicato di quella dei totali e un test tiene insieme le due. Il chevron del confronto e la sua preferenza sono tolti: senza le tre righe non c'è più niente da chiudere. La stima di fine mese scende nella didascalia, perché nessuna posizione della pillola lasciava libera la linea a ogni misura del testo. Il default dei conti cambia anche per chi non ha mai toccato l'opzione.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1340 test di cui 5 saltati. Aspetto guardato in Robolectric: chiaro e scuro, italiano e inglese, 360 e 393 dp, testo al 150%, budget sforato, un addebito da confermare. Non provato su telefono.

**Prossimo:** la stessa revisione per Movimenti e Statistiche; la verifica su telefono.

---

## 2026-12-23 - I bug minori dalla review (2.4.21)

**Fatto:** Fase 55. Chiusi tutti i bug minori della review completa: «Bug conosciuti» è vuoto. L'elenco è nella fase.

- Ciò che si sta scrivendo in un editor sopravvive alla chiusura dell'app da parte di Android. La review lo segnalava per i movimenti; gli altri cinque editor avevano lo stesso difetto e usano lo stesso meccanismo.
- Corretto anche un difetto introdotto dalla Fase 53: un export rifiutato o non riuscito eliminava il documento scelto senza guardare se era vuoto, e poteva essere un backup precedente da sovrascrivere.

**Decisioni:** la bozza si scrive nello stato salvato della schermata, solo quando Android lo chiede e solo se c'è qualcosa di non salvato; un modulo rimasto in vita la ignora. Le rate mancanti si contano addebito per addebito invece di dividere per l'equivalente mensile, perché la cadenza cambia il risultato. Le percentuali di prestiti e obiettivi si arrotondano per difetto: 100% vuol dire finito. Di budget complessivi può essercene uno solo (lo impone anche il backup), quindi con un'altra valuta principale si apre quello esistente. «In parole» sotto i 57 dp non si legge: si limita il ridimensionamento invece di rimpicciolire ancora la cifra.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1336 test di cui 5 saltati. Ogni voce ha il suo test; quello della persona «summary» (`CounterpartiesListTest`) è stato aggiunto dopo ed è verificato dalla CI. La bozza è provata su ognuno dei sei editor e attraverso lo stato salvato di Compose; la card da destra a sinistra impaginata in arabo. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi 53, 54 e 55.

---

## 2026-12-23 - Le decisioni e i bug di priorità media dalla review (2.4.20)

**Fatto:** Fase 54, secondo emendamento all'ADR 39. Le quattro decisioni del committente (2.4.19) e i bug di priorità media (2.4.20). L'elenco è nella fase; in «Bug conosciuti» restano i minori.

- Un conto archiviato è fermo: le sue regole non sono più in vigore e, al ripristino, ripartono da quel giorno.
- L'import CSV non scarta più le righe uguali, legge i file di Excel e delle banche con gli accenti e chiede il conto quando il file non lo dice.
- Incollare un importo, il doppio tap su Salva, l'annullamento di un'eliminazione, gli estratti dopo un'eliminazione a saldi fermi, il PIN aggirabile con Indietro o con l'orologio, il ritorno indietro nell'onboarding, lo swipe del riepilogo, TalkBack.

**Decisioni:** il filtro sui conti archiviati sta nelle query (`observeRulesInForce`, movimenti da confermare), non in ogni schermata, così nessuna può dimenticarlo. L'estratto già annunciato si ricorda nelle preferenze e non nel database: è storia di questo telefono e non vale una migration. La carta si riporta ciclo per ciclo, perché una sola rettifica sposta le spese e i pagamenti oltre le chiusure. Indietro sul PIN usa la callback di sistema con priorità di overlay: un `BackHandler` perderebbe contro quelli che i contenuti registrano dopo. Un importo incollato ambiguo si rifiuta invece di indovinare, come nel testo rapido (ADR 42).

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1295 test di cui 5 saltati. Ogni voce ha il suo test. I conti archiviati e gli estratti sono provati su un database vero (`ArchivedAccountQueriesTest`, `CardCarryOverTest`, che confronta ogni estratto aperto prima e dopo l'eliminazione); swipe del riepilogo, TalkBack e callback di Indietro in Robolectric. Non provato su telefono.

**Prossimo:** la verifica su telefono delle Fasi 53 e 54, poi i bug minori.

---

## 2026-12-23 - Correzioni gravi dalla review completa (2.4.18)

**Fatto:** Fase 53, emendamento all'ADR 39. Review di tutto il codice dell'app, divisa in sei aree; corretti i cinque difetti gravi, gli altri sono in «Bug conosciuti».

- Lo swipe su un movimento non tocca più quello sotto. Prima la riga seguente ereditava lo stato «eliminata»: spariva dalla vista e, al ritorno nella lista, veniva eliminata davvero.
- Un backup con un trasferimento fra valute ancora da confermare si ripristina. Prima era rifiutato come danneggiato; i file già esportati sono validi.
- Un export cifrato senza più la passphrase (processo chiuso durante la scelta del file) si ferma invece di scrivere in chiaro.
- Dialoghi, pannelli e menu si chiudono quando il blocco copre l'app e tornano dopo lo sblocco, con quello che c'era scritto.
- I widget ad anello si disegnano anche sotto i 72 dp, e una card che non si riesce a disegnare non ferma le altre né l'aggiornamento di mezzanotte.

**Decisioni:** le finestre sopra il PIN erano una quarantina, quindi la correzione sta in un file solo (`CoverableWindows.kt`) e detekt vieta di importare quelle di Material, invece di affidarsi alla memoria. Scartato il blocco in una finestra propria: un dialogo aperto dopo, come la conferma del ripristino, gli starebbe comunque sopra. La passphrase continua a non essere salvata: si salva solo che il file andava cifrato. Per i conti archiviati, l'import CSV e la notifica dell'estratto le decisioni sono in «Bug conosciuti».

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1254 test di cui 5 saltati. Swipe, ripristino e widget stretto riprodotti con un test prima della correzione; ogni correzione ha i suoi test (`SwipeableTransactionRowsTest`, `CoverableContentTest`, `BackupViewModelTest`, `WidgetNarrowTest`, più i casi in `BackupCodecTest` e `RingFitTest`). La regola di detekt provata con un import vietato. Card da 40 a 85 dp guardate: gli anelli sono interi, «In parole» a 40 dp non si legge (nei bug). Non provato su telefono.

**Prossimo:** la verifica su telefono, poi le quattro decisioni e i bug di priorità media.

---

## 2026-12-22 - L'icona su Baia, con il portafoglio ridotto (2.4.17)

**Fatto:** Fase 52, emendamenti agli ADR 53 e 60.

- Il fondo dell'icona passa dal turchese a Baia (`#00C2C9`, `#008D94`, `#006068`): quasi la stessa tinta, più profonda. Cambia anche nelle scorciatoie del launcher e nel segno dell'app dei widget. Tema, card dei widget, notifiche e badge restano al turchese.
- Il simbolo è il portafoglio da solo, piegato in alto, con la chiusura ambra. La carta non c'è più.

**Decisioni:** il turchese era il fondo più chiaro e meno saturo della famiglia, e la sua saturazione è già la massima di uno schermo sRGB: si poteva solo scendere di luce. Scartati un ottanio (vicino al blu di Chiaro), un prugna (l'icona non avrebbe più il colore dell'app) e un verde acqua molto scuro (fuori dalla luminosità della serie). I disegni scartati sono nell'ADR 53.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1236 test di cui 5 saltati. I vettori generati guardati accanto alle icone vere delle quattro sorelle, in maschera squadrata e rotonda, a tema, a 24 dp per la barra di stato, e il segno dell'app disegnato da Android nella card da configurare. Il simbolo arriva a 27,4 unità dal centro, entro le 28 della serie. Gli screenshot del README, rigenerati, non cambiano. Non provato su telefono.

**Prossimo:** la verifica su telefono, insieme a quelle delle Fasi 50 e 51.

---

## 2026-12-22 - Le righe dei widget con la maiuscola, e la data nell'anello (2.4.16)

**Fatto:** Fase 51, emendamento all'ADR 61.

- Ogni riga dei tre widget comincia con la maiuscola: "Spesi a dicembre", "Saldo 4.942 €", "Ancora 552 €", "Domani". Vale anche per le anteprime nel menu dei widget.
- Nell'anello di «A colpo d'occhio», finché non c'è un mese con cui confrontarsi, c'è la data su due righe ("22" e sotto "dic") al posto del solo giorno.

**Decisioni:** la maiuscola la mette il codice dove la riga comincia e non la stringa, perché le stesse parole stanno anche a metà riga ("Totale" e poi "fino a domenica"). I nomi scritti dall'utente restano come li ha scritti. Il mese nella data resta minuscolo: è la stessa data, su due righe. Scartati "22/31", che resta da interpretare, e un'icona di calendario, che toglie il giorno.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1236 test di cui 5 saltati. `WidgetLinesTest`, nuovo, guarda ogni riga di ogni situazione dei tre widget a diciassette misure, in italiano e in inglese, e che la data resti staccata dall'anello fino al più piccolo (36 dp). `WidgetFitTest` conferma che con le maiuscole niente è tagliato. Card e screenshot del README guardati dopo averli rigenerati. Non provato su telefono.

**Prossimo:** la verifica su telefono, insieme a quella della Fase 50.

---

## 2026-12-22 - I widget rifatti nella forma di famiglia, e il turchese (2.4.15)

**Fatto:** Fase 50, ADR 60 e 61. Tre widget al posto dei tre di prima, tutti nella forma di quelli di Passo, Tempo e Tetto.

- «A colpo d'occhio»: quanto hai speso nel mese contro il tuo solito, il saldo, e su quattro celle per due il mese giorno per giorno.
- «Budget»: un budget a scelta, quanto resta e fino a quando, gli altri in fondo. Un tocco aggiunge una spesa nella sua categoria.
- «In parole»: la cifra grande, quanto al giorno, i prossimi addebiti in un elenco.
- «Aggiunta rapida» e «Il mese» tolti con tutto il loro codice; fra tolto e scritto restano circa 3.500 righe in meno.
- Lo sfondo Vetro non ha più la striscia grigia a un terzo della card, e nessuno sfondo ha più gradini.
- Il colore dell'app è un turchese più luminoso: icona, tema chiaro e scuro, card, notifiche, badge.

**Decisioni:** le motivazioni sono negli ADR. In breve: il confronto col solito invece del budget, perché vale per chiunque dopo un mese d'uso; «Budget» come widget a sé e non come interruttore; niente sostituto per la griglia di categorie. Le card sono disegnate alla misura che il launcher concede davvero: prima erano sedici misure prefissate e il cerchio non poteva mai coincidere con quello della card accanto. Il verde acqua era già al massimo della saturazione che uno schermo sRGB sa dare, quindi si è salito di luce.

**Problemi:** disegnate sui dati d'esempio, le barre dei giorni erano piatte: l'affitto del primo del mese vale dieci volte una spesa normale. Un giorno più del doppio del successivo esce dalla scala e la sua barra è tagliata.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1231 test, e i test strumentati compilano. `WidgetFitTest` disegna ogni situazione dei tre widget a diciassette misure, in due lingue e a tre dimensioni del testo, con ogni riga più larga del 5%: niente tagliato. `GroundPainterTest` misura lo sfondo dipinto riga per riga. Le card sono state guardate una per una in ogni situazione e misura. Non provato su telefono.

**Prossimo:** la verifica su telefono della Fase 50, accanto ai widget delle sorelle. La correzione degli sfondi vale anche per Chiaro, Passo, Tempo e Tetto, che hanno lo stesso calcolo.

## 2026-12-22 - Il recap mensile converte le valute estere (2.4.14)

**Fatto:** con la conversione attiva il recap di un mese comprende i movimenti in valuta estera e dà le stesse cifre delle Statistiche (ADR 40). Vale per spese, entrate, confronto col mese prima, categorie, spesa più grande, giorno più attivo e ricorrenze.

- "≈" sta solo davanti alle cifre che contengono importi convertiti, anche nell'immagine da condividere, con una riga che lo spiega nella prima pagina e sull'immagine.
- La spesa più grande si sceglie sul valore convertito e mostra accanto l'importo pagato davvero.
- I movimenti in una valuta senza tasso restano fuori, e la prima pagina dice quanti sono.
- L'invito al recap in Dashboard compare anche dopo un mese con sole spese estere convertibili.

**Decisioni:** una sola query, `getForeignStatsMovements`, legge i movimenti esteri dei due mesi e li porta in tutte le cifre, invece di una gemella per ognuna delle cinque query: sono poche righe, lette una volta per recap, e la spesa più grande richiede comunque i singoli movimenti. Le somme convertono per giorno e valuta come le Statistiche, altrimenti gli arrotondamenti le separerebbero di qualche centesimo. Con la conversione disattivata la query non parte e il recap è quello di prima. Le cifre dell'immagine si stringono invece di essere tagliate.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1259 test di cui 14 saltati. `MonthlyRecapConversionTest` scrive 600 movimenti in cinque valute su un database vero e controlla che recap e Statistiche coincidano al centesimo. Pagine e immagine disegnate con Robolectric, con cifre lunghe, e guardate. Non provato su telefono.

**Prossimo:** «Bug conosciuti» è vuoto. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - I casi minori della review (2.4.13)

**Fatto:** verificati i casi minori annotati rileggendo il codice alla 2.4.9 e corretti quelli confermati.

- **Categoria usata solo da una ricorrenza**: eliminarla propone la riassegnazione, come per i movimenti. Prima la ricorrenza la perdeva senza avviso.
- **Conto collegato a una carta**: eliminandolo il collegamento si azzera e la conferma nomina la carta. "Paga estratto conto" compare solo se il pagamento può andare a buon fine.
- **Ripristino di un backup**: azzera l'esito della ricerca ricorrenze, che parlava dei movimenti sostituiti.
- **Proiezione annuale delle ricorrenze**: somma gli addebiti dell'anno e non dodici mesi già arrotondati. 100,00 € l'anno non diventano 99,96.
- **"Segna come restituito"**: apre un conto nella valuta della posizione; se non ce n'è uno, l'importo resta da scrivere.
- **Aggiunta rapida**: "0.500" e "1234.567" non sono più letti come migliaia. Se il conto del widget è stato archiviato o eliminato, si apre su quello predefinito.
- **Tassi di cambio** su una base di poco valore (yen, rupia): il valore tiene quattro cifre significative e la variazione si calcola prima di arrotondare.
- **In arrivo**: a mezzanotte passa al giorno nuovo anche se la schermata resta aperta.
- **Import CSV**: fra due conti omonimi sceglie quello nella valuta della riga, fra due categorie omonime quella adatta al tipo. Una categoria nuova usata da spese ed entrate nasce di tipo "Entrambi". Un importo ricevuto fuori scala scarta la sua riga invece di far fallire tutta la scrittura.
- **Ispezione di un backup**: un `format` o una `version` di forma sbagliata danno il messaggio giusto invece di un errore generico.

**Decisioni:** il recap mensile, che non converte le valute estere, resta com'è ed è in «Bug conosciuti» fra le cose da decidere: portarci la conversione tocca cinque query e ogni sua pagina. Se una categoria omonima esiste ma è dell'altro tipo, l'import la usa comunque: il tipo di una categoria si può cambiare dopo averla usata, e un file esportato dall'app deve rientrare com'era.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1250 test di cui 14 saltati. Controprova: rimessi i difetti nel codice, fallisce il test di ognuno e nessun altro. La scrittura dell'import CSV, che non aveva test, ne ha tre. Non provato su telefono.

**Prossimo:** decidere sul recap. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - Convertiti e non conteggiati, e l'euro che non è la valuta principale (2.4.12)

**Fatto:**

- Le due righe delle Statistiche sulle altre valute aprono ognuna i propri movimenti: "convertiti" solo quelli, "non conteggiati" solo quelli rimasti fuori. Prima aprivano lo stesso elenco. Nella route `otherCurrenciesOnly` lascia il posto a `StatsCurrencies`.
- Con una valuta principale diversa dall'euro, le spese in euro erano convertite nella cifra e dichiarate "non conteggiate", e la previsione di fine mese saltava i conti in euro. Difetto trovato lavorando al primo.

**Decisioni:** "si può convertire" si decideva cercando i tassi della valuta di partenza, ma l'euro non ne ha: è la base di ogni quotazione BCE. La domanda ora ha un posto solo, `CurrencyConverter.canConvert`, che guarda entrambe le valute; un test verifica che risponda sì esattamente quando la conversione dà una cifra.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1231 test di cui 14 saltati. `lintAnalyzeDebugAndroidTest` è andato di nuovo nel crash interno già annotato; rilanciato, passa. Non provato su telefono.

**Prossimo:** «Bug conosciuti» è vuoto. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - L'elenco aperto dalle Statistiche comprende i movimenti convertiti (2.4.11)

**Fatto:** con la conversione attiva, l'elenco aperto da una categoria, da un conto o da un mese comprende i movimenti in valuta estera che la cifra toccata conta. Prima li ometteva, e un conto in valuta estera si apriva vuoto. Fuori restano quelli senza un tasso, come nella cifra.

**Decisioni:** il totale dell'elenco è uno solo, nella valuta principale e segnato con "≈" se contiene stime. Converte la somma di ogni giorno, come le Statistiche, e non un movimento alla volta: gli arrotondamenti altrimenti lo allontanerebbero di qualche centesimo. L'elenco "Altre valute" e quello dei Movimenti tengono ogni valuta per conto suo.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1228 test di cui 14 saltati. Un test confronta il totale dell'elenco con la cifra calcolata dalle Statistiche, su importi scelti perché l'arrotondamento per movimento darebbe un centesimo in più. Non provato su telefono.

**Prossimo:** in «Bug conosciuti» c'è una voce nuova sulla riga dei movimenti non conteggiati. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - I quindici bug della review (2.4.10)

**Fatto:** corretti i quindici bug trovati rileggendo il codice alla 2.4.9, ognuno con i suoi test.

- **Rettifica del saldo**: confronta il saldo reale con quello ad oggi, nel dialogo come nel caso d'uso. I movimenti futuri restano fuori.
- **"Elimina e mantieni i saldi"**: i movimenti futuri hanno un riporto a parte, alla loro ultima data. Con uno solo il saldo di oggi si spostava fino a quel giorno.
- **Tassi**: la tabella carica anche la valuta principale scelta a mano e le valute dei budget.
- **Card Obiettivi**: il totale converte gli obiettivi in valuta estera. Il calcolo è uno solo (`SavingsGoalsTotals`), usato anche dalla schermata Obiettivi.
- **Previsione di fine mese**: conta solo le regole dei conti che entrano nel totale.
- **Valuta di un conto**: bloccata anche da una regola ricorrente o da un obiettivo.
- **Prestiti**: la prossima rata salta quella già registrata oggi.
- **Import CSV**: il meno vale prima o dopo le cifre e il simbolo, trattino tipografico compreso; un conto nuovo ha la valuta della prima riga che lo nomina, e le altre valute sono righe scartate.
- **Backup**: esporta e ripristina le card Ricorrenze e Confronto mese e l'espansione del confronto.
- **Widget "Aggiunta rapida"**: la finitura si salva, "Parte da" vince sull'ultima scelta fatta dal widget. L'anteprima di tutti i widget segue subito la finitura.
- **Eliminazione di un conto**: la guardia conta anche le regole che ci trasferiscono denaro.
- **Storico BCE**: il download parte sette giorni prima del movimento più vecchio, così un fine settimana o un festivo non sembra uno storico incompleto.
- **Filtri dei Movimenti**: una categoria o un conto eliminato esce dal filtro, come già i tag.

**Decisioni:** «prossimo addebito» era calcolato in quattro punti con lo stesso codice ripetuto, e il prestito era il quinto che lo aveva dimenticato: ora è `RecurrenceCalculator.nextCharge`, uno per tutti. I tre campi nuovi del backup sono facoltativi, quindi la versione del formato non cambia e i file vecchi si leggono come prima. Un trattino dopo il separatore ("50.-") resta un modo di scrivere zero centesimi, non un segno.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1224 test di cui 14 saltati, e i test strumentati compilano (non eseguiti). I difetti nati nelle query sono provati su un database vero (`AccountAndRateQueriesTest`). Per i quattro che la review aveva solo letto nel codice (card Obiettivi, previsione, valuta del conto, filtri), rimesso il difetto il nuovo test fallisce. Le chiavi del `remember` dell'anteprima dei widget non hanno un test. Non provato su telefono.

**Prossimo:** resta in «Bug conosciuti» l'elenco aperto dalle Statistiche con la conversione attiva, da decidere. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - Due difetti chiusi e una review di tutto il codice (2.4.9)

**Fatto:** chiusi i due difetti segnati alla 2.4.8.

- «Spendibile oggi» non sottrae più le spese escluse dalle statistiche, da confermare o future: un prestito a una persona datato più avanti non abbassa la cifra per poi farla risalire. I filtri ora sono quelli della query della spesa.
- L'ispezione di un backup rifiuta un giorno illeggibile ovunque si trovi (conti, regole, movimenti, obiettivi), e con lui uno scarto dal fuso fuori dalle 18 ore, un giorno di riferimento fuori da 1-31 e una valuta di destinazione sconosciuta in una regola: tutto ciò che altrimenti fallirebbe alla prima lettura, dopo il ripristino.

**Review:** letti per intero dominio, database, preferenze, worker, ViewModel, import ed export, dati e impostazioni dei widget e navigazione. Delle schermate, lette quelle con una logica propria; sulle altre solo controlli mirati (denaro in virgola mobile, stringhe IT/EN e loro argomenti, date senza `Clock`, `!!`). Sedici voci in «Bug conosciuti», non corrette qui; undici le ha riprodotte un test temporaneo, poi rimosso.

**Decisioni:** i giorni accettati in un backup vanno dall'anno 1 al 9999, cioè quelli che sia `LocalDate` sia SQLite sanno rileggere: un movimento di prima del 1970 è un dato, non un danno.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1202 test di cui 14 saltati. `lintAnalyzeDebugAndroidTest` è andato di nuovo nel crash interno già annotato; rilanciato, passa. Non provato su telefono.

**Prossimo:** decidere quali voci correggere e in che ordine. Resta aperta la verifica su telefono della Fase 24.

---

## 2026-12-22 - Cinque bug dei budget trovati rileggendo la Fase 24 (2.4.8)

**Fatto:** rilette le due modifiche della PR 114. I cinque bug trovati sono stati prima riprodotti con un test e poi corretti, ognuno con il suo test permanente.

- Cambiare l'importo del budget due volte nello stesso periodo (un 50 scritto per errore e poi rimesso a 500) riduceva per sempre il riporto negativo. `SaveBudgetUseCase` ora lascia l'apertura com'è quando il riporto parte già dal periodo in corso.
- Con il riporto acceso, «Spendibile oggi» non contava le spese da confermare dei periodi chiusi, e la cifra scendeva alla conferma. Ora le conta sotto «Da confermare».
- Il widget «In parole» diceva «Budget superato di 0,00 €» con lo spendibile a zero esatto. Ora dice «Il budget è esaurito».
- Con la conversione attiva e un budget complessivo in un'altra valuta, «In parole» ne mostrava la spesa col simbolo della valuta principale. Ora quel budget non entra nel widget, che mostra la spesa del mese.
- Un backup con un giorno fuori scala nei budget passava l'ispezione e rendeva illeggibili i budget dopo il ripristino. Ora è rifiutato come danneggiato.

**Decisioni:**

- Le spese da confermare dei periodi chiusi si pesano rifacendo il calcolo del riporto come se fossero già confermate. Così la conferma non sposta la cifra, e vale lo stesso limite di un periodo intero. La card del budget resta sulle sole spese confermate, come prima.
- I giorni accettati nei budget di un backup vanno dal 1970 al 9999.

**Problemi:** gli altri giorni del backup (regole, movimenti, conti, obiettivi) hanno la stessa lacuna, precedente alla Fase 24. Segnata in «Bug conosciuti», non corretta qui. Lo stesso vale per «Spendibile oggi», che nel periodo in corso sottrae anche le spese da confermare o future escluse dalle statistiche.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1199 test di cui 14 saltati. Al primo giro `lintAnalyzeDebugAndroidTest` è andato nello stesso crash interno su `BalanceAdjustmentTest.kt` annotato alla 2.4.7; rilanciato, passa. Il nuovo `MonthWidgetDataLoaderTest` legge il widget attraverso i use case veri. Non provato su telefono.

**Prossimo:** la verifica su telefono della Fase 24, ancora aperta, ora sulla 2.4.8.

---

## 2026-12-21 - Fase 24: periodo e riporto dei budget (2.4.7)

**Fatto:** ogni budget ha il suo periodo (settimana, mese da un giorno qualsiasi, anno) e può riportare al periodo dopo quello che avanza o quello che si è speso in più. Lo seguono la schermata Budget, la card della Dashboard, «Spendibile oggi», le notifiche di soglia e i due widget del mese. Nuova pagina «Budget» nella guida utente, che non l'aveva.

**Analisi rivista prima di scrivere** (richiesta del committente): otto punti corretti o aggiunti, elencati in testa alla fase in `PLANNING.md`. I punti aperti sono chiusi nell'ADR 59.

**Decisioni:**

- Il riporto si calcola dai movimenti e non si salva. Nel DB restano la data da cui parte e un'apertura, che serve quando cambia l'importo.
- Il residuo negativo toglie al massimo un periodo intero.
- Un calcolo solo, `BudgetProgressCalculator`, al posto di quattro. Le quattro query per valuta singola usate solo dai budget sono state tolte da DAO e repository.
- La migration 5 -> 6 ricrea la tabella `budgets`: i watermark passano dal mese al primo giorno del periodo, e `DROP COLUMN` non c'è nell'SQLite di Android 13.
- I testi che dicevano «del mese» («Budget del mese», «entro fine mese») ora valgono per ogni periodo.

**Problemi:**

- Il watcher delle soglie osservava una finestra chiusa sul giorno di avvio: con il processo vivo dopo mezzanotte, la prima spesa del giorno nuovo non lo svegliava. Corretto con una finestra aperta.
- Nel widget «Oltre il budget di 116,55 €» si leggeva come l'importo del budget. Ora è «Budget superato di 116,55 €».
- `lintAnalyzeDebugAndroidTest` è andato in crash due volte (errore interno del lint su `BalanceAdjustmentTest.kt`, file non toccato) nei comandi che compilavano insieme anche i test strumentati. Da solo, e poi rifatto da zero due volte insieme alle altre due analisi, passa. Se ricapita in CI, si rilancia.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1192 test. `BudgetMigrationTest` costruisce un database della versione 5 dallo schema esportato, lo riempie e lo fa aprire a Room: gira in CI. I test strumentati dei DAO sono aggiornati ed eseguiti su Robolectric da una copia temporanea, non su un emulatore. Lista, editor, Dashboard e widget guardati disegnati, in italiano, con un mese dal 27 e il riporto acceso. Gli screenshot del README rigenerati sono identici. Non provato su telefono.

**Prossimo:** sul telefono, l'ultima casella della fase: l'aggiornamento da 2.4.6 con i budget esistenti è la prova che conta. Poi la Fase 25.

---

## 2026-12-21 - Il periodo di un movimento è quello del suo giorno, in ogni fuso (2.4.6)

**Fatto:** chiuso il bug dei fusi orari aperto il 18 ottobre 2026, l'unico in «Bug conosciuti». Una spesa scritta a New York la sera del 31 ottobre era in ottobre nella lista e in novembre nelle cifre, una volta tornati a Roma. Ora tutte le finestre di periodo sono intervalli di giorni locali del movimento, non di istanti nel fuso del telefono: statistiche, Dashboard, budget e soglie, «Spendibile oggi», recap, estratto della carta, widget del mese e le query gemelle per le valute estere.

**Decisioni:**

- Il repository prende `LocalDate` e non più `Instant` per ogni periodo, quindi una finestra di istanti non si può più passare per errore. `DashboardWindows` non ha più bisogno del fuso.
- «Spendibile oggi» filtrava in memoria con gli stessi istanti: anche lì conta il giorno del movimento.
- Restano istanti solo i limiti `since` delle euristiche (categorie più usate, suggerimento dalla descrizione, ricerca di ricorrenze): dicono quanto indietro leggere, e nessuna cifra ne dipende.
- Nessun cambio di schema. Il piano di SQLite, misurato su 20.000 movimenti, è lo stesso di prima per gli aggregati provati, che usano gli indici su valuta, tipo o conto. Solo `observeBetween` usava l'indice temporale: tiene accanto un limite largo sull'istante, un giorno in più per lato, e resta a 0,4 ms invece di 5.
- L'ADR 7 ora dice che la regola vale anche per le finestre di periodo.

**Conseguenza sui dati esistenti:** chi ha movimenti scritti in un altro fuso vicino alla mezzanotte può vedere cambiare le cifre di un mese passato, che ora coincidono con la lista. I saldi non cambiano.

**Verifica:** `assembleDebug testDebugUnitTest lint detekt` passa, 1153 test. Nuovo `LocalDayWindowsTest` (Robolectric con Room vero, quindi gira in CI): una spesa a New York e una a Tokyo a cavallo del mese, e ogni cifra confrontata con la lista. I test strumentati dei DAO sono aggiornati e compilano; quelli toccati sono stati eseguiti qui su Robolectric da una copia temporanea, non su un emulatore. Non provato su telefono.

**Prossimo:** la Fase 25 o la Fase 24, a scelta del committente. La 24 parte da finestre già espresse in giorni.

---

## 2026-12-17 - Tolti i nomi dei progetti annullati (committente)

**Fatto:** tre progetti della serie sono annullati e i loro repository cancellati; il committente ha chiesto di togliere i riferimenti rimasti nei repository vivi. In `PLANNING.md` le decisioni 46 e 47 non li nominano più: la 47 dice «le app sorelle», la 46 «un'app sorella». Nessun file di codice cambia.

**Decisioni:** i devlog archiviati e `docs/planning/` restano come sono, perché sono congelati: lì i nomi restano.

**Verifica:** una ricerca dei tre nomi nei file tracciati, fuori dagli archivi, non trova più nulla.

---

## 2026-12-11 - I cinque passi sul telefono (committente)

**Fatto:** il committente ha installato l'APK della CI #428, l'ultimo commit del quinto passo (`6b9864f`, versione 2.4.5), che contiene tutti e cinque i passi di oggi, e ha fatto le prove chieste: «A parte i test da fare il giorno dopo per il resto ho provato tutto».

**Verifica**, sul telefono, quel che una run non mostra:

- I fogli dal basso si aprono interi e si chiudono trascinandoli, e lo slider dell'opacità di un widget va a passi del 5% (secondo passo).
- Impostazioni e Sicurezza con le righe nuove: ogni riga risponde al tocco su tutta la larghezza (quarto passo).
- Nelle Statistiche i due grafici si aprono sull'ultimo mese, scorrono, e il tocco su una colonna apre il mese (quinto passo, Vico 3.4.0).

**Prossimo:** resta una prova sola, quella che ha bisogno di una notte: un movimento ricorrente che scade ad app chiusa viene generato e notificato dal lavoro giornaliero, con WorkManager 2.12.0 (primo passo). Non provati da nessuno, perché non erano nell'elenco dato al committente: TalkBack su una riga con interruttore, e i grafici con le animazioni di sistema spente.

---

## 2026-12-11 - Vico 3.4.0

**Fatto:** l'ultimo dei cinque passi concordati con il committente («vorrei anche aggiornamento a Vico ma solo se non vedi difficoltà critiche»): Vico 3.2.3 a 3.4.0. Difficoltà critiche non ne sono emerse. `versionCode` 215, `versionName` 2.4.5.

**Cosa chiede la 3.4.0 al codice:** una cosa sola. Vico disegna i due grafici a mesi delle Statistiche (le colonne di spese ed entrate, la linea del saldo); la ciambella delle categorie è un Canvas dell'app (ADR 29) e non lo tocca. Le note della 3.3.0 e della 3.4.0 dicono «nessun cambio incompatibile» fuori dai grafici a torta, e la prova lo conferma: con la sola versione cambiata tutto compila, con due avvisi nuovi, i due `CartesianChartHost` con `animateIn`, deprecato per `initialAnimationSpec` (`null` salta l'animazione d'ingresso).

**Decisioni:** il valore di default di quell'animazione è interno a Vico, quindi non si può scrivere «il default se le animazioni sono accese, `null` se no» in una chiamata sola. I due grafici condividono ora un host, `MonthsChartHost`, che fa le due chiamate: quella senza argomento, che anima come prima, e quella con `null` per chi ha spento le animazioni di sistema. Stesso comportamento di `animateIn = rememberMotionEnabled()`, senza copiare un valore della libreria. La decisione 29 di `PLANNING.md` nominava `animateIn`: aggiornata con il nome nuovo.

**Cosa cambia a schermo:** nulla che si veda. Le pagine delle Statistiche disegnate da un runner con la 3.2.3 e con la 3.4.0, sulla stessa immagine di Android: uguali byte per byte, tranne 32 pixel in un grafico solo, quello di entrate e spese: la sfumatura della prima e dell'ultima tacca del suo asse verticale, spostate di una frazione di pixel. Il grafico delle spese e quello del saldo sono identici. Assi, etichette, colonne, linea e area sono dove erano. Delle altre novità: la 3.3.0 dà un'altezza propria all'area del grafico quando nessuno la fissa (qui la fissa `Modifier.height`, 220 dp), le correzioni ai formati dei numeri riguardano i formattatori di default (Saldo usa i suoi), il `minSdk` della libreria sale a 24 (quello di Saldo è 33).

**Verifica:** nessuna build in locale. Su un runner, con la 3.4.0: build, 1157 test, detekt e l'APK minificato verdi; gli avvisi del compilatore restano i 3 del campo della passphrase; lint a 82 avvisi (esce quello sulla versione di Vico); le 11 schermate del README uguali byte per byte a quelle committate. L'APK minificato è 16 KB più grande (7 168 154 byte contro 7 151 968).

**Prossimo:** sul telefono: nelle Statistiche i due grafici si aprono sull'ultimo mese con la loro animazione, scorrono, il tocco su una colonna mostra il marcatore e apre il dettaglio del mese; con le animazioni di sistema spente compaiono senza animazione. Restano fuori, per scelta: il campo della passphrase su `SecureTextField`, Kotlin 2.5.0 e Gradle 9.9.4 (lasciati il 10 dicembre), le due API di Gradle che il plugin di detekt 1.23.8 usa ancora.

---

## 2026-12-11 - Le righe `ListItem` sulla variante che Material 3 1.5 non depreca

**Fatto:** il quarto dei cinque passi concordati con il committente. I 7 `ListItem` dell'app passano dalla variante con `headlineContent`, deprecata da Material 3 1.5, a quella con il contenuto come `content`: le quattro righe delle impostazioni (`SettingsEntry`, `SettingsSwitchRow`, `SettingsInfoRow`, `SettingsLinkRow`), i due titoli sopra un selettore (primo giorno della settimana, blocco automatico) e le azioni del foglio di un tag. `versionCode` 214, `versionName` 2.4.4.

**Cosa cambia a schermo:** la riga nuova ha le misure di Material 3 1.5, e si è scelto di tenerle, senza rimettere a mano quelle di prima. Misurate sulle immagini prima e dopo (Impostazioni intera, Sicurezza, il foglio di un tag), disegnate da un runner sulla stessa immagine di Android:

- 12 dp al posto di 16 tra l'icona davanti e il testo, e tra il testo e quel che sta in fondo (la freccia, l'interruttore). Il testo guadagna 4 dp per lato: qualche descrizione va a capo una riga prima («Show progress toward your savings goals» sta in una riga, erano due).
- Le righe a tre linee sono più basse di 4 dp (10 dp sopra e sotto al posto di 12). Quelle a una e due linee hanno l'altezza di prima.
- Niente è tagliato, nessun colore cambia. Il tocco resta quello di prima: `clickable` e `toggleable` sul `modifier` della riga, non la variante cliccabile del componente.

**Decisioni:** il contenitore della riga nuova ha gli angoli arrotondati di 4 dp; qui è trasparente dentro una scheda, quindi non si vede e resta il default. Nel foglio dei tag i colori passano ai nomi nuovi (`contentColor`, `leadingContentColor`).

**Verifica:** nessuna build in locale. Su un runner: build, lint, detekt e 1157 test verdi; gli avvisi del compilatore scendono a 3, i soli del campo della passphrase. Le 11 schermate del README ridisegnate sono uguali byte per byte a quelle committate (nessuna mostra una di queste righe). Le pagine dei grafici, disegnate prima e dopo, sono identiche.

**Prossimo:** sul telefono: Impostazioni e Sicurezza si leggono come prima, ogni riga risponde al tocco su tutta la larghezza, TalkBack legge un interruttore come una voce sola.

---

## 2026-12-11 - I test di Robolectric sull'immagine di Android 17, e le schermate del README ridisegnate

**Fatto:** il terzo dei cinque passi concordati con il committente. Le sei classi che usano Robolectric non nominano più un'immagine: la dice `robolectric.properties`, che passa a `sdk=37`, l'Android che l'app ha come target. Le 11 schermate del README sono ridisegnate su quell'immagine. Nessun cambio all'app, quindi nessun cambio di versione.

**L'errore del 10 dicembre, corretto:** quel giorno il file ha avuto `sdk=36` e `CLAUDE.md` ha detto «i test Robolectric girano sull'immagine di Android 16». I test giravano sull'immagine di Android 15, perché ogni classe aveva `sdk = [35]` nel proprio `@Config`, che vince sul file. La voce di quel giorno resta com'è; la riga di `CLAUDE.md` e la decisione 51 di `PLANNING.md` («Robolectric fissato a SDK 35») dicono ora quel che è vero. Tolti anche i due commenti che spiegavano il 35 con le parti del JDK che Java 21 tiene chiuse: con Robolectric 4.18.1 non vale più.

**Decisioni:** l'immagine sta in un posto solo. Un `sdk` scritto in una classe è il modo in cui file e test si sono contraddetti per un giorno senza che un test cadesse: una classe lo scrive solo se l'immagine è l'oggetto del test, e oggi nessuna lo fa.

**Cosa cambia nelle schermate:** guardate una per una accanto a quelle di prima, con la mappa dei pixel diversi. Il testo è alto un pixel o due in più per riga (il carattere di sistema dell'immagine nuova), e nelle pagine lunghe la differenza si somma: 8 pixel in fondo alle schede della dashboard e alla guida, 4 nelle ricorrenze, 1 o nessuno nelle altre. Niente è tagliato, nessuna riga va a capo in un punto diverso. I widget cambiano solo nel bordo degli angoli. Lo stesso spostamento visto quel giorno nelle app sorelle; se un telefono con Android 17 disegni il testo così non si sa da qui.

**Verifica:** nessuna build in locale. Su un runner: build, lint (0 errori, 83 avvisi), detekt e 1157 test verdi sull'immagine di Android 17, le 11 schermate comprese. Due run separate hanno disegnato le 11 immagini uguali byte per byte tra loro. Gli stessi test erano verdi anche sull'immagine di Android 16 (prova del primo passo).

**Prossimo:** il quarto passo, le righe `ListItem`.

---

## 2026-12-11 - La pulizia dopo il nuovo ambiente: le chiamate deprecate che non cambiano lo schermo

**Fatto:** il secondo dei cinque passi concordati con il committente. Tolti gli avvisi del compilatore e di lint che si chiudono senza cambiare quel che si vede. `versionCode` 213, `versionName` 2.4.3.

**Cosa cambia:**

- I cinque fogli dal basso passano da `rememberModalBottomSheetState` a `rememberBottomSheetState`, che Material 3 1.5 mette al suo posto. I quattro che si aprivano interi (`DeleteFilteredSheet`, `FilterDateRangeSheet`, `QuickEntrySheet`, `QuickEntryLockSheet`) dichiarano i due stati che hanno, nascosto e aperto; quello dei movimenti in arrivo tiene anche il mezzo aperto, come prima.
- Lo `Slider` dell'opacità dei widget (`WidgetConfigKit`) usa `SliderState`: stessi passi del 5%, stesso intervallo, lo stesso arrotondamento nel `onValueChange`.
- L'icona `ManageSearch` è quella speculare (`Icons.AutoMirrored`): in una lingua da destra a sinistra si gira, in italiano e in inglese è la stessa.
- `BackupViewModel.onCleared` non chiama più un `super` vuoto. `createBitmap`, `withSave` e `toUri` di `core-ktx` nei widget, al posto delle chiamate lunghe (i sette `UseKtx` di lint).
- Tre cast inutili tolti dai test. Il test strumentato della navigazione usa la regola `junit4.v2`, come i test JVM dal 10 dicembre.
- `app/build.gradle.kts`: tolto `-Xannotation-default-target=param-property`, che Kotlin 2.4 dice ridondante (è il suo default), e gli schemi di Room entrano negli asset di `androidTest` con `assets.directories.add("schemas")` al posto di `srcDir`, che AGP 9.5 depreca. Questo avviso si vede solo quando lo script viene ricompilato: il conteggio del primo passo non lo aveva.

**Decisioni:** restano, per i passi che seguono o per scelta: i 7 `ListItem` (quarto passo, cambia le misure delle righe), i 3 avvisi del campo della passphrase (`SecureTextField` è una riscrittura del campo), gli avvisi di lint che c'erano prima dell'ambiente nuovo (i plurali senza «many», i layout dei widget, le risorse non usate) e i tre sulle versioni (Kotlin 2.5.0, Gradle 9.9.4, Vico 3.4.0).

**Problemi:** la prima prova è caduta su detekt: una riga di 125 caratteri in `UpcomingComponents` dopo il cambio di nome (`MaxLineLength` è 120). Spezzata.

**Verifica:** nessuna build in locale. Su un runner, senza cache: gli avvisi del compilatore da 21 a 10 (i 7 `ListItem` e i 3 della passphrase), lint da 92 a 83 avvisi con 0 errori, detekt a 0, 1157 test verdi, e le 11 schermate del README ridisegnate uguali byte per byte a quelle committate. L'APK di `androidTest` porta gli stessi cinque schemi di Room prima e dopo il cambio dello script (elenco degli asset confrontato). I test strumentati sull'emulatore (API 34, workflow manuale) non giravano dal primo ottobre, quindi mai con l'ambiente nuovo: lanciati su questo ramo, verdi (87 test in 16 classi, le migrazioni di Room comprese).

**Prossimo:** sul telefono, un minuto: un foglio dal basso si apre intero e si chiude trascinandolo (il filtro per date, l'inserimento rapido dal widget), e lo slider dell'opacità nella configurazione di un widget si muove a passi del 5%.

---

## 2026-12-11 - Dopo il nuovo ambiente di compilazione: il controllo del codice, e WorkManager 2.12.0

**Fatto:** su richiesta del committente («un controllo se è necessario intervenire sul codice dopo l'upgrade dell'ambiente di sviluppo. Verifica se ci sono upgrade, o altro consigliate da fare»), lo stesso lavoro fatto quel giorno su Chiaro, Passo, Tempo e Tetto. Il controllo, poi il primo dei passi concordati: WorkManager 2.11.2 a 2.12.0. `versionCode` 212, `versionName` 2.4.2.

**Cosa ha misurato il controllo**, su rami usa e getta sui runner di GitHub, cancellati dopo; dove c'è un conteggio, senza nulla dalla cache:

- Niente è rotto. `main` compila; 1146 test, lint (0 errori), detekt (0 rilievi) e i due APK verdi. Le 11 schermate del README ridisegnate da un runner sono uguali byte per byte a quelle committate.
- Gli avvisi del compilatore sono 21, ed erano 4 prima dell'ambiente nuovo (il commit prima, compilato allo stesso modo). I 17 nuovi: `ListItem` in 7 punti e `rememberModalBottomSheetState` in 5 (Material 3 1.5 li depreca), `VisualTransformation` e `PasswordVisualTransformation` in 3 (il campo della passphrase del backup), lo `Slider` dell'opacità dei widget, un argomento del compilatore che Kotlin 2.4 dice ridondante. I 4 di prima: tre cast inutili nei test e l'icona `ManageSearch` non speculare.
- Lint: 92 avvisi e 2 suggerimenti, da 122: sono usciti quelli sulle versioni vecchie. Uno solo è nuovo (`super.onCleared` vuoto in `BackupViewModel`). Gli altri c'erano prima: plurali senza la forma «many», i layout dei widget, risorse non usate, sette `UseKtx`.
- Gradle nomina due API deprecate, tutte e due nel plugin di detekt 1.23.8 (`ReportingExtension.file`, che Gradle 10 toglie, e `Configuration.setVisible`, che toglie Gradle 11). La 2.0 di detekt è ancora alpha: oggi non c'è nulla da fare, ma va risolto prima di Gradle 10.
- Le librerie: tutte all'ultima stabile del giorno, tranne WorkManager (2.12.0), Vico (3.4.0) e le due lasciate il 10 dicembre (Kotlin 2.5.0, Gradle 9.9.4).

**Un errore del 10 dicembre, trovato qui:** quel giorno `robolectric.properties` ha avuto `sdk=36`, e `CLAUDE.md` e questo diario hanno detto che i test di Robolectric girano sull'immagine di Android 16. Non è così: le sei classi che usano Robolectric (`ReadmeScreenshots`, `WidgetFitTest`, `WidgetGallery`, `FinishChoicesTest`, `GroundPainterTest`, `WidgetSizeMapTest`) dichiarano tutte `sdk = [35]` nel proprio `@Config`, che vince sul file. I test giravano e girano sull'immagine di Android 15. Il commento che spiegava il 35 («l'immagine 36 entra in parti del JDK che Java 21 tiene chiuse») non vale più con Robolectric 4.18.1: spostate davvero le sei classi, i 1157 test (le 11 schermate comprese) sono verdi sull'immagine di Android 16 e su quella di Android 17. La correzione è il terzo passo.

**I passi concordati** («Parti con i tre passi più ListItem e vorrei anche aggiornamento a Vico ma solo se non vedi difficoltà critiche»), in ordine, una PR ciascuno: WorkManager 2.12.0; la pulizia che non cambia nulla a schermo; i test sull'immagine di Android 17; le righe `ListItem` sulla variante non deprecata, con le immagini prima e dopo; Vico 3.4.0, se non emergono difficoltà critiche. Il campo della passphrase resta com'è: `SecureTextField` è una riscrittura del campo, e l'avviso non ha una scadenza.

**WorkManager 2.11.2 a 2.12.0:** il 10 dicembre era rimasto fuori perché non è ambiente di compilazione. Saldo gli chiede una cosa sola: il lavoro giornaliero che genera i movimenti ricorrenti scaduti e avvisa (`RecurringGenerationWorker`, periodico, con la factory di Hilt). Le note dalla 2.11.0 alla 2.12.0, lette quel giorno per le app sorelle: il `minSdk` della libreria sale a 24 (quello di Saldo è 33), la configurazione di default esegue il lavoro su `Dispatchers.Default`, correzioni ai vincoli di rete e ai lavori ritentati; niente che tocchi un lavoro periodico senza vincoli.

**Verifica:** nessuna build in locale, come il 10 dicembre. Su un runner, con la 2.12.0: build, 1146 test, lint e l'APK minificato verdi; nell'APK entra davvero la 2.12.0 (`releaseRuntimeClasspath`) e il suo `classes.dex` è 2 KB più grande (5 380 676 byte contro 5 378 496). Quel che una run non mostra è il lavoro sul telefono.

**Prossimo:** sul telefono, con l'APK della run: l'app si apre, e un movimento ricorrente che scade a app chiusa viene generato e notificato dal lavoro giornaliero (si vede il giorno dopo).

---

## 2026-12-10 - Ambiente di compilazione: Gradle 9, AGP 9, Kotlin 2.4, librerie, targetSdk 37

**Fatto:** su richiesta del committente («portare tutti i repo […] allineati a gradle, file di progetto, sdk e altro consigliati da Google alla data attuale»; il via: «Ok, parti con questo piano e targetSdk 37 per tutti i repo»; i repo sono i cinque della famiglia). Gli attrezzi: Gradle 8.14.3 a 9.8.2 (il jar del wrapper è quello di quella versione, la sua SHA-256 è quella che Gradle pubblica), AGP 8.13.2 a 9.5.3, Kotlin 2.3.21 a 2.4.21, KSP 2.3.9 a 2.3.15, Hilt 2.58 a 2.61 (dalla 2.59 chiede AGP 9), il plugin android-junit5 2.0.1 a 2.0.2, compileSdk 36 a 37.2, targetSdk 36 a 37. Le librerie: Compose BOM 2026.02.01 a 2026.12.00 (Compose 1.13.1, Material 3 1.5.0), core-ktx 1.19.1, activity 1.13.0, lifecycle 2.11.1, Navigation 3 1.2.2, Room 2.8.5, DataStore 1.3.0, androidx.hilt 1.4.0, kotlinx.serialization 1.13.0, Robolectric 4.18.1, JUnit 6.1.3, MockK 1.14.13. Le action dei workflow alla major corrente (checkout v7, setup-java v5, setup-gradle v6, upload-artifact v7). `versionCode` 211, `versionName` 2.4.1. Si chiude così la chore annotata in PLANNING (AGP 9, Gradle 9, SDK 37), e la sua nota è tolta.

**Decisioni:** da AGP 9 Kotlin lo compila AGP stesso: il plugin `kotlin-android` esce dal modulo e dal catalogo, le opzioni del compilatore si danno ai suoi task di compilazione e le cartelle `src/*/kotlin` gli si dichiarano. compileSdk 37.2 e non 37: è la seconda piattaforma minore di Android 17 e l'ultima stabile, il Compose di oggi chiede almeno 37.1 e 37.2 è il livello che AGP 9.5.3 stesso nomina. L'immagine Android dei test di Robolectric è detta (`robolectric.properties`, `sdk=36`) e non segue più il target: i test che misurano e disegnano i widget restano sul terreno che avevano, e passare all'immagine di Android 17 è un passo a sé. Lasciati dove sono, apposta: Kotlin 2.5.0 (2 dicembre 2026), la cui tabella delle versioni provate si ferma ad AGP 9.4.1 e Gradle 9.8.1 e che né KSP né Hilt nominano ancora; Gradle 9.9.4, perché AGP 9.5 chiede 9.6.0 e AGP 9.6 chiederà 9.8.2; Vico e WorkManager, che non sono ambiente di compilazione; Room 3, che è un pacchetto nuovo e una migrazione a sé. detekt resta alla 1.23.8, l'ultima stabile (la 2.0 è ancora alpha): sulla run il suo task gira anche con AGP 9.

**Problemi:** il lavoro era pensato in due passi (prima gli attrezzi, poi le librerie) ed è diventato uno. Con i soli attrezzi i test non compilavano: usano la regola di Compose `junit4.v2`, che esiste da Compose 1.11, mentre il BOM dichiarato portava la 1.10.4. Fino ad AGP 8 il classpath dei test prendeva le versioni risolte per l'app, che una dipendenza transitiva aveva già alzato; AGP 9 non allinea più i due. Il rimedio giusto era il BOM al livello previsto, non un interruttore per tornare al comportamento vecchio. Ne segue una cosa da sapere: l'app girava già con un Compose più nuovo di quello scritto nel catalogo. Con Material 3 1.5.0, poi, il menu di un `ExposedDropdownMenuBox` non è più un membro del suo scope ma una funzione di estensione: i cinque editor che lo chiamano (conti, carta di credito, ricorrenze, obiettivi di risparmio, importazione CSV) hanno ora il suo import, con la stessa chiamata e gli stessi parametri. I due rischi dichiarati non si sono avverati: detekt 1.23.8 e il plugin android-junit5 reggono con AGP 9 e Gradle 9.

**Verifica:** nessuna build in locale, per indicazione del committente per questa sessione («lasciamo che compili sempre la CI»): la prova della build, dei test, di lint e di detekt è la run della PR, verde al terzo giro (i primi due sono i due problemi qui sopra), con l'APK di release minificato costruito. Non è la prova dell'app. Le schermate del README sono state ridisegnate su un runner da `main` e da questo ramo, con un workflow usa e getta su due rami poi cancellati, e confrontate byte per byte: 11 su 11 identiche prima e dopo, e identiche a quelle committate. Dieci mesi di Compose e Material 3 1.5.0 non hanno spostato un pixel di quel che il README mostra. Sul telefono, prima di un tag, va installato l'APK di release della run di `main`: esce da un R8 nuovo, porta dieci mesi di Compose e Material 3 1.5.0, e dichiara targetSdk 37. Dei cambi di Android 17 per chi dichiara 37 il codice è stato riletto: nessun blocco di orientamento, nessun avvio di attività dallo sfondo, nessun codice nativo, nessuna rete locale. Resta il limite di memoria delle bitmap dei widget (6 byte per pixel dello schermo per ogni aggiornamento, tutte le taglie insieme), che ora rifiuta l'aggiornamento invece di avvisare: i fondi dipinti stanno sotto il limite, salvo una card più grande di circa tre quarti dello schermo. Da guardare: il widget più grande, in verticale e in orizzontale, sul tablet.

**Prossimo:** la prova sul telefono; Kotlin 2.5 alla sua prima patch.

---

## 2026-12-10 - CI: le immagini di Robolectric in cache

**Fatto:** su richiesta del committente («in questi 5 repo capita ogni tanto che la CI generi questo errore ma che se riavvio tutto termina con successo […] vorrei risolverlo una volta per tutte»; i cinque sono quelli della famiglia, qui la parte di Saldo). Letto il log della sola run rilanciata e poi verde (1 dicembre 2026): cinque classi di test fallite all'inizializzazione perché Robolectric non era riuscito a scaricare da Maven Central l'immagine Android su cui gira. `ci.yml` e `release.yml` ora conservano tra una run e l'altra la cartella in cui Robolectric la scarica (`~/.m2/repository/org/robolectric`, fuori dalla cache di Gradle, quindi riscaricata a ogni run) con `actions/cache`.

**Decisioni:** la copia ha per nome l'elenco delle immagini che contiene, così se ne scrive una nuova solo quando i test ne hanno chiesta una che mancava (un livello API nuovo, un Robolectric nuovo) e solo dopo test passati; un ramo legge la sua o quella di `main`; `release.yml` legge soltanto. Senza copia l'immagine si scarica come prima, dal mirror di Google (1 dicembre 2026): la cache toglie quasi tutti gli scaricamenti, il mirror resta sotto. Le altre action dei workflow restano alla versione che hanno: il loro aggiornamento fa parte del lavoro successivo sugli ambienti di compilazione.

**Problemi:** nessuno.

**Verifica:** nessuna build in locale, per indicazione del committente («non eseguire compilazioni qui […] le proviamo direttamente su CI»): la prova è la run della PR, dove la copia deve essere scritta e ripresa dalla run successiva. Dal mirror del 1 dicembre il fallimento non si è più visto, in dieci giorni. La run della PR (10 dicembre 2026) è verde e non ha scritto nessuna copia: niente di ciò da cui i test dipendono era cambiato, quindi `testDebugUnitTest` è arrivato dalla cache di build di Gradle (`FROM-CACHE`) e nessuna immagine è stata chiesta. La prima copia la scrive la prima run in cui i test girano davvero. Il giro intero, scritta e poi ripresa dalla run successiva, si è visto lo stesso giorno sulla PR di Tetto, che ha gli stessi passi.

**Prossimo:** l'allineamento di Gradle, AGP, Kotlin e SDK, dopo il merge di questa PR.

---

## 2026-12-09 - 2.4.0 rilasciata

**Fatto:** su indicazione del committente («tagga tu i repo»), tag `v2.4.0` su `main` al merge della PR #103. Il workflow di release è verde in ogni passo e la release è pubblicata come «Latest», con l'APK, il suo `.sha256` e il mapping R8. «Stato» in `PLANNING.md` dice «Rilasciata: 2.4.0».

**Decisioni:** nessuna.

**Problemi:** nessuno.

**Verifica:** l'APK pubblicato scaricato e controllato: il `.sha256` corrisponde, `versionCode` 210 e `versionName` 2.4.0, firmato dalla chiave di release (`CN=callbackdev`, l'impronta pubblicata nel README), gli stessi permessi della 2.3.0. Il corpo della release è il file delle note con i link riscritti in assoluto sul tag `v2.4.0`, nessun link relativo rimasto.

**Prossimo:** la roadmap v3.0.

---

## 2026-12-09 - Release 2.4.0: versione e note di rilascio

**Fatto:** versione approvata dal committente. `versionName` 2.4.0, `versionCode` 210. Note di rilascio in `docs/release-notes/v2.4.0.md`, in inglese, nella forma della 2.3.0 (installazione, nuovo, cambiato, corretto): i widget del mese, un solo widget di aggiunta, le finiture e l'ocra, il carattere da scegliere; le impostazioni dei widget, le card che tengono più dati, il verde acqua predefinito, l'icona nuova e le scorciatoie, l'onboarding in quattro pagine, le informazioni in fondo alle Impostazioni; il fuso del telefono seguito e l'ora di un movimento tenuta ai cambi d'ora, la riga del widget che non taglia le parole. Schema delle build di test in `CLAUDE.md` portato a `2.4.<incremento>`. «Stato» in `PLANNING.md` dice la 2.4.0 «in rilascio».

**Decisioni:**

- **2.4.0 e non 2.3.20**: dalla 2.3.0 ci sono funzionalità nuove (due widget, le finiture, la scelta del carattere), quindi un salto di minor; i nomi 2.3.1-2.3.19 erano già stati usati dalle build di test.
- **«In rilascio» e non «Rilasciata»**: la riga di «Stato» diventa «Rilasciata: 2.4.0» con il tag, che è del committente dopo il merge.
- **La «Barra rapida» detta nelle istruzioni di installazione**: chi l'aveva sulla home la perde con l'aggiornamento, e le note dicono come rimetterla («Aggiunta rapida» ridotta a una riga).
- **Nessuna sezione di limitazioni note**: la 2.3.0 non l'aveva, e i bug conosciuti aperti in `PLANNING.md` non sono nuovi di questa versione.
- **Nessun test strumentato prima del tag**: lo schema del database resta il v5 della 2.3.0, nessuna migration nuova.

**Problemi:** nessuno.

**Verifica:** link delle note riscritti con le sostituzioni del workflow di release (nessun link relativo superstite), file di destinazione presenti. Nessuna modifica al codice oltre al numero di versione; la CI della PR fa il resto.

**Prossimo:** merge e tag `v2.4.0`, del committente; poi «Stato» passa a «Rilasciata: 2.4.0».

---

## 2026-12-09 - L'archivio 02 del piano, alla release 2.4.0

**Fatto:** l'archivio alla release, come dice «Come è fatto» in `PLANNING.md`. Le cinque fasi chiuse con le verifiche su device di oggi (la 41, dalla 43 alla 45, la 49) passano in `docs/planning/02-fasi-41-49.md`, congelato, con la testata dell'archivio 01. «Stato» ha la riga dell'archivio 02, e la roadmap attiva resta con le Fasi 24, 25, 26, 34 e 35, nessuna iniziata. `python tools/planning_index.py` riscrive l'indice (84 titoli).

**Decisioni:** nessun collegamento da riscrivere: le cinque fasi non ne hanno di relativi, e la testata lo dice al posto della riga sulla riscrittura da `./` a `../../`. Il nome del file segue il primo: le fasi dalla prima all'ultima, anche se la 42 e quelle dalla 46 alla 48 stanno nell'archivio 01, come la testata ricorda.

**Problemi:** nessuno. Lo spostamento è fatto da uno script e verificato: le righe tolte dal piano sono quelle dell'archivio, nello stesso ordine.

**Verifica:** modifica di sola documentazione, nessun bump di versione (regola in CLAUDE.md). `python tools/planning_index.py --check` a posto, `--chiuse` a zero.

**Prossimo:** la release 2.4.0.

---

## 2026-12-09 - Le verifiche su device delle Fasi 41, 43, 44, 45 e 49

**Fatto:** il committente ha confermato oggi che le verifiche su device delle Fasi 41, 43, 44, 45 e 49 sono fatte. Spuntate in `PLANNING.md` con la nota «Fatta dal committente, confermata il 9 dicembre 2026»; «Stato» le dice consegnate e verificate, da archiviare alla release 2.4.0.

**Decisioni:** le caselle della Fase 35 restano aperte (giro della checklist QA, secondo device, layout per schermi larghi, collaudo dei widget su RemoteViews, baseline profile): non sono fatte, e la conferma non le riguarda.

**Problemi:** nessuno.

**Verifica:** modifica di sola documentazione, nessun bump di versione (regola in CLAUDE.md).

**Prossimo:** l'archivio 02 con le cinque fasi chiuse e la release 2.4.0.

---

## 2026-12-01 - I widget seguono le loro impostazioni (Fase 49)

**Fatto:** richiesta del committente, per tutta la famiglia: un widget che dopo una modifica alle impostazioni non si aggiorna subito, «spesso devo aspettare molti secondi o magari il risveglio dallo stand-by». La correzione è nata in Passo, letta sul sorgente di Glance e provata dal committente sul telefono («non è istantaneo ma comunque meglio di prima»), poi riletta e portata qui. In Saldo le scelte delle impostazioni di un widget passano ora al processo (`SettingsWork`, `WidgetSettingsWork`, sullo scope dell'applicazione): scritte una alla volta nell'ordine in cui sono fatte, ognuna seguita dal ridisegno del suo widget, e il widget ridisegnato una volta in più all'uscita dalla schermata (`onPause`), dopo ogni scrittura in corso. Versione 2.3.19 (209).

**Decisioni:** Saldo parte da un punto diverso dalle altre app. I widget sono disegnati direttamente (RemoteViews), senza le sessioni di Glance che nelle altre app spiegano la maggior parte del ritardo, e la schermata proteggeva già una scrittura iniziata (`NonCancellable`). Il caso che restava: la scrittura successiva aspettava la precedente nello scope della schermata, quindi una scelta fatta mentre l'altra era ancora in scrittura e in disegno, con «Fatto» subito dopo, non veniva scritta. Ora la schermata non trattiene niente: consegna la scelta appena fatta. L'ordine delle scritture non dipende dal dispatcher: ogni lavoro parte nel thread di chi lo chiede e prende il suo turno prima di sospendersi (`CoroutineStart.UNDISPATCHED`), perché lo scope dell'applicazione gira su più thread. L'avviso a schermo per un salvataggio fallito resta; il ridisegno di chiusura, se fallisce, non dice niente: con lui non si perde nessuna scelta.

**Problemi:** nessuno.

**Verifica:** `./gradlew assembleDebug testDebugUnitTest lint detekt`. `SettingsWorkTest`, sei casi. Non provato su device: la casella della Fase 49 è aperta.

**Prossimo:** la verifica su device del committente.

---

## 2026-12-01 - La CI passa dal mirror di Google di Maven Central

**Fatto:** richiesta del committente, dopo due giri di CI della famiglia fermati lo stesso giorno dal 429 di Maven Central prima che partisse un test (qui il primo giro di `aa57289`, con l'immagine Android di Robolectric; su un'altra app un jar di Robolectric): «fai quelle modifiche così chiudiamo quel fastidioso problema alla radice. Fallo per tutti i repo». Un passo nuovo in `ci.yml`, `release.yml` e `instrumented-tests.yml` copia `gradle/google-maven-mirror.init.gradle.kts` nella cartella `init.d` di Gradle: ogni giro di Gradle del job chiede prima al mirror di Google, per i jar della build e per l'immagine che Robolectric scarica da sé. Nessun comando può dimenticarlo.

**Decisioni:** lo script nella cartella `init.d` e non il flag `--init-script` su ogni comando: vale anche per i comandi aggiunti dopo e per quello lanciato dall'emulatore nei test strumentati. I trigger non cambiano: nelle altre app un ramo con una pull request girava due volte a ogni push, qui `ci.yml` parte solo su `push` e ha già un gruppo di concorrenza.

**Problemi:** nessuno.

**Verifica:** modifica ai workflow e alla documentazione, nessun bump di versione (regola in CLAUDE.md). Provato in locale prima del push: con lo script, una risoluzione con le dipendenze rilette ha fatto 306 richieste al mirror e nessuna a `repo.maven.apache.org`. I tre workflow letti come YAML dopo la modifica.

**Prossimo:** il giro di CI di questo push, il primo che passa dal mirror.

---

## 2026-12-01 - L'archivio del piano, e il diario archiviato

**Fatto:** richiesta del committente: «portare la regola di archiviazione anche in Saldo se è possibile», quella con cui le app sorelle tengono corto il piano. `PLANNING.md` è ora il piano vivo: due sezioni nuove in testa, «Come è fatto» e «Stato», poi convenzioni, ADR, la roadmap v3.0 con le fasi che hanno una casella aperta, le fasi da valutare, le note e i bug. Le fasi chiuse sono in `docs/planning/01-fasi-0-48.md`, congelato: le roadmap v1.0 e v2.0 intere e le fasi della v3.0 chiuse fino a oggi (dalla 36 alla 40, la 42, dalla 46 alla 48). `tools/planning_index.py` scrive l'indice `docs/planning/README.md` (78 titoli), con `--check` e con `--chiuse`, che elenca e pesa le fasi chiuse rimaste nel piano. `PLANNING.md` passa da 328 a 137 KB. La regola è riportata in `CLAUDE.md` e in `docs/CLAUDE.md`, la cartella nel README. Archiviato anche il diario, che con le due voci del 1 dicembre aveva passato le 1000 righe della sua regola (1019): `devlog-2026-12-01.md`.

**Decisioni:** la soglia è un peso, ~80 KB di fasi chiuse, o una release: il piano scrive un paragrafo per riga e le righe non misurano niente. Gli ADR restano nel piano vivo e non si archiviano: il codice li cita per numero e si emendano sul posto. Una fase con una casella aperta resta nel piano vivo, quindi le Fasi 41, 43, 44 e 45, consegnate ma con la verifica su device mai spuntata, non sono in archivio. La Fase 23 è archiviata con le dieci voci del Play Store non spuntate: il suo testo le dichiara procedura da rileggere e non lavoro pendente, e «Stato» dice dove sono. Nell'archivio i collegamenti relativi sono riscritti da `./` a `../../`, la sola modifica al testo spostato: da `docs/planning/` gli originali non avrebbero funzionato. Nessuna sezione «Aperto» come nelle sorelle: in Saldo le caselle aperte stanno nelle loro fasi, che restano nel piano.

**Problemi:** nessuno. Lo spostamento è fatto da uno script e verificato riga per riga: le 1012 righe di contenuto del piano di prima ci sono tutte, una volta ciascuna, fra piano vivo e archivio.

**Verifica:** modifica di sola documentazione e di uno script in `tools/`, nessun bump di versione (regola in CLAUDE.md). `python tools/planning_index.py --check` a posto, `--chiuse` a zero dopo l'archivio; i 17 collegamenti relativi dell'archivio e quelli del piano controllati uno per uno.

**Prossimo:** il merge della PR, che è del committente. Le verifiche su device delle Fasi 41, 43, 44 e 45: se sono state fatte si spuntano, e le fasi vanno nel prossimo archivio.

---
