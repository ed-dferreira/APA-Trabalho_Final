# AGENTS.md — Desafio SBPO 2025 / Mercado Livre

Instruções permanentes para agentes de IA que trabalharem neste repositório.
Leia este arquivo por inteiro antes de propor ou escrever qualquer código.

---

## 1. Idioma, comunicação e legibilidade

Estas regras valem **sempre**, sem exceção:

- **Responda sempre em português** (pt-BR), inclusive em planos, análises,
  explicações de erros e resumos finais.
- **Escreva o código em português**: nomes de classes, métodos, variáveis,
  constantes, comentários, Javadoc, mensagens de log e mensagens de exceção.
  - Exceção: mantenha os nomes já existentes do framework
    (`Challenge`, `ChallengeSolver`, `ChallengeSolution`, `orders`, `aisles`)
    e termos técnicos consagrados (`GRASP`, `R-GRASP`, `LAHC`, `tabu`, `RCL`).
- **Legibilidade é requisito de aceitação**, não preferência. Todo código deve
  poder ser entendido por outra pessoa sem explicação oral.
- Prefira clareza a esperteza. Se um trecho precisa de muitos comentários para
  ser entendido, simplifique o trecho em vez de comentá-lo mais.
- Comentários explicam **por que**, não **o que**. O código já diz o que faz.
- Preserve o estilo e a estrutura do código ao redor.

---

## 2. Escopo de modificação — REGRA INVIOLÁVEL

> **Esta regra nunca deve ser quebrada.**
> De todo o código disponível no repositório, os **únicos** arquivos que o
> agente pode modificar são os que estão em `core/` e o `ChallengeSolution.java`.

### 2.1 Permitido modificar

- `src/main/java/org/sbpo2025/challenge/core/**` (inclusive criar novos
  arquivos e subpacotes dentro de `core/`)
- `src/main/java/org/sbpo2025/challenge/ChallengeSolution.java`

### 2.2 Proibido modificar

Todo o restante do repositório, incluindo, mas não se limitando a:

- `src/main/java/org/sbpo2025/challenge/Challenge.java`
- `src/main/java/org/sbpo2025/challenge/ChallengeSolver.java`
- `pom.xml`
- `checker.py` e `run_challenge.py`
- `datasets/`, `best_solutions/`, `results/`
- `README.md`, `docs/`, `opencode/AGENTS.md`

Também é proibido:

- criar arquivos de código fora de `core/`;
- renomear, mover ou apagar arquivos fora do escopo permitido;
- alterar dependências, versão de Java ou configuração de build;
- “ajustar” código fora do escopo apenas por consistência ou estilo.

### 2.3 Se uma mudança fora do escopo for necessária

1. **Pare.** Não edite o arquivo.
2. Explique em português por que a mudança é necessária.
3. Proponha o diff mínimo, pronto para o humano aplicar.
4. Aguarde autorização explícita antes de qualquer alteração.

### 2.4 Ponto de integração com o framework

O `ChallengeSolver.solve(StopWatch)` é o ponto de entrada do framework e hoje
retorna `null`. Como `ChallengeSolver.java` é somente leitura para o agente, o
`core/` deve expor uma API de integração simples, preferencialmente em uma
única chamada, por exemplo:

```java
return new SolucionadorDeWave(orders, aisles, nItems, waveSizeLB, waveSizeUB)
        .resolver(stopWatch);
```

O humano aplica essa linha em `ChallengeSolver.java`. O agente **não** faz
essa edição.

`ChallengeSolution` deve continuar compatível com `Challenge.writeOutput`:
os acessores `orders()` e `aisles()` precisam existir e devolver
`Set<Integer>`. Não quebre esse contrato.

---

## 3. O problema

Dado um backlog de pedidos e um armazém com corredores, selecionar:

- um subconjunto de pedidos (a **wave**);
- um subconjunto de corredores que contenha unidades suficientes dos itens
  desses pedidos;

