# L'archivio di PLANNING

Le fasi chiuse di Saldo, un periodo per file, **congelate**: non si modificano. Il piano vivo
(stato, ADR, fasi con qualcosa di aperto, fasi da valutare, note e bug) è
[`PLANNING.md`](../../PLANNING.md), che dice anche come si archivia. Un lavoro che riapre o
cambia una di queste fasi è una fase nuova lì, con il rimando a quella che cambia.

Questo indice è scritto da `tools/planning_index.py`: non si modifica a mano. Ogni titolo
dell'archivio (le roadmap, le fasi, le loro sottosezioni) con la sua riga, per cercare un
rimando per nome e leggere dal punto giusto. Le fasi del piano vivo non ci sono: sono in
`PLANNING.md` e si cercano lì.


## [01-fasi-0-48.md](01-fasi-0-48.md): PLANNING, archivio 01: dalla Fase 0 alla Fase 48, fino al 1 dicembre 2026

- L9: Roadmap v1.0 (MVP)
  - L11: Fase 0 - Setup progetto
  - L24: Fase 1 - Data layer (fondamenta)
  - L39: Fase 2 - Account
  - L48: Fase 3 - Movimenti (CRUD)
  - L60: Fase 4 - Categorie
  - L67: Fase 5 - Dashboard "Oggi"
  - L81: Fase 6 - Ricorrenze
  - L97: Fase 6.5 - Design system e omogeneità (dalla review di luglio 2026)
  - L110: Fase 7 - Ricerca, filtri e statistiche
  - L127: Fase 8 - Backup, export, import (locale)
  - L137: Fase 9 - Impostazioni, i18n, rifinitura
  - L146: Fase 9.5 - Budget, spendibile oggi e dashboard configurabile (anticipata alla v1.0)
  - L160: Fase 9.6 - Rifinitura premium e ottimizzazioni (2ª review, luglio 2026)
  - L173: Fase 9.7 - Fix dalla terza review completa (luglio 2026)
  - L184: Fase 9.8 - Flag budget per conto e indicatori card Saldo totale (luglio 2026)
  - L195: Fase 9.9 - Avviso modifiche non salvate negli editor (luglio 2026)
  - L204: Fase 9.10 - Carte di credito a saldo (luglio 2026)
  - L216: Fase 9.11 - Tassonomia carte e rifiniture dalla review carte di credito (luglio 2026)
  - L225: Fase 9.12 - Conto di risparmio, descrizioni dei tipi e ritiro della carta di debito (luglio 2026)
  - L235: Fase 9.13 - Categoria Prestiti & Finanziamenti, info budget e pulizia note (luglio 2026)
  - L244: Fase 9.14 - Dettaglio del calcolo nella card Spendibile oggi (luglio 2026)
  - L253: Fase 9.15 - Trasferimenti ricorrenti (luglio 2026)
  - L263: Fase 9.16 - Import CSV, anticipato alla v1.0 (luglio 2026)
- L271: Fasi anticipate dalla roadmap v2.0 (implementate prima della v1.0)
  - L275: Fase 10.0 - Obiettivi di risparmio (luglio 2026)
  - L288: Fase 10.1 - Hero saldo e recap mensile "Saldo Wrapped" (luglio 2026)
  - L303: Fase 10.2 - Toggle teaser recap e grafici premium (luglio 2026)
  - L313: Fase 10.3 - Recap: media giornaliera e tema adattivo (luglio 2026)
  - L321: Fase 10.4 - Proiezione saldo a fine mese (luglio 2026)
  - L332: Fase 10.5 - Indicatore movimenti da ricorrenza e filtro per origine (luglio 2026)
  - L341: Fase 10.6 - Saldo ad oggi per singolo conto (luglio 2026)
  - L351: Fase 10.7 - Card Saldo totale: dettaglio conti configurabile e stato di apertura persistente (luglio 2026)
  - L362: Fase 10.8 - Righe conti piu compatte e colore predefinito per tipo (luglio 2026)
  - L371: Fase 10.9 - Schermata Conti: sottototali per tipo e riordino manuale (luglio 2026)
  - L381: Fase 10.10 - Schermata Conti: spazio al nome, info riordino, "ad oggi" nei gruppi (luglio 2026)
  - L390: Fase 10.11 - "Ad oggi" a icona anche nel breakdown della Dashboard (luglio 2026)
  - L397: Fase 10.12 - Editor movimenti "premium" (luglio 2026)
  - L409: Fase 10.13 - Coerenza "premium" per tutti gli editor (luglio 2026)
  - L424: Fase 10.14 - Fix dalla quarta review completa (luglio 2026)
  - L441: Fase 10.15 - Nota del movimento, cancellazione dati e filtro "senza categoria" (luglio 2026)
  - L456: Fase 10.16 - Segnalazione multi-valuta nelle Statistiche (luglio 2026)
  - L468: Fase 10.17 - Inserimento movimenti: tastierino in-app e form compatto (luglio 2026)
  - L487: Fase 10.18 - Widget di inserimento rapido (luglio 2026)
  - L505: Fase 10.19 - Widget: refresh, tema day/night e rifiniture (luglio 2026)
  - L516: Fase 10.20 - Widget: due provider e pin dalle impostazioni (luglio 2026)
  - L526: Fase 10.21 - Widget statici: meno refresh, meno memoria (luglio 2026)
  - L540: Fase 11 - Prestiti e finanziamenti come tipo di conto
  - L557: Fase 11.1 - Anteprime del picker statiche (luglio 2026)
  - L565: Fase 11.5 - Release v1.0 (pubblicazione su GitHub)
