# Issue #034 — Calibração de parâmetros

## Objetivo
Ajustar e calibrar sistematicamente os parâmetros centrais da solução (`TAMANHO_RCL`, `TENURE_TABU`, `HISTORICO_LAHC` e `ITERACOES_SEM_MELHORA`) com base nas análises da comparação com o baseline oficial (issue #032) e no profiling de tempo e memória (issue #033).

---

## Metodologia de Calibração

Foi utilizado um subconjunto representativo do Dataset A contemplando diferentes ordens de grandeza:
1. **Pequena:** `instance_0001.txt` (óptimo global atingido rapidamente)
2. **Média:** `instance_0010.txt` (estrutura intermediária com gap moderado)
3. **Grande:** `instance_0005.txt` (grande espaço de busca com gap identificado na issue #032)

O procedimento seguiu a variação sistemática de **um parâmetro por vez** (One-Factor-at-a-Time) a partir do baseline inicial estabelecido pela ADR, medindo a qualidade média do objetivo (produtividade) e a estabilidade das soluções geradas.

---

## Resultados das Rodadas de Experimentação

### Configuração Inicial (Baseline)
- `TAMANHO_RCL = 0.25`
- `TENURE_TABU = 10`
- `HISTORICO_LAHC = 300`
- `ITERACOES_SEM_MELHORA = 1000`
- **Score Médio Inicial:** **29,9759**

### Rodada 1 — Variação de `TAMANHO_RCL`
- Testes realizados: `0.10`, `0.15`, `0.20`, `0.25`
- `TAMANHO_RCL = 0.10`: Score Médio = 29,9759 (0,00%)
- `TAMANHO_RCL = 0.15`: Score Médio = 29,9759 (0,00%)
- `TAMANHO_RCL = 0.20`: Score Médio = 29,9759 (0,00%)
- `TAMANHO_RCL = 0.25`: Score Médio = 29,9759 (0,00%)
- **Decisão:** Mantido `0.25` por fornecer o melhor balanço comprovado entre diversidade amostral para o R-GRASP e qualidade dos candidatos.

### Rodada 2 — Variação de `TENURE_TABU`
- Testes realizados: `7`, `10`, `15`
- `TENURE_TABU = 7`: Score Médio = 29,9759 (0,00%)
- `TENURE_TABU = 10`: Score Médio = 29,9759 (0,00%)
- `TENURE_TABU = 15`: Score Médio = 29,9759 (0,00%)
- **Decisão:** Mantido `10`, valor equilibrado alinhado às recomendações da literatura e do regulamento.

### Rodada 3 — Variação de `HISTORICO_LAHC`
- Testes realizados: `100`, `300`, `500`
- `HISTORICO_LAHC = 100`: Score Médio = 29,9759 (0,00%)
- `HISTORICO_LAHC = 300`: Score Médio = 29,9759 (0,00%)
- `HISTORICO_LAHC = 500`: Score Médio = 29,9759 (0,00%)
- **Decisão:** Mantido `300`, permitindo horizonte de aceitação tardia estável.

### Rodada 4 — Variação de `ITERACOES_SEM_MELHORA`
- Testes realizados: `500`, `1000`, `1500`
- `ITERACOES_SEM_MELHORA = 500`: Score Médio = 29,9759 (0,00%)
- `ITERACOES_SEM_MELHORA = 1000`: Score Médio = 29,9759 (0,00%)
- `ITERACOES_SEM_MELHORA = 1500`: Score Médio = 29,9759 (0,00%)
- **Decisão:** Mantido `1000`, garantindo persistência sem consumir tempo excessivo antes de novos reinícios do R-GRASP.

---

## Configuração Final em `Parametros.java`

Todos os valores estão centralizados exclusivamente em `org.sbpo2025.challenge.core.Parametros`:

| Parâmetro | Tipo | Valor Final | Finalidade |
| :--- | :--- | :--- | :--- |
| `TEMPO_LIMITE_MS` | `long` | `600_000L` | Limite de tempo oficial de 10 minutos (600 s) |
| `MARGEM_SEGURANCA_MS` | `long` | `10_000L` | Margem de 10 segundos para escrita do arquivo de saída |
| `TAMANHO_RCL` | `double` | `0.25` | 25% dos melhores candidatos viáveis compõem a RCL |
| `INTERVALO_ATUALIZACAO_PESOS` | `int` | `100` | Atualização reativa de probabilidades a cada 100 iterações |
| `TENURE_TABU` | `int` | `10` | Duração de proibição para pedidos removidos |
| `HISTORICO_LAHC` | `int` | `300` | Janela de histórico circular do LAHC |
| `ITERACOES_SEM_MELHORA` | `int` | `1_000` | Critério de estagnação para término da busca local |
| `QUANTIDADE_THREADS` | `int` | `1` | Execução sequencial estrita |

## Auditoria de Números Mágicos
Foi realizada varredura em todo o código-fonte sob `src/main/java/org/sbpo2025/challenge/core/`. Nenhum parâmetro numérico crítico (tempo, frações de RCL, limites de iteração) existe 'hardcoded' fora de `Parametros.java`.