maximizando a produtividade da coleta:

```text
objetivo = (total de unidades dos pedidos selecionados) / (nº de corredores visitados)
```

Sujeito a:

```text
LB ≤ total de unidades coletadas ≤ UB
para cada item i: unidades pedidas pelos pedidos da wave ≤ unidades disponíveis nos corredores escolhidos
```

### 3.1 Referências no repositório

| Recurso | Caminho |
| --- | --- |
| Contrato congelado de entrada, saída, objetivo e restrições | `docs/contrato_problema.md` |
| Referência de desempenho e metas (datasets A, B, X) | `docs/referencia_desempenho.md` |
| Ambiente de build e execução (versões e comandos) | `docs/ambiente_build.md` |
| Decisão de arquitetura que guia a solução | `docs/adr/base_a_ser_seguida.md` |
| Descrição oficial do problema | `docs/pt_problem_description.pdf` |
| Regulamento | `docs/pt_challenge_rules.pdf` |
| Validador oficial | `checker.py` |
| Executor de benchmarks | `run_challenge.py` |
| Melhores objetivos conhecidos (referência) | `best_solutions/best_objectives.csv` |

O `checker.py` é a fonte de verdade para viabilidade e valor objetivo. Se o
código e o checker discordarem, o código está errado.

Antes de implementar qualquer lógica, leia `docs/contrato_problema.md`. Ele
fixa o formato de entrada e saída, a função objetivo, as três famílias de
restrições e os casos de borda. Alterações no contrato exigem autorização
explícita do humano, pois `docs/` é somente leitura pela seção 2.2.

---

## 4. Estratégia algorítmica (derivada da ADR)

A ADR define quatro pilares. Toda implementação em `core/` deve respeitá-los.

```text
Instância
   │
   ▼
Pré-processamento (índices de itens, demanda total, oferta por corredor)
   │
   ▼
Construção Aisle-Centric com R-GRASP reativo
   │
   ▼
Reparo de viabilidade
   │
   ▼
Busca local: Busca Tabu + LAHC
   │
   ▼
Melhor solução viável → ChallengeSolution
```

### 4.1 Aisle-Centric (AC)

- Priorizar corredores com **maior volume de estoque útil** para os pedidos
  candidatos.
- “Estoque útil” é o que ainda falta para cobrir a demanda da wave atual, e
  não o estoque total do corredor. Recalcule essa medida conforme a wave muda.
- A seleção de corredores é **dinâmica**: não existe um conjunto fixo de
  corredores escolhido no início. A cada construção, movimento ou reparo, a
  relevância dos corredores é reavaliada.
- Critério de desempate determinístico (por exemplo, menor índice de corredor)
  para manter estabilidade e legibilidade.

### 4.2 R-GRASP reativo

- Construir soluções com uma **Lista Restrita de Candidatos (RCL)** de pedidos.
- A pontuação de cada pedido combina o ganho de unidades com o custo estimado
  em corredores, usando a medida Aisle-Centric. Os corredores em si são
  escolhidos por `CoberturaDeCorredores`, conforme o déficit gerado.
- **Reativo**: manter pesos por estratégia de construção (por exemplo,
  “mais unidades”, “menos corredores novos”, “melhor sinergia com corredores
  já usados”) e atualizá-los conforme a qualidade das soluções geradas.
- Registrar a qualidade por estratégia para que a atualização de pesos seja
  auditável e testável.
- A construção deve gerar soluções viáveis sempre que possível; quando não
  for, encaminhar para reparo, nunca devolver solução inviável como final.

### 4.3 Busca local: Busca Tabu + LAHC

Decisão importante para simplificar: a **variável de decisão da busca é o
conjunto de pedidos**. Os corredores são mantidos dinamicamente por
`CoberturaDeCorredores`:

- ao adicionar um pedido, ela acrescenta apenas os corredores necessários para
  cobrir o déficit de itens;
