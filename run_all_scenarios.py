#!/usr/bin/env python3
"""
Executa a matriz completa de experimentos do Wave Order Picking e salva os
resultados em docs/resultados/.

Matriz completa (10 s, 30 s, 50 s e 600 s) em um unico comando:
  python3 run_all_scenarios.py --matriz-completa --retomar

Para cada combinacao (dataset x orcamento de tempo x repeticao) o script:
  1. executa o JAR oficial com -Dtempo.limite.ms e -Dmargem.seguranca.ms;
  2. guarda o arquivo de solucao e o log de cada execucao;
  3. valida a solucao (checker.py oficial, se numpy estiver disponivel;
     caso contrario, um validador interno equivalente);
  4. compara o objetivo com best_solutions/best_objectives.csv (acuracia/gap);
  5. grava um CSV incremental, um resumo por cenario e um relatorio Markdown.

Exemplos:
  # Validacao rapida: 2 instancias do dataset A com 10 s
  python3 run_all_scenarios.py --datasets a --tempos 10 --limite-instancia 2

  # Matriz reduzida (10 s, 30 s e 50 s) em todos os datasets, 3 repeticoes
  python3 run_all_scenarios.py --tempos 10 30 50 --repeticoes 3

  # Matriz completa: 10 s, 30 s, 50 s e 600 s em todos os datasets
  python3 run_all_scenarios.py --matriz-completa --retomar

  # Cenario oficial de 600 s (longo), retomando de onde parou
  python3 run_all_scenarios.py --tempo 600 --repeticoes 1 --retomar

  # Apenas regenerar o relatorio a partir do CSV existente
  python3 run_all_scenarios.py --somente-relatorio

O orcamento interno de tempo vai de 1 a 600 s (MAX_TEMPO_S). O processo e
envolvido por `timeout 605s`, exatamente como no run_challenge.py.
"""

from __future__ import annotations

import argparse
import csv
import importlib.util
import json
import os
import platform
import shutil
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

# Mesmos limites do run_challenge.py / enunciado oficial.
MAX_TEMPO_S = 600
MAX_RUNNING_TIME_S = 605  # timeout externo do processo (600 s + 5 s de folga)
XMX_PADRAO = "16g"
JAR_PADRAO = Path("target/ChallengeSBPO2025-1.0.jar")

# Orcamentos da matriz completa (--matriz-completa).
TEMPOS_MATRIZ_COMPLETA = (10.0, 30.0, 50.0, 600.0)

CAMPOS_CSV = [
    "data_hora",
    "cenario",
    "dataset",
    "instancia",
    "repeticao",
    "tempo_limite_s",
    "tempo_parede_s",
    "viavel",
    "objetivo",
    "referencia",
    "acuracia_pct",
    "gap_pct",
    "pedidos",
    "corredores",
    "unidades",
    "validacao",
    "codigo_retorno",
    "erro",
    "arquivo_solucao",
    "arquivo_log",
]


# ---------------------------------------------------------------------------
# Leitura de instancias e validacao
# ---------------------------------------------------------------------------


