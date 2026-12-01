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

## 2026-12-01 - L'archivio del piano, e il diario archiviato

**Fatto:** richiesta del committente: «portare la regola di archiviazione anche in Saldo se è possibile», quella con cui le app sorelle tengono corto il piano. `PLANNING.md` è ora il piano vivo: due sezioni nuove in testa, «Come è fatto» e «Stato», poi convenzioni, ADR, la roadmap v3.0 con le fasi che hanno una casella aperta, le fasi da valutare, le note e i bug. Le fasi chiuse sono in `docs/planning/01-fasi-0-48.md`, congelato: le roadmap v1.0 e v2.0 intere e le fasi della v3.0 chiuse fino a oggi (dalla 36 alla 40, la 42, dalla 46 alla 48). `tools/planning_index.py` scrive l'indice `docs/planning/README.md` (78 titoli), con `--check` e con `--chiuse`, che elenca e pesa le fasi chiuse rimaste nel piano. `PLANNING.md` passa da 328 a 137 KB. La regola è riportata in `CLAUDE.md` e in `docs/CLAUDE.md`, la cartella nel README. Archiviato anche il diario, che con le due voci del 1 dicembre aveva passato le 1000 righe della sua regola (1019): `devlog-2026-12-01.md`.

**Decisioni:** la soglia è un peso, ~80 KB di fasi chiuse, o una release: il piano scrive un paragrafo per riga e le righe non misurano niente. Gli ADR restano nel piano vivo e non si archiviano: il codice li cita per numero e si emendano sul posto. Una fase con una casella aperta resta nel piano vivo, quindi le Fasi 41, 43, 44 e 45, consegnate ma con la verifica su device mai spuntata, non sono in archivio. La Fase 23 è archiviata con le dieci voci del Play Store non spuntate: il suo testo le dichiara procedura da rileggere e non lavoro pendente, e «Stato» dice dove sono. Nell'archivio i collegamenti relativi sono riscritti da `./` a `../../`, la sola modifica al testo spostato: da `docs/planning/` gli originali non avrebbero funzionato. Nessuna sezione «Aperto» come nelle sorelle: in Saldo le caselle aperte stanno nelle loro fasi, che restano nel piano.

**Problemi:** nessuno. Lo spostamento è fatto da uno script e verificato riga per riga: le 1012 righe di contenuto del piano di prima ci sono tutte, una volta ciascuna, fra piano vivo e archivio.

**Verifica:** modifica di sola documentazione e di uno script in `tools/`, nessun bump di versione (regola in CLAUDE.md). `python tools/planning_index.py --check` a posto, `--chiuse` a zero dopo l'archivio; i 17 collegamenti relativi dell'archivio e quelli del piano controllati uno per uno.

**Prossimo:** il merge della PR, che è del committente. Le verifiche su device delle Fasi 41, 43, 44 e 45: se sono state fatte si spuntano, e le fasi vanno nel prossimo archivio.

---