- ao remover um pedido, ela tenta remover corredores que ficaram redundantes.

Assim, não é preciso tratar pedidos e corredores como dois espaços de busca
independentes.

- **Estado**: pedidos selecionados e corredores visitados.
- **Vizinhança**:
  - adicionar um pedido;
  - remover um pedido;
  - trocar um pedido por outro.
- **Busca Tabu**: um pedido removido não pode voltar por um prazo (tenure);
  critério de aspiração aceita o movimento se ele superar a melhor solução
  global.
- **LAHC** (*Late Acceptance Hill Climbing*): histórico circular de valores de
  referência; aceitar a solução candidata se ela for melhor que o valor
  histórico da posição atual, mesmo que piore o estado corrente.
- Manter sempre a **melhor solução viável global**, separada do estado atual.
- Avaliação incremental: atualizar apenas os itens afetados pelo pedido e o
  total de unidades. Não recalcular a solução inteira a cada movimento.
- Aplicar reparo quando um movimento melhorar o objetivo, mas violar a
  disponibilidade de itens ou os limites `LB`/`UB`.
- Reiniciar/perturbar quando não houver melhora por um número configurável de
  iterações, preservando a melhor solução.

### 4.4 Tempo, aleatoriedade e concorrência

- Limite do desafio: **600 segundos por instância**. O `MAX_RUNTIME` do
  framework já representa esse valor.
- Encerre com margem de segurança (por exemplo, 5 a 10 segundos antes) para
  permitir a escrita da saída.
- Verifique o tempo dentro dos laços principais, não apenas entre fases.
- Não fixe semente aleatória: o regulamento não garante semente. Use
  `SplittableRandom`, `ThreadLocalRandom` ou um `Random` por thread.
- Se usar múltiplas threads, cada thread deve ter seu próprio estado e
  gerador aleatório; a atualização da melhor solução global deve ser segura.
- Resultado final deve ser sempre uma solução viável e não nula quando o
  problema tiver solução; nunca dependa de sorte para a viabilidade.

---

## 5. Arquitetura do `core/`

**Um pacote plano, uma classe por fase da solução.** Nada de subpacotes nem
hierarquias de `Movimento`/`Vizinhanca` antes de existir necessidade medida.

```text
core/
├── SolucionadorDeWave.java        # fachada: orquestra as fases e controla o tempo
├── Instancia.java                 # dados esparsos da instância, já pré-processados
├── Solucao.java                   # estado atual: pedidos, corredores, totais e objetivo
├── CoberturaDeCorredores.java     # adiciona/remove corredores conforme o déficit
├── ConstrutorRGRASP.java          # construção Aisle-Centric com RCL e pesos reativos
├── BuscaLocal.java                # Busca Tabu + LAHC (movimentos sobre pedidos)
└── Parametros.java                # todos os valores ajustáveis
```

### 5.1 Responsabilidade de cada classe

| Classe | Faz | Não faz |
| --- | --- | --- |
| `SolucionadorDeWave` | Cria a instância, repete construção + busca até o tempo acabar, guarda a melhor solução e converte para `ChallengeSolution`. | Não conhece detalhes de vizinhança nem de cobertura. |
| `Instancia` | Guarda pedidos e corredores em formato esparso, calcula total por pedido e índices por item. É imutável. | Não guarda estado de busca. |
| `Solucao` | Mantém `boolean[] pedidos`, `boolean[] corredores`, demanda e oferta por item, total de unidades e nº de corredores. Calcula objetivo e viabilidade e sabe se copiar. | Não escolhe corredores sozinha nem gera candidatos. |
| `CoberturaDeCorredores` | Dado um déficit de itens, escolhe os corredores de maior estoque útil; remove corredores redundantes. | Não decide quais pedidos entram. |
| `ConstrutorRGRASP` | Escolhe pedidos via RCL, usando a pontuação Aisle-Centric; atualiza os pesos das estratégias. | Não faz busca local. |
| `BuscaLocal` | Explora adicionar/remover/trocar pedidos, aplica Tabu e LAHC e devolve a melhor solução encontrada. | Não constrói solução do zero. |
| `Parametros` | Centraliza tempo, margem, RCL, tenure, histórico LAHC e limites de parada. | Não contém lógica. |