class ValidadorInterno:
    """Replica exatamente a logica de checker.py sem depender de numpy."""

    def __init__(self, caminho_entrada: Path):
        with open(caminho_entrada, "r", encoding="utf-8") as arquivo:
            primeira = arquivo.readline().split()
            n_pedidos, n_itens, n_corredores = (int(x) for x in primeira)

            def ler_mapas(quantidade: int) -> list[dict[int, int]]:
                mapas: list[dict[int, int]] = []
                for _ in range(quantidade):
                    partes = arquivo.readline().split()
                    d = int(partes[0])
                    mapas.append(
                        {
                            int(partes[2 * k + 1]): int(partes[2 * k + 2])
                            for k in range(d)
                        }
                    )
                return mapas

            self.pedidos = ler_mapas(n_pedidos)
            self.corredores = ler_mapas(n_corredores)
            limites = arquivo.readline().split()
            self.lb, self.ub = int(limites[0]), int(limites[1])
            self.n_itens = n_itens

    def avaliar(self, caminho_saida: Path) -> dict:
        with open(caminho_saida, "r", encoding="utf-8") as arquivo:
            linhas = [linha.strip() for linha in arquivo if linha.strip()]

        n_pedidos = int(linhas[0])
        pedidos = [int(x) for x in linhas[1 : 1 + n_pedidos]]
        n_corredores = int(linhas[1 + n_pedidos])
        corredores = [
            int(x)
            for x in linhas[2 + n_pedidos : 2 + n_pedidos + n_corredores]
        ]

        # O checker oficial remove duplicatas antes de avaliar.
        pedidos = list(dict.fromkeys(pedidos))
        corredores = list(dict.fromkeys(corredores))

        total_unidades = sum(
            sum(self.pedidos[j].values()) for j in pedidos
        )

        viavel = self.lb <= total_unidades <= self.ub

        if viavel:
            itens_requeridos = set()
            for j in pedidos:
                itens_requeridos.update(self.pedidos[j].keys())

            for item in itens_requeridos:
                requerido = sum(self.pedidos[j].get(item, 0) for j in pedidos)
                disponivel = sum(
                    self.corredores[a].get(item, 0) for a in corredores
                )
                if requerido > disponivel:
                    viavel = False
                    break

        objetivo = (
            total_unidades / len(corredores) if corredores else 0.0
        )

        return {
            "viavel": viavel,
            "objetivo": objetivo,
            "total_unidades": total_unidades,
            "n_pedidos": len(pedidos),
            "n_corredores": len(corredores),
        }


class ValidadorOficial:
    """Adaptador para o checker.py oficial (requer numpy)."""

    def __init__(self, classe_checker, caminho_entrada: Path):
        self._checker = classe_checker()
        self._checker.read_input(str(caminho_entrada))
        self._interno = ValidadorInterno(caminho_entrada)

    def avaliar(self, caminho_saida: Path) -> dict:
        pedidos, corredores = self._checker.read_output(str(caminho_saida))
        viavel = self._checker.is_solution_feasible(pedidos, corredores)
        objetivo = self._checker.compute_objective_function(pedidos, corredores)
        contagens = self._interno.avaliar(caminho_saida)
        return {
            "viavel": bool(viavel),
            "objetivo": float(objetivo),
            "total_unidades": contagens["total_unidades"],
            "n_pedidos": contagens["n_pedidos"],
            "n_corredores": contagens["n_corredores"],
        }


def carregar_checker_oficial(caminho: Path):
    """Importa checker.py apenas se numpy estiver instalado."""
    try:
        spec = importlib.util.spec_from_file_location("checker_sbpo", caminho)
        modulo = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(modulo)  # type: ignore[union-attr]
        return modulo.WaveOrderPicking
    except Exception:
        return None


# ---------------------------------------------------------------------------
# Execucao do solver
# ---------------------------------------------------------------------------


def compilar(root: Path, pular_testes: bool) -> None:
    """Compila exatamente como run_challenge.py: mvn clean package."""
    if shutil.which("mvn"):
        comando = ["mvn", "clean", "package"]
    elif (root / "mvnw").exists():
        comando = [str(root / "mvnw"), "clean", "package"]
    else:
        raise RuntimeError("Maven nao encontrado (nem 'mvn' nem './mvnw').")

    if pular_testes:
        comando.append("-DskipTests")

    print(f"Compilando: {' '.join(comando)}", flush=True)
    resultado = subprocess.run(
        comando, cwd=root, capture_output=True, text=True
    )
    if resultado.returncode != 0:
        print(resultado.stdout, file=sys.stderr)
        print(resultado.stderr, file=sys.stderr)
        raise RuntimeError("Falha na compilacao Maven.")
    print("Compilacao concluida.", flush=True)


def comando_timeout() -> str | None:
    """Mesmo criterio do run_challenge.py (gtimeout no macOS, timeout no Linux)."""
    if platform.system() == "Darwin":
        return "gtimeout" if shutil.which("gtimeout") else None
    return "timeout" if shutil.which("timeout") else None


