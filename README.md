# Trabalho Final de Análise e Projeto de Algoritmos (APA)

## Otimização de Wave Order Picking — Desafio SBPO 2025 / Mercado Libre

Este repositório contém a implementação da solução para o problema de **Wave Order Picking**, desenvolvido como trabalho final da disciplina de **Análise e Projeto de Algoritmos (APA)**.

O problema é baseado no Primeiro Desafio de Otimização promovido pelo Mercado Libre em conjunto com o LVII Simpósio Brasileiro de Pesquisa Operacional (SBPO 2025).

---

## Integrantes da Equipe

- Eduardo Ferreira
- Izabel Boaventura
- Luan Martins
- Mariana Chuquel
- Tauani Sauceda

---

## Descrição do Problema

No gerenciamento de armazéns de comércio eletrônico, o processo de separação de pedidos por ondas (*wave order picking*) consiste em agrupar pedidos para coleta simultânea, minimizando os recursos e corredores necessários para atender a demanda.

Dado um backlog de pedidos com itens específicos e um armazém com corredores contendo estoques determinados, o objetivo é selecionar:

1. Um subconjunto de pedidos (a *wave*);
2. Um subconjunto de corredores que contenha estoque suficiente para satisfazer as demandas de todos os pedidos selecionados.

### Função Objetivo

Maximizar a produtividade da coleta, definida pela razão entre a quantidade total de unidades dos pedidos selecionados e a quantidade de corredores visitados:

$$\text{Objetivo} = \frac{\text{Total de unidades dos pedidos selecionados}}{\text{Quantidade de corredores visitados}}$$

### Restrições

- **Capacidade da onda:** O total de unidades coletadas deve respeitar os limites inferior e superior:
  $$\text{LB} \le \text{Total de Unidades} \le \text{UB}$$
- **Atendimento de demanda:** Para cada item $i$, a soma das quantidades solicitadas pelos pedidos da onda não pode ultrapassar o total disponível nos corredores selecionados.

---

## Abordagem Algorítmica

A solução foi estruturada no pacote `org.sbpo2025.challenge.core` seguindo uma arquitetura modular orientada a desempenho e legibilidade:

1. **Pré-processamento Esparso (`Instancia.java`):**
   - Mapeamento bidirecional otimizado entre pedidos, itens e corredores.
   - Cálculo prévio de demandas totais e oferta útil por corredor.

2. **Construção Aisle-Centric com R-GRASP Reativo (`ConstrutorRGRASP.java`):**
   - Construção gulosa randomizada baseada em Lista Restrita de Candidatos (RCL), com avaliação em janela rotativa (até `3_000` candidatos por passo) para viabilizar instâncias com dezenas de milhares de pedidos.
   - Pontuação dinâmica dos pedidos combinando ganho de unidades com a necessidade de inserção de novos corredores; em instâncias grandes ($\ge 5\,000$ pedidos), satura previamente pedidos já cobertos pelos corredores abertos.
   - Adaptação reativa de pesos com base no histórico recente de qualidade das soluções geradas.

3. **Cobertura Dinâmica e Poda de Corredores (`CoberturaDeCorredores.java` e `Solucao.java`):**
   - Verificação incremental de déficit total e viabilidade em $O(1)$ (`deficitTotal` em `Solucao.java`).
   - Cobertura incremental sob demanda: inclusão dos corredores com maior estoque útil para sanar déficits de itens (somando o potencial residual sobre o backlog restante em instâncias grandes).
   - Remoção de corredores redundantes após ajustes na wave.
   - **Poda Atômica de Corredores Ineficientes (`podarCorredoresIneficientes`):** Operador de ordem superior que elimina conjuntamente um corredor e os pedidos dependentes dele sempre que a remoção elevar estritamente a produtividade ($U / |A|$) mantendo a viabilidade.

4. **Busca Local com Busca Tabu e LAHC (`BuscaLocal.java`):**
   - Exploração de vizinhança orientada aos pedidos (adição, remoção, troca 1-a-1 e troca 2-por-1) com avaliação incremental de custos.
   - Saturação de pedidos em corredores já abertos e podas atômicas pré/pós busca.
   - Lista Tabu para evitar retorno a configurações recém-desfeitas (com critério de aspiração por melhoria global).
   - *Late Acceptance Hill Climbing* (LAHC) com fila circular de aceitação para escape de ótimos locais.
   - Mecanismos de perturbação e *kick* (ILS) com penalização de frequência e fechamento forçado de corredores.