### 5.2 Fluxo da solução

```text
Instancia.criar(...)
      │
      ▼
enquanto houver tempo:
      │
      ├─ ConstrutorRGRASP.construir() ──► Solucao inicial
      │                                     │
      ├─ BuscaLocal.melhorar(solucao) ──────┤
      │                                     ▼
      └─ atualiza melhor global e pesos ◄── Solucao melhorada
      │
      ▼
melhor.paraChallengeSolution()
```

### 5.3 Construção, em pseudocódigo

```text
construir():
    solucao = vazia
    enquanto solucao.total < LB:
        candidatos = pedidos que ainda cabem no UB
        pontuar cada candidato por:
            ganho de unidades / corredores novos necessários
            + sinergia com os corredores já selecionados
        escolher um candidato da RCL
        solucao.adicionarPedido(candidato)
        cobertura.completar(solucao)       // seleção dinâmica de corredores
    cobertura.removerRedundantes(solucao)
    se solucao.total > UB: remover pedidos menos eficientes
    devolver solucao
```

### 5.4 Busca local, em pseudocódigo

```text
melhorar(solucao):
    historico = novo LAHC
    prazoTabu = novo vetor
    enquanto houver tempo:
        avaliar adicionar/remover/trocar pedido (avaliação incremental)
        escolher o melhor movimento não-tabu ou com aspiração
        aplicar movimento
        cobertura.completar/removerRedundantes
        aceitar conforme LAHC
        se objetivo > melhorGlobal: guardar cópia
        se sem melhora por N iterações: perturbar
    devolver melhorGlobal
```

### 5.5 Dados esparsos (obrigatório)

As maiores instâncias têm dezenas de milhares de pedidos e milhares de itens
(ex.: `44.193` pedidos, `36.991` itens e `482` corredores). **Não** crie
matrizes densas `pedido × item` nem `corredor × item`.

- Pedidos e corredores devem ser guardados como pares `(item, quantidade)`
  esparsos, preferencialmente em `int[]` paralelos.
- `Instancia` guarda `int[] totalDoPedido` e listas de itens por pedido.
- `Solucao` usa vetores de tamanho `nItens` para demanda e oferta; eles são
  atualizados incrementalmente, não recalculados.
- Evite alocar um novo vetor de `nItens` a cada movimento.

### 5.6 O que não criar agora

Só introduza estas classes se houver necessidade medida e justificada:

- `Movimento` e `Vizinhanca`: use um `enum` simples dentro de `BuscaLocal`.
- `Avaliador` separado: `Solucao` já calcula objetivo e viabilidade.
- `ControleDeTempo`: um método privado em `SolucionadorDeWave` resolve.
- `Aleatoriedade`: passe um `SplittableRandom` no construtor de quem precisa.
- `ListaRestritaDeCandidatos`: um método dentro de `ConstrutorRGRASP` resolve.
- Factories, builders e interfaces com uma única implementação.

### 5.7 Regras de arquitetura

- `core` pode importar `ChallengeSolution` e classes da biblioteca padrão.
- `core` **não** deve escrever arquivos, imprimir a saída oficial nem chamar
  `System.exit`.
- `SolucionadorDeWave` é a única classe que conhece `ChallengeSolution`.
- Evite dependência circular entre construção, cobertura e busca.
- Use `record` para dados imutáveis e `final` para campos que não mudam.
- Centralize todos os parâmetros ajustáveis em `Parametros`, sem números
  mágicos espalhados.
- Não introduza bibliotecas novas. O `pom.xml` só pode ser alterado pelo
  humano, com autorização.

