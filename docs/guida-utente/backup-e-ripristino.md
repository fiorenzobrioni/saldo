[Torna all'indice](README.md)

# 💾 Backup e ripristino

Il backup di Saldo è un file che scegli tu dove salvare. Non serve nessun account, non serve la rete e non c'è nessun cloud in mezzo, a meno che non lo scegli tu: l'app scrive il file dove indichi (memoria del telefono, Drive, qualsiasi provider di documenti) e il resto è tuo. Tutto avviene da Impostazioni > Backup.

## Cosa c'è dentro un backup

Il file contiene tutto quello che hai messo nell'app:

- conti (con saldo iniziale, tipo, colore, ordine, archiviati compresi) e movimenti, tag inclusi
- categorie, il loro ordine e le categorie personalizzate
- movimenti ricorrenti, budget e obiettivi di risparmio
- controparti, note, esclusioni dalle statistiche, rimborsi, promemoria: i movimenti tornano esattamente come li avevi registrati
- le **impostazioni**: tema, valuta principale, conversione automatica delle valute, conto predefinito, promemoria pre-rinnovo, primo giorno della settimana, separatore CSV, card visibili in Dashboard

L'ultima riga è la differenza pratica quando cambi telefono: ripristini il backup e ritrovi l'app configurata come l'avevi lasciata, non solo i numeri.

Restano fuori due cose, di proposito:

- il **PIN del blocco app** e le sue opzioni: un file di backup può finire in mille posti, e un PIN di sei cifre dentro un file si indovina in fretta. Dopo un ripristino il blocco si riattiva da Impostazioni > Sicurezza, in trenta secondi.
- la **cache dei tassi di cambio** e l'esito della ricerca ricorrenze: non sono dati tuoi, si ricostruiscono da soli.

## La copia automatica

Un backup che dipende dalla memoria prima o poi non c'è. In Impostazioni > Backup, "Copia automatica" lo fa al posto tuo:

1. Se vuoi le copie cifrate, attiva "Proteggi con una passphrase".
2. Tocca "Scegli la cartella" e indicane una nella finestra di sistema (puoi crearla lì).

Da quel momento Saldo salva una copia ogni giorno in cui qualcosa è cambiato, anche ad app chiusa. Restano la copia di ciascuno degli ultimi cinque giorni e quella di ciascuno degli ultimi quattro mesi: le prime per un errore visto subito, le altre per uno visto tardi. Saldo cancella solo le copie che ha scritto lei, gli altri file della cartella non li tocca. Ogni copia è un normale file di backup: si ripristina come gli altri.

### Dove metterla

**Una cartella sul telefono non ti protegge se perdi il telefono.** Ti protegge da un errore o da una disinstallazione. Per una copia che sopravviva al telefono:

- scegli una cartella di un servizio che si sincronizza, se compare nella finestra di sistema (per esempio Nextcloud);
- oppure scegli una cartella del telefono e falla sincronizzare da un'altra app (per esempio Syncthing);
- oppure accendi [il backup del telefono](#saldo-nel-backup-del-telefono), qui sotto;
- oppure continua a esportare ogni tanto un backup altrove, a mano. **Google Drive** accetta un file esportato, ma non offre le sue cartelle alle altre app: per la copia automatica non si può scegliere.

La schermata dice sempre se la cartella è sul telefono.

### La passphrase delle copie

Per scrivere una copia cifrata senza chiederti nulla, Saldo conserva la passphrase su questo telefono, protetta dal sistema, e da nessun'altra parte: non entra nel backup. **Annotala altrove.** Su un telefono nuovo il ripristino la chiede, e senza le copie non si aprono. Per cambiarla disattiva la copia automatica e riattivala.

### Se si ferma

Se la cartella viene cancellata o Saldo perde il permesso di usarla, una notifica te lo dice lo stesso giorno. Se la scrittura non riesce per un motivo che può passare da solo (memoria piena, servizio non raggiungibile) Saldo riprova ogni giorno e ti avvisa dopo tre. In Backup lo stato è sempre visibile.

"Disattiva" ferma le copie nuove e lascia quelle già scritte.

## Saldo nel backup del telefono

Android fa già il backup del telefono nel tuo account Google, se è attivo nelle impostazioni del telefono. Saldo di solito ne resta fuori. In Impostazioni > Backup, **Includi nel backup del telefono** ci fa entrare una copia, ed è il modo più semplice per non perdere niente se perdi il telefono.

- **È una tua scelta.** L'interruttore è spento finché non lo accendi, e finché è spento Android non prende nulla di Saldo.
- **È cifrata.** La copia va nel cloud solo se Android la cifra con il blocco schermo (PIN, sequenza o password). Senza blocco schermo non parte, e la schermata te lo dice.
- **La fa Android, non Saldo.** Di solito di notte, con il telefono in carica e connesso al Wi-Fi. Saldo aggiorna la sua copia una volta al giorno e ti mostra quando Android l'ha presa. Non può chiedergli di farlo prima.
- **Contiene quello che contiene un backup**: dati e impostazioni, non il PIN del blocco app.

### Su un telefono nuovo

Vale anche se il vecchio telefono è perso o rotto, purché Android avesse già preso la copia:

1. Configurando il telefono nuovo, entra con lo stesso account Google e scegli di ripristinare il backup di quello vecchio. È Android a chiederlo, insieme al PIN, alla sequenza o alla password che usavi sul vecchio: se salti quel passo, la copia non arriva.
2. Installa Saldo.
3. Al primo avvio Saldo trova la copia e ti chiede se riportare tutto com'era.

Se rispondi di no, la copia resta in Backup finché non la ripristini o la scarti. Anche disinstallando e reinstallando Saldo sullo stesso telefono la copia torna.

Il ripristino lo decide Android e Saldo non può garantirlo. Se i dati sono importanti, tieni anche un backup esportato fuori dal telefono: quello si ripristina sempre, su qualunque telefono.

### Farlo quando vuoi tu

Il backup si può avviare dalle impostazioni del telefono, nella sezione del backup di Google. Android prende la copia che Saldo aggiorna una volta al giorno: per comprendere anche i movimenti di oggi, prima spegni e riaccendi l'interruttore. Per il ripristino invece non c'è un comando: avviene installando Saldo. La copia non si può scaricare né aprire: per avere un file tuo c'è [l'esportazione](#esportare-un-backup).

### Più dispositivi

Saldo è pensata per un dispositivo solo. Usata su un telefono e su un tablet tiene due archivi separati, anche con lo stesso account Google: non si sincronizzano e non si uniscono, e ogni dispositivo ha il proprio backup di Android. Installando Saldo su un tablet già configurato, la copia del telefono di norma non viene proposta.

Per portare i dati su un altro dispositivo esporta un backup dal primo e ripristinalo sul secondo. Il ripristino **sostituisce** quello che c'è: se registri movimenti su entrambi, quelli del secondo vanno persi al ripristino successivo.

### Spegnerlo

Spegnendo l'interruttore la copia viene svuotata, e al backup successivo quella vuota sostituisce quella che Android aveva. Lo stesso succede con "Cancella tutti i dati".

## Esportare un backup

1. Apri Impostazioni > Backup.
2. Tocca "Esporta backup".
3. Scegli nome e destinazione nella finestra di sistema.

Il nome proposto contiene la data (`saldo-backup-2026-07-31.json`), così i file si ordinano da soli. La schermata mostra sempre la data dell'ultimo backup riuscito, o dice che non ne hai mai fatto uno. Una volta scelta la destinazione puoi lasciare la schermata: il backup viene completato comunque.

## Proteggere il file con una passphrase

Sotto il bottone di export c'è l'interruttore "Proteggi con una passphrase". Spento, il file è un JSON leggibile: chiunque lo apra vede i tuoi movimenti. Acceso, il file viene cifrato (AES-256) con una chiave derivata dalla passphrase sul dispositivo, e senza quella passphrase non è leggibile da nessuno, Saldo compresa.

Con la protezione attiva il bottone diventa "Cifra ed esporta" e l'app chiede la passphrase **prima** di farti scegliere la destinazione, due volte, per essere sicura che non ci sia un errore di battitura nell'unica copia che esiste. Se Android chiude Saldo mentre scegli la destinazione, la passphrase non c'è più: l'app non scrive nulla e ti chiede di esportare di nuovo, non salva mai in chiaro un file che volevi cifrato.

**Non c'è modo di recuperare la passphrase.** Saldo funziona offline e quella di un file esportato non la salva da nessuna parte: se la perdi, quel file non è più ripristinabile. I dati sul telefono non sono toccati, e puoi esportare un backup nuovo in qualsiasi momento. Vale lo stesso patto del PIN: nessuna email di recupero, nessuna domanda di sicurezza.

Il file cifrato resta un `.json` e continua a dichiarare in testa che cosa è (un backup di Saldo, cifrato): ciò che non si legge è il contenuto. Il nome proposto porta un `-enc` in coda (`saldo-backup-2026-07-31-enc.json`), solo per riconoscerlo a occhio in una cartella: al momento del ripristino Saldo guarda il contenuto del file, non il nome, quindi puoi rinominarlo come vuoi.

## Ripristinare

1. Apri Impostazioni > Backup.
2. Tocca "Ripristina da backup" e scegli il file.
3. Se il file è cifrato, l'app chiede la passphrase. Una passphrase sbagliata te lo dice subito e ti lascia riprovare senza cancellare quello che hai scritto.
4. Prima di toccare qualsiasi cosa, Saldo mostra **cosa contiene il file**: la data dell'export, quanti conti, movimenti, categorie, ricorrenze, tag, budget e obiettivi, e se porta con sé le impostazioni.
5. Confermi, e i dati attuali vengono sostituiti.

Il ripristino **sostituisce** tutto quello che c'è nell'app, non lo aggiunge (per aggiungere movimenti a quelli esistenti c'è l'[importazione CSV](esportazione-importazione-csv.md)). Se qualcosa va storto durante la scrittura, l'operazione viene annullata per intero e i dati attuali restano come erano.

Il ripristino è disponibile anche al primo avvio: nella schermata di benvenuto, invece di creare il primo conto, puoi partire da un backup, cifrato o no.

## Note pratiche

- I backup esportati da versioni precedenti di Saldo restano importabili, anche se non contengono le impostazioni: in quel caso i dati tornano al loro posto e le impostazioni di questo telefono non vengono cambiate.
- La cifratura è una scelta per file: puoi tenerla spenta per il backup che archivi in casa e accenderla per quello che carichi su un servizio online.
- Cambiare telefono: esporta un backup, copia il file sul telefono nuovo, installa Saldo e ripristina dal primo avvio.
- **Promemoria di backup**: tace quando la copia automatica funziona in una cartella fuori dal telefono, o quando Android ha preso la copia nell'ultima settimana. In Impostazioni > Notifiche puoi attivare un avviso quando l'ultimo backup è più vecchio di 7, 14 o 30 giorni (o se non ne hai mai fatto uno). L'avviso arriva una volta per scadenza e si ripete a ogni intervallo finché non esporti un nuovo backup; il tap apre direttamente questa schermata. È spento di default, come tutte le notifiche di Saldo.
- Nella stessa schermata c'è anche **Cancella tutti i dati**, che riporta l'app a com'era il primo giorno. La conferma ricorda quando hai fatto l'ultimo backup, proprio perché è l'unico modo di tornare indietro.