- L575: Roadmap v2.0
  - L591: Fase 12 - Crediti e debiti verso persone
  - L608: Fase 13 - Movimenti futuri, scadenze e stime allineate
  - L623: Fase 14 - Blocco app (PIN, biometria, FLAG_SECURE)
  - L635: Fase 16 - Gestione tag dedicata
  - L647: Fase 17 - Multi-valuta con conversione automatica
  - L673: Fase 19 - Rilevamento automatico delle ricorrenze
  - L690: Fase 22.0 - Backup completo: le impostazioni nel file (31 luglio 2026)
  - L704: Fase 22 - Cifratura del backup con passphrase (31 luglio 2026)
  - L720: Fase 22.1 - Review dell'onboarding a chiusura della v2.0 (31 luglio 2026)
  - L731: Fase 32 - Tile delle Impostazioni rapide per l'aggiunta veloce
  - L744: Fase 33 - Inserimento rapido testuale
  - L757: Fase 23 - Release v2.0
- L801: Roadmap v3.0, le fasi chiuse fino al 1 dicembre 2026
  - L803: Fase 36 - Review UX di agosto 2026: header informativo, confronto mensile, FAB unificati (11 agosto 2026)
  - L819: Fase 37 - Widget home su RemoteViews: review tecnica e grafica (19 agosto 2026)
  - L835: Fase 38 - Fix dalla review completa di settembre 2026 (5 settembre 2026)
  - L850: Fase 39 - Funzionalità dalla review completa di settembre 2026 (5 settembre 2026)
    - L854: F1 - Dettaglio del conto
    - L865: F2 - Duplica movimento
    - L875: F3 - Pausa di una regola ricorrente
    - L884: F4 - Promemoria di backup
    - L892: F5 - Import CSV: mappatura manuale delle colonne
  - L901: Fase 40 - Screenshot del README generati dai test (25 settembre 2026)
  - L913: Fase 42 - Frequenza quadrimestrale e nuove icone (26 settembre 2026)
  - L920: Fase 46 - L'icona nella serie di famiglia (9 novembre 2026)
  - L933: Fase 47 - Il settimo colore dei widget (16 novembre 2026)
  - L944: Fase 48 - La finitura dello sfondo dei widget (1 dicembre 2026)

## [02-fasi-41-49.md](02-fasi-41-49.md): PLANNING, archivio 02: dalla Fase 41 alla Fase 49, fino al 9 dicembre 2026

- L9: Roadmap v3.0, le fasi chiuse fino al 9 dicembre 2026
  - L11: Fase 41 - Lo stile di famiglia: widget, notifiche e guida (25 settembre 2026)
  - L27: Fase 43 - Widget: scala tipografica e angolo del launcher (13 ottobre 2026)
  - L46: Fase 44 - Impostazioni del widget: la grammatica di famiglia (16 ottobre 2026)
  - L61: Fase 45 - Widget del mese e un solo widget di aggiunta (16 ottobre 2026)
  - L76: Fase 49 - I widget seguono le loro impostazioni (1 dicembre 2026)