---

## 6. Convenções de código Java

- Java 17, UTF-8, 4 espaços de indentação.
- Nomes descritivos e em português:
  - classes: `ConstrutorRGRASP`, `BuscaLocal`, `CoberturaDeCorredores`;
  - métodos: `calcularObjetivo`, `selecionarCorredores`, `repararSolucao`;
  - variáveis: `pedidosSelecionados`, `corredoresVisitados`, `melhorSolucao`.
- Evite abreviações obscuras (`qtd`, `aux2`, `tmpX`). Use `quantidade`,
  `candidato`, `melhorValor`.
- Métodos curtos, com no máximo um nível de abstração por método.
- Reduza aninhamento com cláusulas de guarda e retornos antecipados.
- Constantes nomeadas para limites, pesos e tamanhos.
- Não use estado global mutável nem `static Random` compartilhado.
- Trate erros de forma explícita, com mensagens em português. Não engula
  exceções.
- Não deixe código comentado, `TODO` sem dono ou logs de depuração na versão
  final.
- Javadoc em português para classes e métodos públicos não óbvios.
- Mantenha a saída estável e ordenada (`LinkedHashSet` ou `TreeSet`) para
  facilitar inspeção e testes.

---

## 7. Verificação obrigatória (Definition of Done)

Nenhuma tarefa é considerada concluída sem evidência de execução. Não afirme
“pronto”, “corrigido” ou “funcionando” sem ter rodado os comandos e conferido
a saída.

### 7.1 Compilar

```bash
./mvnw -q clean package
```

Alternativa com Maven global: `mvn -q clean package`. O `run_challenge.py` chama
`mvn` diretamente; mantenha o Maven no `PATH` para usá-lo.

### 7.2 Executar uma instância

```bash
python run_challenge.py . datasets/a saida/a
```

### 7.3 Validar com o checker oficial

```bash
python checker.py datasets/a/instance_0001.txt saida/a/instance_0001.txt
```

Critérios:

- `Is solution feasible: True`
- `Objective function value` maior que zero
- tempo de execução abaixo de 600 segundos por instância
- nenhuma exceção em `stderr`
- solução não vazia quando a instância admitir solução

### 7.4 Checklist antes de reportar conclusão

- [ ] Compilou sem erros.
- [ ] Pelo menos uma instância pequena foi validada pelo `checker.py`.
- [ ] O objetivo é coerente com o cálculo oficial.
- [ ] A solução respeita `LB`, `UB` e a disponibilidade de cada item.
- [ ] O código alterado está apenas em `core/` e/ou `ChallengeSolution.java`.
- [ ] Nenhum arquivo fora do escopo foi tocado.
- [ ] Nomes, comentários e mensagens estão em português.
- [ ] O código ficou mais legível do que antes, não apenas correto.

---

## 8. Fluxo de trabalho do agente

1. **Ler** este `AGENTS.md`, `docs/contrato_problema.md` e
   `docs/adr/base_a_ser_seguida.md`.
2. **Explorar** o repositório e confirmar o estado atual antes de propor
   mudanças. Não presuma o conteúdo de arquivos.
3. **Planejar** em português, em poucos passos, citando os arquivos que serão
   criados ou alterados.
4. **Implementar** a menor mudança possível, sempre dentro do escopo da
   seção 2.
5. **Compilar, executar e validar** com o checker.
6. **Reportar** em português:
   - o que mudou e por quê;
   - comandos executados e resultados observados;
   - riscos, limitações e próximos passos;
   - arquivos fora do escopo que o humano precisa alterar, se houver.

### 8.1 Perguntar antes de

- alterar qualquer arquivo fora de `core/` e `ChallengeSolution.java`;
- adicionar dependência ou alterar `pom.xml`;
- mudar a assinatura pública de `ChallengeSolution` de forma incompatível;
- apagar ou mover arquivos;
- mudar a estratégia algorítmica definida na ADR.