def executar(
    root: Path,
    jar: Path,
    entrada: Path,
    saida: Path,
    tempo_ms: int,
    margem_ms: int,
    xmx: str,
    timeout_s: float,
) -> tuple[int, float, str]:
    """Executa o JAR como run_challenge.py: timeout externo + java -Xmx16g -jar."""
    comando = [
        "java",
        f"-Xmx{xmx}",
        f"-Dtempo.limite.ms={tempo_ms}",
        f"-Dmargem.seguranca.ms={margem_ms}",
        "-jar",
        str(jar),
        str(entrada),
        str(saida),
    ]

    timeout_cmd = comando_timeout()
    if timeout_cmd is not None:
        comando = [timeout_cmd, f"{timeout_s:g}s", *comando]

    inicio = time.monotonic()
    try:
        processo = subprocess.run(
            comando,
            cwd=root,
            capture_output=True,
            text=True,
            timeout=timeout_s + 5,
        )
        duracao = time.monotonic() - inicio
        log = (processo.stdout or "") + (processo.stderr or "")
        if timeout_cmd is None and processo.returncode == 124:
            log += "\n[timeout do script]"
        return processo.returncode, duracao, log
    except subprocess.TimeoutExpired as exc:
        duracao = time.monotonic() - inicio
        saida_parcial = ""
        if exc.stdout:
            saida_parcial += exc.stdout if isinstance(exc.stdout, str) else exc.stdout.decode("utf-8", "replace")
        if exc.stderr:
            saida_parcial += exc.stderr if isinstance(exc.stderr, str) else exc.stderr.decode("utf-8", "replace")
        return 124, duracao, saida_parcial + "\n[timeout do script]"


# ---------------------------------------------------------------------------
# CSV e relatorio
# ---------------------------------------------------------------------------


def carregar_referencias(caminho: Path) -> dict[tuple[str, str], float]:
    referencias: dict[tuple[str, str], float] = {}
    if not caminho.exists():
        return referencias
    with open(caminho, "r", encoding="utf-8") as arquivo:
        for linha in csv.DictReader(arquivo):
            try:
                chave = (
                    linha["dataset"].strip().lower(),
                    linha["instance"].strip(),
                )
                referencias[chave] = float(linha["best_objective"])
            except (KeyError, TypeError, ValueError):
                continue
    return referencias


def chave_execucao(linha: dict) -> tuple[str, str, str, str]:
    return (
        str(linha.get("cenario", "")),
        str(linha.get("dataset", "")),
        str(linha.get("instancia", "")),
        str(linha.get("repeticao", "")),
    )


def carregar_csv(caminho: Path) -> dict[tuple[str, str, str, str], dict]:
    linhas: dict[tuple[str, str, str, str], dict] = {}
    if not caminho.exists():
        return linhas
    with open(caminho, "r", encoding="utf-8") as arquivo:
        for linha in csv.DictReader(arquivo):
            linha = {campo: linha.get(campo, "") for campo in CAMPOS_CSV}
            linhas[chave_execucao(linha)] = linha
    return linhas


def salvar_csv(caminho: Path, linhas: dict) -> None:
    caminho.parent.mkdir(parents=True, exist_ok=True)
    temporario = caminho.with_suffix(".tmp")
    with open(temporario, "w", encoding="utf-8", newline="") as arquivo:
        escritor = csv.DictWriter(
            arquivo, fieldnames=CAMPOS_CSV, extrasaction="ignore"
        )
        escritor.writeheader()
        for linha in linhas.values():
            escritor.writerow(linha)
    os.replace(temporario, caminho)


def num(valor, casas: int = 4):
    try:
        return round(float(valor), casas)
    except (TypeError, ValueError):
        return None


def agrupar(linhas: list[dict], campos: tuple[str, ...]) -> dict[tuple, list[dict]]:
    grupos: dict[tuple, list[dict]] = {}
    for linha in linhas:
        grupos.setdefault(tuple(linha[c] for c in campos), []).append(linha)
    return grupos


def melhor_por_instancia(execucoes: list[dict]) -> dict[str, dict]:
    melhores: dict[str, dict] = {}
    for linha in execucoes:
        if linha.get("viavel") != "Sim":
            continue
        objetivo = num(linha.get("objetivo"))
        if objetivo is None:
            continue
        atual = melhores.get(linha["instancia"])
        if atual is None or objetivo > num(atual["objetivo"], 10):
            melhores[linha["instancia"]] = linha
    return melhores


