[Torna all'indice](README.md)

# 🏠 Widget

Saldo ha tre widget per la schermata home: "A colpo d'occhio", "Budget" e "In parole". Si aggiungono dal menu dei widget del launcher o dalle Impostazioni di Saldo, e si configurano con una pressione prolungata. Vanno da una cella in su: ogni misura ha una forma sua, e quando li ridimensioni si ridispongono da soli.

Le cifre sono senza centesimi, che restano nell'app; sotto i dieci euro i centesimi si vedono. Quello che ti resta è arrotondato per difetto, mai per eccesso.

## A colpo d'occhio

Come va il mese rispetto al tuo solito.

- La **cifra** è quanto hai speso dal primo del mese a oggi.
- La **frase** dice di quanto sei sotto o sopra il solito. Il solito è la media di quanto avevi speso a questo stesso giorno negli ultimi tre mesi completi. Una differenza minore di un ventesimo di un tuo mese si legge "In linea col solito".
- L'**anello** è quanto hai speso sul totale di un tuo mese tipico, e la tacca segna dove saresti di solito oggi. Diventa ambra quando sei sopra il solito.
- L'ultima riga è il **saldo totale**, lo stesso della Dashboard.
- Su una card larga quattro colonne e alta due righe c'è anche il **mese giorno per giorno**, una barra per giorno. Un giorno molto più caro degli altri, come quello dell'affitto, ha la barra tagliata in alto: così gli altri restano leggibili.

Un mese conta nel solito solo se l'hai registrato davvero: un mese senza spese non conta, e il primo mese d'uso conta se è cominciato nei suoi primi sette giorni. Finché non c'è un mese con cui fare il confronto, l'anello segna i giorni passati, con la data di oggi al centro, e la frase non c'è.

## Budget

Un budget in un anello: quanto resta e fino a quando.

- L'anello si riempie con quanto hai speso, e la tacca è oggi. Se la spesa corre più dei giorni diventa ambra e la frase dice "In anticipo sui giorni"; oltre il budget diventa rosa e la cifra dice di quanto.
- Finché il budget tiene, la frase dice circa quanto puoi spendere al giorno. Per il budget totale è la stessa cifra di "Spendibile oggi", che conta anche gli addebiti già in arrivo.
- Nelle sue impostazioni scegli **quale budget** mostrare: quello totale, quello di una categoria o il più vicino al limite, che cambia da solo. Puoi metterne più di uno.
- Su una card larga quattro colonne, o alta tre righe, in fondo ci sono anche **gli altri budget**, ognuno con quanto resta. Quelli che non ci stanno sono contati.

Un tocco apre il tastierino per aggiungere una spesa; se il budget è di una categoria, la spesa parte già con quella. Vale anche per gli altri budget in fondo alla card. Senza nessun budget il widget ti porta a impostarne uno.

## In parole

Quanto puoi ancora spendere, e cosa sta per arrivare.

- Con un budget totale la cifra è quello che puoi ancora spendere fino alla fine del suo periodo, con quanto al giorno. Se spese e addebiti in arrivo lo superano, dice di quanto.
- Senza un budget totale nella valuta principale, la cifra è quanto hai speso nel mese, con la differenza dal solito.
- Sotto ci sono i **prossimi addebiti** ricorrenti, con il giorno e l'importo quando è fisso: uno su una card stretta, un elenco su una larga.

## Le impostazioni

In cima c'è il widget vero, e i pulsanti delle misure lo mostrano a ognuna. Ogni scelta vale subito; "Fatto" chiude e basta.

- **Sfondo**: chiaro, scuro, come il telefono o un colore fra sette (blu, blu chiaro, verde, turchese, viola, terracotta, ocra), con la sua **opacità** a passi del 5%.
- **Finitura**: piatta, o una luce tratta dallo stesso colore: *Luce* da un angolo, *Vetro* dall'alto con un filo sul bordo, *Aurora* due tinte dagli angoli opposti.
- **Contenuto**: cosa mostra ogni widget oltre alla cifra.
- **Al tocco**: apre Saldo o aggiunge una spesa.
- **Riservatezza**: nasconde gli importi.

"Ripristina questo widget" rimette tutto come al primo posizionamento, tranne il budget scelto.

Sotto il 50% di opacità la card lascia vedere lo sfondo del telefono, e il colore del testo lo decide quello: scuro se Android dice che lo sfondo è chiaro, bianco altrimenti. Una card chiara o scura tiene invece il testo che le è proprio. Se cambi lo sfondo del telefono, un widget trasparente aggiorna il colore del testo al suo prossimo aggiornamento.

## Quando si aggiornano

I widget si ridisegnano quando registri, modifichi o elimini un movimento, quando cambi un budget, una categoria, un conto o una regola ricorrente, e poco dopo mezzanotte. La sveglia di mezzanotte non sveglia il telefono: scatta al primo risveglio, l'unico momento in cui la home si vede.

Senza nessun widget sulla home, Saldo non fa niente di tutto questo.

## Cifre e blocco dell'app

Con il [blocco dell'app](blocco-app.md) attivo i widget non mostrano importi: la home non è dietro il PIN. Al loro posto dicono come va ("Sotto il solito", "Nel budget"), le percentuali, i giorni e il nome degli addebiti. L'interruttore "Nascondi gli importi" fa la stessa cosa su un widget solo, anche senza blocco.
