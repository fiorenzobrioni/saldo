[Torna all'indice](README.md)

# 💰 Budget

Un budget è un tetto di spesa per un periodo. Puoi averne uno **complessivo**, su tutte le spese, e uno per ogni **categoria** di spesa. Si trovano in Impostazioni > Budget e nella card della Dashboard.

## Cosa conta

Un budget misura la spesa effettiva, la stessa cifra delle Statistiche:

- un rimborso la riduce;
- trasferimenti, rettifiche del saldo, prestiti a persone e movimenti esclusi dalle statistiche non contano;
- le spese dei conti con "Includi nel budget" spento non contano;
- un movimento con data futura conta dal suo giorno, uno da confermare da quando lo confermi.

## Il periodo

Ogni budget ha il suo, e si sceglie nell'editor:

- **Settimana**, da un giorno qualsiasi (all'inizio è quello scelto come primo giorno della settimana nelle Impostazioni);
- **Mese**, da un giorno qualsiasi: l'1 è il mese di calendario, il 27 va dal 27 al 26, comodo se conti dallo stipendio;
- **Anno**, dal primo giorno di un mese.

Sotto la scelta l'editor mostra il periodo in corso. Se il mese inizia il 29, il 30 o il 31, nei mesi più corti inizia l'ultimo giorno, poi torna al suo.

Cambiare il periodo di un budget esistente ha effetto subito: la spesa si conta di nuovo sui giorni del periodo nuovo, e gli avvisi possono arrivare di nuovo.

## Riportare quello che avanza

Con "Riporta quello che avanza" il residuo di un periodo passa al successivo:

- quello che non hai speso **alza** il limite del periodo dopo. Con 100 € al mese, se a giugno ne spendi 60, a luglio il limite è 140 €; se a luglio non spendi niente, ad agosto è 240 €;
- quello che hai speso in più lo **abbassa**, al massimo fino a zero. Se a giugno ne spendi 130, a luglio il limite è 70 €; se ne spendi 1.000, a luglio è zero e ad agosto torna quello di sempre.

Il conto parte dal periodo in corso quando accendi l'interruttore: i periodi precedenti non contano. La cifra riportata è sempre calcolata dai movimenti, quindi se correggi una spesa di un periodo chiuso cambia anche il limite di quello in corso.

Se cambi l'importo del budget, quanto riportato fino a quel momento resta com'è e il nuovo importo vale dal periodo in corso. Da lì in poi, una correzione a un movimento precedente non lo tocca più. Se cambi il periodo, o spegni e riaccendi il riporto, si riparte da zero.

## Gli avvisi

All'80% e al superamento del limite arriva una notifica, una sola per soglia e per periodo. Le soglie si misurano sul limite del periodo, riporto compreso.

## Spendibile oggi

Con un budget complessivo la Dashboard mostra quanto puoi ancora spendere al giorno fino alla fine del suo periodo: il limite, più o meno quanto riportato, meno lo speso, i movimenti da confermare, quelli già datati più avanti nel periodo e le ricorrenze a importo fisso ancora da arrivare. Con il riporto acceso contano anche i movimenti da confermare dei periodi già chiusi, perché una volta confermati riducono quanto riportato. Toccando la card il calcolo si apre voce per voce.