def media(valores: list[float]) -> float | None:
    return sum(valores) / len(valores) if valores else None


def formatar(valor, casas: int = 4, sufixo: str = "") -> str:
    if valor is None:
        return "—"
    return f"{valor:.{casas}f}{sufixo}".replace(".", ",")


def gerar_resumos(linhas: list[dict]) -> list[dict]:
    resumos: list[dict] = []
    for (cenario, dataset), execucoes in sorted(
        agrupar(linhas, ("cenario", "dataset")).items(),
        key=lambda item: (float(item[0][0].rstrip("s")), item[0][1]),
    ):
        viaveis = [l for l in execucoes if l.get("viavel") == "Sim"]
        melhores = melhor_por_instancia(execucoes)

        acuracias_melhores = [
            num(l["acuracia_pct"])
            for l in melhores.values()
            if num(l.get("acuracia_pct")) is not None
        ]
        acuracias_execucoes = [
            num(l["acuracia_pct"])
            for l in viaveis
            if num(l.get("acuracia_pct")) is not None
        ]
        tempos = [
            num(l["tempo_parede_s"])
            for l in execucoes
            if num(l.get("tempo_parede_s")) is not None
        ]
        otimas = sum(
            1
            for l in melhores.values()
            if (num(l.get("acuracia_pct")) or 0.0) >= 99.995
        )

        resumos.append(
            {
                "cenario": cenario,
                "dataset": dataset,
                "execucoes": len(execucoes),
                "viaveis": len(viaveis),
                "taxa_viabilidade_pct": round(
                    100.0 * len(viaveis) / len(execucoes), 2
                )
                if execucoes
                else 0.0,
                "instancias": len(melhores),
                "acuracia_media_pct": round(media(acuracias_melhores), 2)
                if acuracias_melhores
                else None,
                "acuracia_media_execucoes_pct": round(
                    media(acuracias_execucoes), 2
                )
                if acuracias_execucoes
                else None,
                "acuracia_maxima_pct": round(max(acuracias_execucoes), 2)
                if acuracias_execucoes
                else None,
                "instancias_100pct": otimas,
                "tempo_medio_s": round(media(tempos), 2) if tempos else None,
            }
        )
    return resumos


