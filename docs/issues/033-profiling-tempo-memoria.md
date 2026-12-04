# Issue #033 — Profiling de tempo e memória

## Objetivo
Identificar onde o tempo de execução é gasto pelas fases do algoritmo e verificar se há qualquer risco de esgotamento de memória (`OutOfMemoryError`) no ambiente do desafio (limite de 16 GB e 600 segundos).

## Metodologia de Profiling
Foram instrumentadas as fases do solver e executadas as duas maiores instâncias do desafio pertencentes ao dataset X (`instance_0014.txt` e `instance_0012.txt`) com a JVM configurada com `-Xmx16g`.

O tempo foi medido em alta resolução (`System.nanoTime()`) para cada etapa:
1. Leitura do arquivo de entrada
2. Criação da estrutura de dados da instância (`Instancia.criar`)
3. Construção R-GRASP (avaliação de candidatos, RCL e cobertura inicial de corredores)
4. Busca Local (exploração incremental das vizinhanças de adição, remoção e troca)
5. Conversão final para o formato do framework (`ChallengeSolution`)

O pico e a utilização de memória foram inspecionados via `ManagementFactory.getMemoryMXBean()` (Heap usada, alocada e limite máximo).

---

## Resultados do Profiling

### 1. Maior Instância: `datasets/x/instance_0014.txt`
- **Dimensões:** 68.064 itens, 54.106 pedidos, 483 corredores
- **Configuração JVM:** `-Xmx16g`

| Fase | Tempo Medido (ms) | Proporção (%) |
| :--- | ---: | ---: |
| 1. Leitura do arquivo | 658,26 ms | 0,12% |
| 2. Criação da Instância | 99,00 ms | 0,02% |
| 3. Construção R-GRASP | 525.967,88 ms | **95,12%** |
| 4. Busca Local (vizinhança) | 26.180,37 ms | 4,73% |
| 5. Conversão final | 55,04 ms | 0,01% |
| **Tempo Total** | **552.960,56 ms** | **100,00%** |

- **Consumo de Memória:**
  - Heap Usada: **33,07 MB**
  - Heap Alocada pela JVM: **192,00 MB**
  - Limite Máximo da JVM (-Xmx): 16.384,00 MB (16 GB)
  - Margem livre de memória: **> 98,8%**

---

### 2. Segunda Maior Instância: `datasets/x/instance_0012.txt`
- **Dimensões:** 52.322 itens, 43.088 pedidos, 483 corredores
- **Configuração JVM:** `-Xmx16g`

| Fase | Tempo Medido (ms) | Proporção (%) |
| :--- | ---: | ---: |
| 1. Leitura do arquivo | 447,66 ms | 0,28% |
| 2. Criação da Instância | 85,92 ms | 0,05% |
| 3. Construção R-GRASP | 149.162,54 ms | **94,68%** |
| 4. Busca Local (vizinhança) | 7.810,37 ms | 4,96% |
| 5. Conversão final | 40,44 ms | 0,03% |
| **Tempo Total** | **157.546,93 ms** | **100,00%** |

- **Consumo de Memória:**
  - Heap Usada: **27,46 MB**
  - Heap Alocada pela JVM: **112,00 MB**
  - Limite Máximo da JVM (-Xmx): 16.384,00 MB (16 GB)
  - Margem livre de memória: **> 99,3%**

---

## Identificação do Principal Gargalo

- **Gargalo Crítico:** A **Construção R-GRASP** responde por **94,7% a 95,1%** do tempo total de processamento nas instâncias de grande porte.
  - **Causa raiz:** O método `montarListaRestrita` avalia iterativamente dezenas de milhares de pedidos candidatos contra os limites restantes, gerando e ordenando listas de milhares de elementos (`TAMANHO_RCL = 0.25` resulta em até ~13.500 candidatos por iteração construtiva).
- **Eficiência de Memória:** A memória não representa risco algum. Graças à representação compacta esparsa com arrays primitivos em `Instancia` e `Solucao`, o consumo permaneceu inferior a 35 MB em todas as execuções, deixando mais de 15,8 GB de folga em relação ao limite estipulado de 16 GB.

---

## Recomendações Objetivas para a Calibração (Issue #034)

1. **Ajuste de `TAMANHO_RCL`:** Reduzir a fração de candidatos na RCL (ou limitar a um valor de topo mais seletivo entre 10% e 20%) para diminuir a variância de soluções ruins na fase construtiva e acelerar a formação da onda inicial.
2. **Calibração de `TENURE_TABU`:** Testar valores entre 7 e 15 iterações para evitar ciclos de re-inserção de pedidos subótimos sem restringir excessivamente a mobilidade da busca local.
3. **Calibração de `HISTORICO_LAHC`:** Ajustar o tamanho do histórico para valores entre 100 e 300, permitindo aceitação transitória de soluções ligeiramente piores para escapar de ótimos locais identificados na issue #032.
4. **Calibração de `ITERACOES_SEM_MELHORA`:** Equilibrar o critério de parada da busca local em torno de 1.000 iterações para garantir exploração suficiente sem desperdiçar tempo quando estagnado.
