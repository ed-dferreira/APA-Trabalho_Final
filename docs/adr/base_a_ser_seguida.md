# ADR 001: Arquitetura Algorítmica Base para o Wave Order Picking Problem

**Status:** Aprovado e Implementado  
**Data:** 28 de novembro de 2026  
**Contexto:** Trabalho Final de Análise e Projeto de Algoritmos (APA) / Desafio SBPO 2025  

---

## 1. Contexto e Motivação

O **Wave Order Picking Problem (WOPP)** consiste em selecionar um subconjunto de pedidos de um *backlog* e um subconjunto de corredores de um armazém de modo a compor uma onda (*wave*) de separação. A função objetivo busca maximizar a produtividade da coleta, dada pela razão fracionária:

$$\max f(S) = \frac{\sum_{j \in O(S)} u_j}{|A(S)|}$$

onde:
- $O(S)$ é o conjunto de pedidos selecionados na solução $S$;
- $u_j$ é o total de unidades solicitadas pelo pedido $j$;
- $A(S)$ é o conjunto de corredores visitados na solução $S$.

A solução deve satisfazer estritamente duas restrições:
1. **Limites de Capacidade da Onda:** $\text{LB} \le \sum_{j \in O(S)} u_j \le \text{UB}$;
2. **Atendimento Integral de Estoque:** Para cada item $i$, a demanda total dos pedidos selecionados não pode exceder a oferta combinada dos corredores visitados:
   $$\sum_{j \in O(S)} d_{j, i} \le \sum_{a \in A(S)} s_{a, i}, \quad \forall i \in I$$

O desafio impõe um limite estrito de tempo de execução de **600 segundos** por instância e exige soluções 100% viáveis validadas pelo `checker.py`. Dado que o WOPP combina características de Problemas de Cobertura de Conjuntos (*Set Covering*) com Mochila Fracionária (*Knapsack*) e seleção de subconjuntos, trata-se de um problema NP-difícil com forte interdependência não-linear entre os pedidos e os corredores.

---

## 2. Decisões Arquiteturais

Para atingir convergência rápida e alta qualidade de solução, adotou-se uma arquitetura baseada em meta-heurísticas híbridas, estruturada nas seguintes decisões:

### 2.1 Abordagem Orientada a Corredores (*Aisle-Centric* — AC) com Cobertura Dinâmica
- **Decisão:** A construção e o reparo da solução operam prioritariamente com foco no impacto que cada pedido exerce sobre a abertura ou fechamento de corredores, em vez de avaliar pedidos isoladamente.
- **Implementação (`CoberturaDeCorredores.java`):**
  - **Inclusão Sob Demanda:** Diante de déficits de itens, selecionam-se os corredores que maximizam o estoque útil dos itens deficitários.
  - **Eliminação de Redundâncias:** Remoção sistemática de corredores cujos estoques não são mais estritamente necessários para viabilizar os pedidos correntes.
  - **Poda Atômica de Corredores Ineficientes (`podarCorredoresIneficientes`):** Operador de ordem superior que remove simultaneamente um corredor e todos os pedidos dependentes dele sempre que essa poda elevar estritamente a produtividade $f(S) > f(S_{\text{atual}})$, mantendo a viabilidade ($\ge \text{LB}$). Esse operador evita que a busca fique presa em mínimos locais causados pelo denominador discreto da função objetivo.

### 2.2 Construtor R-GRASP (GRASP Reativo) com Aquecimento Determinístico
- **Decisão:** Utilizar uma heurística construtiva randomizada e reativa capaz de balancear exploração (*exploration*) e intensificação (*exploitation*).
- **Implementação (`ConstrutorRGRASP.java`):**
  - **Estratégias Construtivas Diferenciadas:** Três heurísticas de pontuação de pedidos:
    1. *Razão Benefício/Custo:* Razão entre unidades do pedido e incremento esperado de corredores;
    2. *Densidade de Estoque:* Priorização de pedidos cujos itens já possuem alta oferta nos corredores abertos;
    3. *Cobertura Compacta:* Foco em pedidos pequenos com alta sobreposição de itens.
  - **Mecanismo Reativo:** Um vetor de probabilidades $\alpha$ que atualiza a frequência de seleção de cada estratégia com base na qualidade média das soluções geradas nos últimos blocos de iterações.
  - **Thread Mestra Determinística:** A Thread 0 executa inicialmente uma passada determinística de cada estratégia antes de entrar no modo estocástico, garantindo um baseline imediato de alta qualidade.

