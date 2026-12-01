"""L'indice dell'archivio di PLANNING (1 dicembre 2026).

Il piano vive in `PLANNING.md` (stato, ADR, fasi con qualcosa di aperto, fasi da valutare, note e
bug) e le fasi chiuse in `docs/planning/NN-<periodo>.md`, congelate. Questo script scrive
`docs/planning/README.md`: ogni titolo di ogni file d'archivio con la sua riga, così un rimando
per nome («Fase 22», «PLANNING, Fase 8») si risolve con una ricerca sull'indice e una lettura
dalla riga giusta.

Il piano vivo non ci sta: si cerca da sé, e l'indice cambia così solo quando si archivia (le
fasi chiuse di `PLANNING.md` passano in un nuovo file d'archivio). Allora si rilancia:

    python tools/planning_index.py           # riscrive l'indice
    python tools/planning_index.py --check   # esce con 1 se l'indice non è al passo
    python tools/planning_index.py --chiuse  # le fasi chiuse rimaste in PLANNING.md, con il peso
"""

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
PLAN = ROOT / "PLANNING.md"
ARCHIVE = ROOT / "docs" / "planning"
INDEX = ARCHIVE / "README.md"

# Oltre questo peso le fasi chiuse si archiviano (PLANNING.md, «Come è fatto»).
THRESHOLD_KB = 80

HEADER = """# L'archivio di PLANNING

Le fasi chiuse di Saldo, un periodo per file, **congelate**: non si modificano. Il piano vivo
(stato, ADR, fasi con qualcosa di aperto, fasi da valutare, note e bug) è
[`PLANNING.md`](../../PLANNING.md), che dice anche come si archivia. Un lavoro che riapre o
cambia una di queste fasi è una fase nuova lì, con il rimando a quella che cambia.

Questo indice è scritto da `tools/planning_index.py`: non si modifica a mano. Ogni titolo
dell'archivio (le roadmap, le fasi, le loro sottosezioni) con la sua riga, per cercare un
rimando per nome e leggere dal punto giusto. Le fasi del piano vivo non ci sono: sono in
`PLANNING.md` e si cercano lì.
"""

HEADING = re.compile(r"^(#{1,3}) (.+?)\s*$")
PHASE = re.compile(r"^## Fase ")
SECTION = re.compile(r"^#{1,2} ")
OPEN_BOX = re.compile(r"^\s*- \[ \]", re.MULTILINE)
DONE_BOX = re.compile(r"^\s*- \[x\]", re.MULTILINE)


def files() -> list[pathlib.Path]:
    return sorted(ARCHIVE.glob("[0-9][0-9]-*.md"))


def render() -> str:
    out = [HEADER]
    for path in files():
        lines = path.read_text(encoding="utf-8").splitlines()
        # Il primo titolo di un file d'archivio è il suo nome; gli altri `#` sono le roadmap.
        first = next((n for n, line in enumerate(lines) if line.startswith("# ")), None)
        name = lines[first][2:].strip() if first is not None else path.name
        out.append(f"\n## [{path.name}]({path.name}): {name}\n")
        for number, line in enumerate(lines, start=1):
            match = HEADING.match(line)
            if not match or number - 1 == first:
                continue
            indent = "  " * (len(match.group(1)) - 1)
            out.append(f"{indent}- L{number}: {match.group(2)}")
    return "\n".join(out) + "\n"


def closed_phases() -> list[tuple[str, int]]:
    """Le fasi di `PLANNING.md` con caselle e nessuna aperta: titolo e peso in byte."""
    lines = PLAN.read_text(encoding="utf-8").splitlines()
    starts = [n for n, line in enumerate(lines) if SECTION.match(line)] + [len(lines)]
    found = []
    for start, end in zip(starts, starts[1:]):
        if not PHASE.match(lines[start]):
            continue
        body = "\n".join(lines[start:end])
        if DONE_BOX.search(body) and not OPEN_BOX.search(body):
            found.append((lines[start][3:].strip(), len(body.encode("utf-8"))))
    return found


def main() -> int:
    if "--chiuse" in sys.argv:
        phases = closed_phases()
        for name, size in phases:
            print(f"{size / 1024:6.1f} KB  {name}")
        total = sum(size for _, size in phases) / 1024
        verdict = "da archiviare" if total > THRESHOLD_KB else "sotto la soglia"
        print(f"{total:6.1f} KB  in {len(phases)} fasi chiuse, soglia ~{THRESHOLD_KB} KB: {verdict}")
        return 0
    text = render()
    if "--check" in sys.argv:
        current = INDEX.read_text(encoding="utf-8") if INDEX.exists() else ""
        if current != text:
            print("docs/planning/README.md non è al passo: python tools/planning_index.py")
            return 1
        return 0
    INDEX.write_text(text, encoding="utf-8", newline="\n")
    print(f"{INDEX.relative_to(ROOT).as_posix()}: {text.count(chr(10) + '- L') + text.count('  - L')} titoli")
    return 0


if __name__ == "__main__":
    sys.exit(main())
