[Torna all'indice](README.md)

# ⚡ Aggiunta rapida: scorciatoie, widget, tile e testo

Registrare una spesa è l'operazione più frequente, quindi Saldo offre più porte per farlo. Nessuna di queste sostituisce l'editor completo: sono scorciatoie per il caso normale, e da tutte si può passare all'app.

## Scorciatoie dall'icona dell'app

Una pressione prolungata sull'icona di Saldo apre tre voci: nuova spesa, nuova entrata, nuovo trasferimento. Ognuna apre direttamente l'editor completo, già impostato sul tipo scelto.

## Dal widget Budget

Un tocco sul widget [Budget](widget.md) apre una **schermata rapida** sopra il launcher, con il tastierino già pronto: scrivi l'importo e salvi, senza che l'app si apra per intero. Se il budget è di una categoria, la spesa parte già con quella. Anche gli altri due widget possono farlo: la voce è "Al tocco" nelle loro impostazioni.

Il conto è quello predefinito e, dove il widget non ne dice una, la categoria è la più usata: si cambiano entrambi nella schermata.

Il widget "Aggiunta rapida" delle versioni precedenti, la griglia di categorie, non c'è più: con l'aggiornamento sparisce dalla home.

## Tile nelle Impostazioni rapide

Nella tendina delle impostazioni rapide di Android puoi aggiungere la tile **"Aggiungi spesa"** (dalla schermata di modifica dei riquadri; l'app non la piazza da sola). Un tocco chiude la tendina e apre la stessa schermata rapida, con il tastierino pronto.

La tile porta **sempre a una spesa**: è il caso dominante, e una scelta del tipo costerebbe un tocco in più a chi vuole quello. Il conto è quello predefinito e la categoria è la più usata, entrambe cambiabili nella schermata.

A schermo bloccato Android chiede prima di sbloccare il telefono. Se hai attivato il blocco app con PIN, la schermata rapida lo chiede come ogni altra parte dell'app: una scorciatoia che aggira il blocco sarebbe un buco, non una comodità.

## Inserimento rapido testuale

Nella schermata rapida di widget e tile, sopra il form, c'è una riga di testo. Puoi scrivere in un colpo quello che hai speso:

- `12,50 pizza` - importo e descrizione
- `8 taxi ieri` - con la data
- `25.90 spesa 3/7` - con una data breve, letta nell'ordine della tua lingua
- `12,50 € pizza` - il simbolo o il codice della valuta si possono scrivere, prima o dopo

L'app compila importo, descrizione e data, ed evidenzia i campi che ha dedotto. La categoria la propone da quello che hai già scritto in passato: prima guarda i nomi delle tue categorie, poi le descrizioni che hai usato per quella parola. Per questo migliora con l'uso, invece di invecchiare come farebbe un dizionario di parole chiave.

Il principio è uno solo, e vale sopra ogni comodità: **il testo precompila e non salva mai da solo, e quando non è sicuro tace invece di indovinare.**

- Se l'importo è ambiguo, non ne mette nessuno e lascia il tastierino aperto sul campo importo.
- Se la categoria non è chiara (per esempio due categorie corrispondono alla stessa parola), non ne preseleziona nessuna: resta quella più usata, come sarebbe stato senza testo.
- Una scelta fatta a mano, col tastierino o dai selettori, non viene mai scavalcata da quello che scrivi dopo. Se hai già digitato l'importo, un numero nel testo fa parte della descrizione.

Il salvataggio è sempre un tuo tocco, e prima di toccarlo vedi esattamente cosa verrà salvato.

## Se l'app è ancora vuota

Se non hai nemmeno un conto (o nessuna categoria del tipo richiesto), la schermata rapida non mostra un form che non potrebbe salvare: spiega cosa manca e offre un tasto per aprire Saldo e crearlo.