### 2.3 Busca Local com Vizinhanças Múltiplas e Saturação
- **Decisão:** Combinar operadores clássicos de vizinhança de pedidos com operadores compostos e heurísticas gulosas de preenchimento.
- **Implementação (`BuscaLocal.java`):**
  - **Vizinhanças Avaliadas:**
    - Adição de pedido (aproveitando estoque ocioso dos corredores já visitados);
    - Remoção de pedido (para viabilizar o fechamento posterior de corredores);
    - Troca 1-a-1 (*Swap*);
    - Troca 2-por-1 (substituição de dois pedidos menores por um de maior valor, ou vice-versa).
  - **Saturação de Corredores Abertos (`saturarCorredoresAbertos`):** Inserção gulosa de pedidos do *backlog* que não demandam nenhum corredor adicional, elevando o numerador da função objetivo sem custo adicional no denominador.

### 2.4 Meta-heurística Híbrida: LAHC, Busca Tabu e Perturbação ILS
- **Decisão:** Integrar múltiplos mecanismos complementares de escape de ótimos locais.
- **Implementação:**
  - **Late Acceptance Hill Climbing (LAHC):** Mantém uma fila circular de tamanho $L$ com os últimos objetivos aceitos. Um movimento de piora moderada é aceito se for superior ao objetivo registrado $L$ iterações atrás, permitindo transpor vales de produtividade sem a complexidade de calibração de temperatura do *Simulated Annealing*.
  - **Lista Tabu:** Registro dos últimos pedidos removidos e inseridos para evitar ciclos curtos entre configurações semelhantes, com critério de aspiração estrito para soluções que superem a melhor global.
  - **Iterated Local Search (ILS) com Penalidade por Frequência:** Ao atingir estagnação, aplica-se uma perturbação com fechamento forçado de corredores sobre-explorados e penalização de frequência, forçando o algoritmo a diversificar a busca em outras regiões do armazém.

### 2.5 Paralelismo Multi-Thread e Controle Estrito de Recursos
- **Decisão:** Explorar o paralelismo da máquina host dividindo o orçamento de tempo entre múltiplas threads concorrentes.
- **Implementação (`SolucionadorDeWave.java`):**
  - **Trabalhadores Independentes:** Cada thread opera com um gerador pseudo-aleatório próprio e independente (`SplittableRandom`), evitando contenção de sincronização na fase construtiva e de busca local.
  - **Compartilhamento Thread-Safe:** A melhor solução global é atualizada de forma atômica e segura via métodos sincronizados com verificação de viabilidade prévia.
  - **Controle Rigoroso de Tempo:** O relógio da JVM monitora o tempo decorrido a cada ciclo com margem de segurança configurável (`-Dmargem.seguranca.ms`), prevenindo desclassificação por estouro de tempo.

---

## 3. Consequências e Trade-offs

### 3.1 Vantagens
1. **Velocidade de Convergência Notável:** O algoritmo atinge mais de **98.5% da qualidade teórica máxima** (recordes conhecidos da SBPO obtidos em 600 segundos) em apenas **10 a 50 segundos** de execução.
2. **Robustez Estrutural:** 100% das soluções geradas através de todos os conjuntos de dados (A, B e X) atendem rigorosamente às restrições de picking e limites de capacidade de onda, sem nenhuma falha de validação no `checker.py`.
3. **Escalabilidade Comprovada:** O pré-processamento esparso e as estruturas indexadas de demanda mantêm o consumo de memória estável mesmo em instâncias com mais de 68.000 pedidos e 54.000 itens (Dataset X).
4. **Isolamento de Componentes:** Cada classe do pacote `core` possui responsabilidade única bem definida, facilitando a testabilidade unitária e manutenibilidade.

### 3.2 Limitações Conhecidas e Mitigações
1. **Barreira de Bacia de Atração em Funções Fracionárias:**
   - *Limitação:* Transições entre ondas pequenas (ex.: 20 corredores) e ondas quase cheias (ex.: 33 corredores) exigem abrir múltiplos corredores concomitantemente. Movimentos individuais de subida podem rejeitar a abertura do primeiro corredor porque a produtividade cai momentaneamente.
   - *Mitigação:* O operador de poda atômica (`podarCorredoresIneficientes`), o aquecimento da Thread Mestra e os *kicks* de ILS atuam diretamente para romper essas bacias de atração.
2. **Trocas de Maior Ordem (1-para-2):**
   - *Limitação:* Casos onde 1 pedido precisa ser substituído por 2 pedidos menores simultaneamente para desocupar um item de estoque específico (como observado na `instance_0006.txt` do Dataset X) requerem operadores combinatórios mais complexos.
   - *Mitigação:* O LAHC atenua parte dessas barreiras permitindo pequenos vales temporários de aceitação.

---

## 4. Referências e Conformidade

- Desafio SBPO 2025 / Mercado Libre: *Wave Order Picking Problem*.
- Validador Oficial de Soluções: `checker.py`.
- Documentação de Contrato do Problema: [docs/contrato_problema.md](../contrato_problema.md).
- Relatório Experimental de Resultados: [docs/relatorio_resultados.md](../relatorio_resultados.md).