5. **Paralelismo Multi-Thread e Controle de Tempo (`SolucionadorDeWave.java`):**
   - **Thread Mestra com Aquecimento Determinístico:** Em instâncias pequenas e médias ($< 5\,000$ pedidos), a Thread 0 executa inicialmente todas as estratégias construtivas sem aleatoriedade, garantindo um baseline imediato antes das buscas estocásticas.
   - Exploração simultânea por múltiplos workers independentes (threads *daemon*) com geradores próprios (`SplittableRandom`).
   - Controle real de prazo (`deadlineMs`) com fatia de tempo adaptativa para a construção R-GRASP e margem de segurança para persistência da resposta.
   - Compartilhamento thread-safe da melhor solução global encontrada.

---

## Estrutura do Repositório

```text
.
|-- pom.xml                    # Configuracao do Maven (Java 17, shade, JUnit 5)
|-- mvnw, mvnw.cmd             # Maven Wrapper
|-- checker.py                 # Validador oficial de viabilidade e funcao objetivo
|-- run_challenge.py           # Script oficial para execucao em lote e benchmarks
|-- run_all_scenarios.py       # Automacao da matriz de experimentos e relatorios
|-- requirements.txt           # Dependencias Python (numpy)
|-- datasets/                  # Instancias de teste fornecidas pelo desafio
|   |-- a/                     # Dataset A (20 instancias)
|   |-- b/                     # Dataset B (15 instancias)
|   `-- x/                     # Dataset X (15 instancias)
|-- best_solutions/            # Melhores solucoes conhecidas da competicao SBPO
|   `-- best_objectives.csv    # Valores de referencia para comparacao de gap
|-- docs/                      # Documentacao tecnica do projeto
|   |-- resultados/            # Matriz consolidada de experimentos (10s, 30s, 50s e 600s)
|   |   |-- relatorio_experimentos.md # Relatorio completo por cenario e instancia
|   |   |-- resumo_por_cenario.csv    # Metricas agregadas por cenario e dataset
|   |   |-- experimentos.csv          # Registro detalhado de todas as execucoes
|   |   `-- configuracao.json         # Parametros e ambiente da rodada
|   |-- relatorio_resultados.md # Relatorio anterior dos melhores objetivos (10s a 50s)
|   |-- contrato_problema.md   # Especificacao formal do problema e restricoes
|   |-- ambiente_build.md      # Registro do ambiente de execucao e compilacao
|   |-- referencia_desempenho.md # Analise dos datasets e objetivos de referencia
|   |-- adr/                   # Decisoes Arquiteturais (Architecture Decision Records)
|   `-- issues/                # Registro das etapas e testes realizados
`-- src/
    |-- main/java/org/sbpo2025/challenge/
    |   |-- Challenge.java     # Ponto de entrada CLI oficial (leitura e gravacao de arquivos)
    |   |-- ChallengeSolver.java # Interface de chamada do solucionador
    |   |-- ChallengeSolution.java # Estrutura de dados de saida da solucao
    |   `-- core/              # Nucleo algoritmico desenvolvido pela equipe
    `-- test/java/org/sbpo2025/challenge/core/ # Testes unitarios automatizados