### 8.2 Nunca fazer

- editar `Challenge.java`, `ChallengeSolver.java`, `pom.xml`, scripts ou
  datasets “só para testar”;
- deixar o programa sem solução viável por causa de uma otimização prematura;
- usar seed fixa como muleta para estabilidade;
- copiar soluções de `best_solutions/` como saída do programa;
- declarar sucesso sem rodar a verificação.

### 8.3 Conventional Commits

Todo commit deve seguir o padrão
[Conventional Commits](https://www.conventionalcommits.org/):

```text
<tipo>(<escopo opcional>): <descrição>
```

Regras:

- A descrição é escrita em português, no imperativo, com inicial minúscula e
  sem ponto final.
- Use um único tipo por commit: `feat`, `fix`, `docs`, `style`, `refactor`,
  `perf`, `test`, `build`, `ci`, `chore` ou `revert`.
- O escopo é opcional e identifica a parte alterada, por exemplo `core`,
  `cobertura`, `solucao`, `instancia` ou `agentes`.
- Cada commit deve conter uma mudança lógica e coesa; evite misturar refatoração,
  correção e funcionalidade no mesmo commit.
- Mudanças incompatíveis usam `!` após o tipo ou o escopo e um rodapé
  `BREAKING CHANGE:` com a explicação.
- Não use mensagens genéricas como `update`, `changes`, `wip` ou `ajustes`.

Exemplos:

```text
feat(cobertura): adiciona seleção de corredores por déficit
fix(solucao): impede oferta negativa ao remover corredor
refactor(core): extrai cálculo de déficit para método privado
test(core): cobre desempate pelo menor índice de corredor
docs(agentes): padroniza mensagens de commit
chore(build): atualiza wrapper do Maven
```

---

## 9. Parâmetros iniciais sugeridos

Valores de partida para calibrar com o dataset A. Todos devem ficar em
`Parametros`, nunca espalhados pelo código.

| Parâmetro | Valor inicial | Observação |
| --- | --- | --- |
| Tempo total | 600 s | limite oficial |
| Margem de segurança | 5–10 s | para escrita da saída |
| Tamanho da RCL | 20–30% dos candidatos | ajustar por instância |
| Peso reativo | atualização a cada 50–100 construções | R-GRASP |
| Tenure tabu | 7–15 iterações | proporcional ao tamanho da instância |
| Histórico LAHC | 100–500 | calibrar com A |
| Iterações sem melhora | 500–2.000 | antes de perturbar/reiniciar |
| Threads | 1 por padrão | usar mais só com ganho medido |

---

## 10. Decisões em aberto

A ADR atual não detalha alguns pontos. Até que sejam confirmados, adote os
valores da seção 9 e registre a decisão no código:

- tamanho e composição exata da RCL;
- estratégias que entram na atualização reativa de pesos;
- política de reparo (guloso, por item ou por corredor);
- critério de reinício e intensificação;
- uso ou não de paralelismo;
- divisão do orçamento de tempo entre construção, busca e reinícios.

Ao encontrar uma ambiguidade que afete o resultado, **pergunte ao humano** em
vez de inventar um requisito.

---

## 11. Glossário

| Termo | Significado |
| --- | --- |
| Wave | Subconjunto de pedidos coletados juntos. |
| Corredor | Local físico do armazém onde itens estão armazenados. |
| Estoque útil | Unidades de um corredor que ainda ajudam a cobrir a demanda da wave. |
| Cobertura | Quanto da demanda dos pedidos selecionados já está atendida. |
| RCL | Lista Restrita de Candidatos usada na construção GRASP. |
| R-GRASP | GRASP reativo, com atualização de pesos das estratégias. |
| LAHC | *Late Acceptance Hill Climbing*, aceitação por histórico atrasado. |
| Solução viável | Atende `LB`, `UB` e disponibilidade de todos os itens. |