def gerar_relatorio(
    linhas: list[dict],
    resumos: list[dict],
    destino: Path,
    args,
    inicio: datetime,
    validador: str,
) -> None:
    agora = datetime.now().strftime("%d/%m/%Y %H:%M")
    total_execucoes = len(linhas)
    total_viaveis = sum(1 for l in linhas if l.get("viavel") == "Sim")
    total_erros = sum(1 for l in linhas if l.get("erro"))
    pasta_resultados = destino.parent
    try:
        pasta_exibida = pasta_resultados.relative_to(Path.cwd())
    except ValueError:
        pasta_exibida = pasta_resultados

    partes: list[str] = []
    partes.append("# Relatório de Experimentos — Wave Order Picking\n")
    partes.append(
        f"**Gerado em:** {agora}  \n"
        f"**Início da execução:** {inicio.strftime('%d/%m/%Y %H:%M:%S')}  \n"
        f"**Comando:** `python3 run_all_scenarios.py {' '.join(sys.argv[1:])}`  \n"
        f"**Validação:** {validador}  \n"
        f"**Referência de qualidade:** `best_solutions/best_objectives.csv`\n"
    )
    taxa_viaveis = (
        100.0 * total_viaveis / total_execucoes if total_execucoes else 0.0
    )
    partes.append("## 1. Resumo executivo\n")
    partes.append(
        f"- **Execuções registradas:** {total_execucoes}  \n"
        f"- **Execuções viáveis:** {total_viaveis} "
        f"({taxa_viaveis:.2f}%)\n"
        f"- **Execuções com erro:** {total_erros}  \n"
        f"- **Acurácia:** `100 × objetivo / referência oficial` "
        f"(100% = melhor solução conhecida da competição)\n"
    )

    partes.append("## 2. Resumo por cenário e dataset\n")
    partes.append(
        "| Cenário | Dataset | Execuções | Viáveis | Instâncias | "
        "Acurácia média (melhor por instância) | Acurácia média (por execução) | "
        "Melhor acurácia | Instâncias 100% | Tempo médio (s) |\n"
        "| :---: | :---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |"
    )
    for r in resumos:
        partes.append(
            f"| {r['cenario']} | {r['dataset'].upper()} | {r['execucoes']} | "
            f"{r['viaveis']} | {r['instancias']} | "
            f"{formatar(r['acuracia_media_pct'], 2, '%')} | "
            f"{formatar(r['acuracia_media_execucoes_pct'], 2, '%')} | "
            f"{formatar(r['acuracia_maxima_pct'], 2, '%')} | "
            f"{r['instancias_100pct']} | {formatar(r['tempo_medio_s'], 2)} |"
        )

    partes.append("\n## 3. Detalhamento por cenário e dataset\n")
    grupos = agrupar(linhas, ("cenario", "dataset"))
    for (cenario, dataset), execucoes in sorted(
        grupos.items(),
        key=lambda item: (float(item[0][0].rstrip("s")), item[0][1]),
    ):
        partes.append(f"### Cenário {cenario} — Dataset {dataset.upper()}\n")
        partes.append(
            "| Instância | Execuções | Viáveis | Melhor objetivo | Referência | "
            "Acurácia | Gap | Tempo médio (s) | Situação |\n"
            "| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | :---: |"
        )
        melhores = melhor_por_instancia(execucoes)
        nomes = sorted({l["instancia"] for l in execucoes})
        for nome in nomes:
            do_inst = [l for l in execucoes if l["instancia"] == nome]
            viaveis_inst = [l for l in do_inst if l.get("viavel") == "Sim"]
            melhor = melhores.get(nome)
            tempos = [
                num(l.get("tempo_parede_s"))
                for l in do_inst
                if num(l.get("tempo_parede_s")) is not None
            ]
            if melhor is None:
                partes.append(
                    f"| {nome} | {len(do_inst)} | {len(viaveis_inst)} | — | — | "
                    f"— | — | {formatar(media(tempos), 2)} | Sem solução viável |"
                )
                continue

            objetivo = num(melhor["objetivo"])
            referencia = num(melhor.get("referencia"))
            acuracia = num(melhor.get("acuracia_pct"))
            gap = num(melhor.get("gap_pct"))
            if referencia is None:
                situacao = "Sem referência"
            elif (acuracia or 0.0) >= 99.995:
                situacao = "100% da referência"
            elif (acuracia or 0.0) >= 99.0:
                situacao = ">= 99%"
            elif (acuracia or 0.0) >= 95.0:
                situacao = ">= 95%"
            else:
                situacao = "< 95%"
            partes.append(
                f"| {nome} | {len(do_inst)} | {len(viaveis_inst)} | "
                f"{formatar(objetivo)} | {formatar(referencia)} | "
                f"{formatar(acuracia, 2, '%')} | {formatar(gap, 2, '%')} | "
                f"{formatar(media(tempos), 2)} | {situacao} |"
            )
        partes.append("")

    erros = [l for l in linhas if l.get("erro")]
    partes.append("## 4. Falhas registradas\n")
    if erros:
        partes.append("| Cenário | Dataset | Instância | Rep. | Erro |\n| :---: | :---: | :--- | ---: | :--- |")
        for l in erros:
            erro = str(l["erro"]).replace("|", "/").replace("\n", " ")[:300]
            partes.append(
                f"| {l['cenario']} | {l['dataset'].upper()} | {l['instancia']} | "
                f"{l['repeticao']} | {erro} |"
            )
    else:
        partes.append("Nenhuma falha registrada.")
    partes.append("")

    partes.append("## 5. Notas metodológicas\n")
    partes.append(
        "- O solver é estocástico: repetições diferentes podem produzir objetivos "
        "diferentes para a mesma instância.\n"
        "- A acurácia compara o objetivo obtido com a melhor solução conhecida da "
        "competição; valores acima de 100% indicam solução melhor que a referência "
        "(quando aplicável).\n"
        f"- Os arquivos de solução e os logs de cada execução ficam em "
        f"`{pasta_exibida}/solucoes/` e `{pasta_exibida}/logs/`.\n"
    )

    destino.write_text("\n".join(partes) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Matriz de experimentos do Wave Order Picking com resultados em docs/."
    )
    parser.add_argument("--datasets", nargs="+", default=["a", "b", "x"])
    parser.add_argument(
        "--tempo",
        type=float,
        default=None,
        help=f"Orcamento unico por instancia, em segundos (1 a {MAX_TEMPO_S}).",
    )
    parser.add_argument(
        "--tempos",
        nargs="+",
        type=float,
        default=[10.0, 30.0, 50.0],
        help=(
            "Orcamentos por instancia, em segundos "
            f"(ex.: 10 30 50 {MAX_TEMPO_S}; maximo {MAX_TEMPO_S})."
        ),
    )
    parser.add_argument(
        "--matriz-completa",
        action="store_true",
        help=(
            "Executa a matriz completa com os orcamentos "
            f"{', '.join(f'{t:g}' for t in TEMPOS_MATRIZ_COMPLETA)} s. "
            "Equivale a --tempos 10 30 50 600; tem precedencia sobre --tempos "
            "e e ignorado quando --tempo e informado."
        ),
    )
    parser.add_argument("--repeticoes", type=int, default=1)
    parser.add_argument(
        "--limite-instancia",
        type=int,
        default=0,
        help="Executa apenas as N primeiras instancias de cada dataset.",
    )
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--saida", type=Path, default=Path("docs/resultados"))
    parser.add_argument("--jar", type=Path, default=JAR_PADRAO)
    parser.add_argument("--checker", type=Path, default=Path("checker.py"))
    parser.add_argument(
        "--referencia", type=Path, default=Path("best_solutions/best_objectives.csv")
    )
    parser.add_argument(
        "--margem-ms",
        type=int,
        default=None,
        help=(
            "Margem de seguranca em ms "
            "(padrao: 1000 para < 60 s e 10000 para >= 60 s, igual ao solver)."
        ),
    )
    parser.add_argument("--xmx", default=XMX_PADRAO)
    parser.add_argument("--sem-build", action="store_true")
    parser.add_argument(
        "--pular-testes",
        action="store_true",
        help="Compila com -DskipTests (por padrao roda 'mvn clean package' completo).",
    )
    parser.add_argument(
        "--retomar",
        action="store_true",
        help="Pula execucoes ja concluidas; execucoes com erro sao repetidas.",
    )
    parser.add_argument(
        "--somente-relatorio",
        action="store_true",
        help="Nao executa nada; apenas regenera resumo e relatorio do CSV.",
    )
    args = parser.parse_args()

    tempos = [args.tempo] if args.tempo is not None else list(args.tempos)
    if args.tempo is None and args.matriz_completa:
        tempos = list(TEMPOS_MATRIZ_COMPLETA)
    tempos = list(dict.fromkeys(tempos))
    invalidos = [t for t in tempos if t <= 0 or t > MAX_TEMPO_S]
    if invalidos:
        parser.error(
            f"tempo(s) invalido(s): {invalidos}. "
            f"Use valores entre 1 e {MAX_TEMPO_S} segundos."
        )
    if args.repeticoes < 1:
        parser.error("--repeticoes deve ser >= 1.")
    args.tempos = tempos

    root = args.root.resolve()
    saida = (root / args.saida).resolve()
    jar = (root / args.jar).resolve()
    checker_py = (root / args.checker).resolve()
    referencia_csv = (root / args.referencia).resolve()
    pasta_solucoes = saida / "solucoes"
    pasta_logs = saida / "logs"
    csv_execucoes = saida / "experimentos.csv"
    csv_resumo = saida / "resumo_por_cenario.csv"
    relatorio_md = saida / "relatorio_experimentos.md"

    saida.mkdir(parents=True, exist_ok=True)
    pasta_solucoes.mkdir(parents=True, exist_ok=True)
    pasta_logs.mkdir(parents=True, exist_ok=True)

    inicio = datetime.now()
    linhas = carregar_csv(csv_execucoes)
    referencias = carregar_referencias(referencia_csv)

    if args.somente_relatorio and linhas:
        datas = [
            datetime.fromisoformat(linha["data_hora"])
            for linha in linhas.values()
            if linha.get("data_hora")
        ]
        if datas:
            inicio = min(datas)

    classe_checker = carregar_checker_oficial(checker_py)
    if classe_checker is not None:
        nome_validador = "checker.py oficial"
        fabrica_validador = lambda entrada: ValidadorOficial(classe_checker, entrada)
    else:
        nome_validador = (
            "validador interno (equivalente ao checker.py; numpy indisponível)"
        )
        fabrica_validador = ValidadorInterno

    if not args.somente_relatorio:
        if not args.sem_build:
            compilar(root, args.pular_testes)
        if not jar.exists():
            raise RuntimeError(f"JAR nao encontrado: {jar}")

        tarefas: list[tuple[float, str, Path, int]] = []
        for tempo in args.tempos:
            for dataset in args.datasets:
                pasta_dataset = root / "datasets" / dataset
                entradas = sorted(pasta_dataset.glob("*.txt"))
                if args.limite_instancia > 0:
                    entradas = entradas[: args.limite_instancia]
                for entrada in entradas:
                    for repeticao in range(1, args.repeticoes + 1):
                        tarefas.append((tempo, dataset, entrada, repeticao))

        total = len(tarefas)
        print(
            f"Executando {total} execucoes "
            f"({len(args.datasets)} datasets x {len(args.tempos)} orcamentos "
            f"x {args.repeticoes} repeticoes)...",
            flush=True,
        )

        for indice, (tempo, dataset, entrada, repeticao) in enumerate(tarefas, 1):
            cenario = f"{tempo:g}s"
            instancia = entrada.name
            chave = (cenario, dataset, instancia, str(repeticao))

            existente = linhas.get(chave)
            if args.retomar and existente is not None and not existente.get("erro"):
                print(f"[{indice}/{total}] pulando {cenario} {dataset}/{instancia} r{repeticao}", flush=True)
                continue

            tempo_ms = int(round(tempo * 1000))
            margem_ms = (
                args.margem_ms
                if args.margem_ms is not None
                else (10_000 if tempo >= 60 else 1_000)
            )
            # Mesmo teto externo do run_challenge.py (605 s), independente
            # do orcamento interno: o solver encerra antes, e a folga evita
            # matar a JVM enquanto ela ainda esta persistindo a resposta.
            timeout_s = MAX_RUNNING_TIME_S

            saida_arquivo = (
                pasta_solucoes / cenario / dataset / f"{entrada.stem}__r{repeticao}.txt"
            )
            log_arquivo = (
                pasta_logs / cenario / dataset / f"{entrada.stem}__r{repeticao}.log"
            )
            saida_arquivo.parent.mkdir(parents=True, exist_ok=True)
            log_arquivo.parent.mkdir(parents=True, exist_ok=True)

            print(
                f"[{indice}/{total}] {cenario} {dataset}/{instancia} r{repeticao}...",
                end=" ",
                flush=True,
            )

            codigo, duracao, log = executar(
                root,
                jar,
                entrada,
                saida_arquivo,
                tempo_ms,
                margem_ms,
                args.xmx,
                timeout_s,
            )
            log_arquivo.write_text(log, encoding="utf-8")

            linha = {
                "data_hora": datetime.now().isoformat(timespec="seconds"),
                "cenario": cenario,
                "dataset": dataset,
                "instancia": instancia,
                "repeticao": repeticao,
                "tempo_limite_s": tempo,
                "tempo_parede_s": round(duracao, 3),
                "viavel": "",
                "objetivo": "",
                "referencia": "",
                "acuracia_pct": "",
                "gap_pct": "",
                "pedidos": "",
                "corredores": "",
                "unidades": "",
                "validacao": nome_validador,
                "codigo_retorno": codigo,
                "erro": "",
                "arquivo_solucao": str(saida_arquivo.relative_to(saida)),
                "arquivo_log": str(log_arquivo.relative_to(saida)),
            }

            if codigo == 124:
                linha["erro"] = f"timeout apos {timeout_s:g}s"
            elif codigo != 0:
                linha["erro"] = f"codigo de retorno {codigo}"
            elif not saida_arquivo.exists():
                linha["erro"] = "solver nao gerou arquivo de solucao"
            else:
                try:
                    validador = fabrica_validador(entrada)
                    resultado = validador.avaliar(saida_arquivo)
                    referencia = referencias.get((dataset.lower(), instancia))
                    objetivo = resultado["objetivo"]

                    linha["viavel"] = "Sim" if resultado["viavel"] else "Não"
                    linha["objetivo"] = round(objetivo, 6)
                    linha["pedidos"] = resultado["n_pedidos"]
                    linha["corredores"] = resultado["n_corredores"]
                    linha["unidades"] = resultado["total_unidades"]
                    if referencia is not None:
                        linha["referencia"] = referencia
                        linha["acuracia_pct"] = round(100.0 * objetivo / referencia, 4)
                        linha["gap_pct"] = round(
                            100.0 * (referencia - objetivo) / referencia, 4
                        )
                except Exception as exc:  # noqa: BLE001
                    linha["erro"] = f"falha na validacao: {exc}"

            linhas[chave] = linha
            salvar_csv(csv_execucoes, linhas)

            if linha["viavel"] == "Sim":
                acuracia = (
                    f" acc={linha['acuracia_pct']}%"
                    if linha["acuracia_pct"] != ""
                    else ""
                )
                print(
                    f"obj={float(linha['objetivo']):.4f}{acuracia} "
                    f"tempo={duracao:.2f}s",
                    flush=True,
                )
            else:
                print(f"SEM SOLUCAO ({linha['erro'] or linha['viavel']})", flush=True)

    # Resumos e relatorio finais (sempre gerados a partir do CSV)
    lista = list(linhas.values())
    resumos = gerar_resumos(lista)
    with open(csv_resumo, "w", encoding="utf-8", newline="") as arquivo:
        campos = [
            "cenario",
            "dataset",
            "execucoes",
            "viaveis",
            "taxa_viabilidade_pct",
            "instancias",
            "acuracia_media_pct",
            "acuracia_media_execucoes_pct",
            "acuracia_maxima_pct",
            "instancias_100pct",
            "tempo_medio_s",
        ]
        escritor = csv.DictWriter(arquivo, fieldnames=campos)
        escritor.writeheader()
        escritor.writerows(resumos)

    gerar_relatorio(lista, resumos, relatorio_md, args, inicio, nome_validador)

    if args.somente_relatorio:
        print(
            f"\nRelatorio regenerado em {saida}\n"
            f"- {csv_resumo}\n"
            f"- {relatorio_md}",
            flush=True,
        )
        return 0

    configuracao = {
        "gerado_em": datetime.now().isoformat(timespec="seconds"),
        "argumentos": {
            "datasets": args.datasets,
            "tempos_s": args.tempos,
            "matriz_completa": args.matriz_completa,
            "repeticoes": args.repeticoes,
            "limite_instancia": args.limite_instancia,
            "xmx": args.xmx,
            "margem_ms": args.margem_ms,
            "timeout_externo_s": MAX_RUNNING_TIME_S,
            "pular_testes": args.pular_testes,
        },
        "ambiente": {
            "plataforma": platform.platform(),
            "python": platform.python_version(),
            "java": subprocess.run(
                ["java", "-version"], capture_output=True, text=True
            ).stderr.splitlines()[0]
            if shutil.which("java")
            else "indisponivel",
            "nucleos": os.cpu_count(),
        },
        "validacao": nome_validador,
        "total_execucoes": len(lista),
        "execucoes_viaveis": sum(1 for l in lista if l.get("viavel") == "Sim"),
    }
    (saida / "configuracao.json").write_text(
        json.dumps(configuracao, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )

    print(
        f"\nResultados salvos em {saida}\n"
        f"- {csv_execucoes}\n"
        f"- {csv_resumo}\n"
        f"- {relatorio_md}\n"
        f"- {pasta_solucoes}\n"
        f"- {pasta_logs}",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("\nInterrompido pelo usuario.", file=sys.stderr)
        sys.exit(130)