```

---

## Pré-requisitos

- **Java JDK 17** ou superior instalado e configurado no `PATH` (ou `JAVA_HOME`).
- **Maven 3.8+** (opcional, o wrapper `./mvnw` incluso já resolve as dependências automaticamente).
- **Python 3.8+** com `numpy` instalado (necessário para rodar o validador `checker.py`).

Instalação das dependências Python:
```bash
pip install -r requirements.txt
```

---

## Compilação e Execução

### 1. Compilação do Projeto

Para compilar e gerar o pacote JAR executável (fat JAR):
```bash
./mvnw clean package
```
O artefato compilado estará disponível em `target/ChallengeSBPO2025-1.0.jar`.

### 2. Execução dos Testes Unitários

Para rodar a suíte completa de testes unitários:
```bash
./mvnw test
```

### 3. Executando uma Instância Individualmente

Para executar a solução para uma instância específica (tempo padrão de 600 segundos):
```bash
java -jar target/ChallengeSBPO2025-1.0.jar datasets/a/instance_0001.txt saida.txt
```

Para executar testes rápidos com orçamentos de tempo reduzidos (ex.: 30 segundos com 1 segundo de margem de segurança):
```bash
java -Dtempo.limite.ms=31000 -Dmargem.seguranca.ms=1000 -jar target/ChallengeSBPO2025-1.0.jar datasets/a/instance_0001.txt saida.txt
```

### 4. Validando a Solução com o Checker Oficial

Após gerar o arquivo de saída, verifique se a solução é viável e veja o valor da função objetivo obtido:
```bash
python3 checker.py datasets/a/instance_0001.txt saida.txt
```
Saída esperada:
```text
Is solution feasible: True
Objective function value: 15.0
```

### 5. Execução em Lote (Benchmark de Datasets)

Para executar o benchmark oficial em um conjunto de instâncias:
```bash
python3 run_challenge.py . datasets/a output/a
```

### 6. Experimentos com Coleta de Métricas (`run_all_scenarios.py`)

O script `run_all_scenarios.py` automatiza a matriz de experimentos
(dataset × orçamento de tempo × repetições), mede o tempo de parede, valida
cada solução (usa o `checker.py` oficial quando `numpy` está disponível e um
validador interno equivalente caso contrário) e compara o objetivo com
`best_solutions/best_objectives.csv`.

```bash
# Validação rápida (2 instâncias do dataset A, 10 s)
python3 run_all_scenarios.py --datasets a --tempos 10 --limite-instancia 2

# Matriz completa em todos os datasets (10 s, 30 s, 50 s e 600 s), retomando execuções
python3 run_all_scenarios.py --matriz-completa --retomar

# Matriz reduzida em todos os datasets (10 s, 30 s e 50 s), 3 repetições
python3 run_all_scenarios.py --tempos 10 30 50 --repeticoes 3

# Cenário oficial de 600 s (máximo permitido), retomando execuções já registradas
python3 run_all_scenarios.py --tempo 600 --repeticoes 1 --retomar

# Apenas regenerar o relatório a partir do CSV
python3 run_all_scenarios.py --somente-relatorio
```

Os artefatos são gravados em `docs/resultados/`:

- `experimentos.csv` — uma linha por execução (objetivo, referência, acurácia, gap, tempo, viabilidade);
- `resumo_por_cenario.csv` — agregados por cenário e dataset;
- `relatorio_experimentos.md` — relatório em Markdown com detalhamento por instância;
- `configuracao.json` — parâmetros e ambiente usados na rodada;
- `solucoes/` e `logs/` — arquivos de solução e logs de cada execução (gerados localmente durante a execução).

> **Acurácia** = `100 × objetivo / referência oficial`. Repetições são
> recomendadas porque o solver é estocástico.
>
> O orçamento máximo é **600 s** e cada execução é envolvida por
> `timeout 605s`, como no `run_challenge.py`. Por padrão a compilação roda
> `mvn clean package` com os testes; use `--pular-testes` para omiti-los.

---

## Documentação Complementar

- [Relatório Completo de Experimentos (10s a 600s)](docs/resultados/relatorio_experimentos.md): Matriz completa de experimentos nos Datasets A, B e X (200 execuções validadas com o `checker.py` oficial, incluindo o orçamento oficial de 600s).
- [Relatório Consolidado de Resultados (10s a 50s)](docs/relatorio_resultados.md): Avaliação empírica anterior dos melhores objetivos obtidos nos Datasets A, B e X sob orçamentos de tempo reduzidos.
- [Contrato do Problema](docs/contrato_problema.md): Definição de entradas, saídas, função objetivo e restrições detalhadas.
- [Ambiente de Build e Execução](docs/ambiente_build.md): Especificações das versões de ferramentas, hardware e comandos validados.
- [Referência de Desempenho](docs/referencia_desempenho.md): Análise dos datasets A, B e X com os melhores valores conhecidos.
- [Decisões Arquiteturais (ADR)](docs/adr/base_a_ser_seguida.md): Justificativas para escolha das estruturas de dados e métodos de busca.
- [Histórico de Tarefas](docs/issues/): Relatórios de profiling, calibração de parâmetros e validação de limites de tempo e memória.

---

## Referências

- [Desafio Mercado Livre de Otimização (SBPO 2025)](https://medium.com/mercadolibre-tech/desafio-mercado-livre-de-otimiza%C3%A7%C3%A3o-3a4009607ee3)
- [Repositório Original do Desafio](https://github.com/mercadolibre/challenge-sbpo-2025)
