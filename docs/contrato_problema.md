# Contrato do Problema — Wave Order Picking (SBPO 2025)

**Status:** congelado na Onda 001.

**Escopo:** define entrada, saída, objetivo, restrições e casos de borda antes de
qualquer implementação. Nenhuma lógica de solução é definida aqui.

Fontes de verdade, em ordem de precedência:

1. `checker.py` — viabilidade e valor objetivo.
2. `docs/pt_problem_description.pdf` — definição formal do problema.
3. `docs/pt_challenge_rules.pdf` — formato oficial de entrada e saída.
4. `Challenge.java` / `ChallengeSolution.java` — contrato de integração do
   framework.

> Se este documento divergir do `checker.py`, vale o `checker.py` e este
> documento deve ser corrigido.

---

## 1. Notação e conjuntos

| Símbolo | Significado |
| --- | --- |
| `O` | Conjunto de pedidos do backlog; `o = \|O\|`, índices `0..o-1` |
| `I` | Universo de itens; `i = \|I\|`, índices `0..i-1` |
| `A` | Conjunto de corredores; `a = \|A\|`, índices `0..a-1` |
| `Io` | Subconjunto de itens solicitados pelo pedido `o` |
| `Ai` | Subconjunto de corredores que contêm ao menos uma unidade do item `i` |
| `u_oi` | Unidades do item `i` solicitadas pelo pedido `o` |
| `u_ai` | Unidades do item `i` disponíveis no corredor `a` |
| `LB` / `UB` | Limite inferior / superior do tamanho da wave, **em unidades** |
| `O'` | Subconjunto de pedidos selecionados (a wave) |
| `A'` | Subconjunto de corredores visitados |
| `n = \|O'\|` | Número de pedidos da wave (usado na saída) |
| `m = \|A'\|` | Número de corredores visitados (usado na saída) |

Observações:

- `I` pode conter itens que não aparecem em nenhum pedido ou corredor.
- O valor `i` da primeira linha da entrada é apenas o tamanho do universo de
  itens. O `checker.py` o lê, mas **não o utiliza** para validar índices.
- `LB` e `UB` são quantidades de unidades, não quantidades de pedidos.

---

## 2. Contrato de entrada

### 2.1 Layout exato

```text
<o> <i> <a>

<k_0> <item_0,0> <qtd_0,0> ... <item_0,k_0-1> <qtd_0,k_0-1>
...
<k_(o-1)> <item_...> <qtd_...>

<l_0> <item_0,0> <qtd_0,0> ... <item_0,l_0-1> <qtd_0,l_0-1>
...
<l_(a-1)> <item_...> <qtd_...>

<LB> <UB>
```

Ordem dos dados:

1. **Linha 1:** três inteiros `o`, `i`, `a` — pedidos, itens e corredores.
2. **Próximas `o` linhas:** pedidos. A `j`-ésima linha do bloco é o pedido
   `j-1`.
   - `k` é o **número de pares** item/quantidade da linha, não a quantidade
     total de unidades.
   - Seguem `k` pares `(item, quantidade)`.
3. **Próximas `a` linhas:** corredores. A `j`-ésima linha do bloco é o corredor
   `j-1`.
   - `l` é o **número de pares** item/quantidade da linha.
   - Seguem `l` pares `(item, quantidade)`.
4. **Última linha:** `LB UB`.

Total de linhas: `1 + o + a + 1`.

### 2.2 Regras de leitura

| Regra | Detalhe |
| --- | --- |
| Índices de pedidos | `0..o-1`, na ordem das linhas do bloco |
| Índices de corredores | `0..a-1`, na ordem das linhas do bloco |
| Índices de itens | `0..i-1` |
| Pares por linha | Cada item deve aparecer no máximo uma vez por linha |
| Item repetido na linha | O último par vence, tanto no `HashMap` Java quanto no `dict` Python |
| `k = 0` ou `l = 0` | Linha com apenas `0` produz mapa vazio; permitido pelo formato |
| Separador | Tokens separados por espaço; as instâncias reais têm espaço no fim da linha |
| Espaços múltiplos | Não usar: `Challenge.readInput` faz `split(" ")` e pode gerar token vazio |
| Linhas em branco | Proibidas: `int("")` falha em ambas as implementações |
| Linhas extras | Ignoradas pelo checker após o último bloco esperado |
| Quantidades | Inteiros não negativos; nos dados reais, positivos quando o par existe |

### 2.3 Escala observada

| Dataset | Maior `o` | Maior `i` | Maior `a` |
| --- | ---: | ---: | ---: |
| A | 12.402 | 10.974 | 413 |
| B | 11.541 | 9.905 | 398 |
| X | 2.839 | 6.763 | 171 |
| Referência da AGENTS | 44.193 | 36.991 | 482 |

Consequência: a representação deve ser **esparsa** em pares
`(item, quantidade)`. Não criar matrizes densas `pedido × item` nem
`corredor × item`.

---

## 3. Contrato de saída

### 3.1 Layout linha a linha

| Linha | Conteúdo |
| --- | --- |
| `1` | `n` — número de pedidos da wave |
| `2 .. n+1` | Um índice de pedido por linha |
| `n+2` | `m` — número de corredores visitados |
| `n+3 .. n+m+2` | Um índice de corredor por linha |

Regras:

- Total de linhas: `n + m + 2`.
- Sem cabeçalho, sem rótulos, sem valor da função objetivo e sem linhas em
  branco.
- Um inteiro por linha; uma nova linha final é aceitável.
- `n` é a **contagem de pedidos**, não o total de unidades.
- `m` é a **contagem de corredores**, não a capacidade.
- Os valores `n` e `m` devem ser exatamente iguais ao número de linhas dos
  respectivos blocos.
- A ordem dos IDs é livre; o checker converte para `set`. Para estabilidade,
  emitir IDs únicos e ordenados.
- Todos os IDs devem ser válidos e únicos.
- Duplicatas são absorvidas pelo `set`, mas não devem ser emitidas.

### 3.2 Exemplo oficial

Solução do exemplo do enunciado: pedidos `0, 1, 2, 4` e corredores `1, 3`.

```text
4
0
1
2
4
2
1
3
```

### 3.3 Comparação com `Challenge.writeOutput`

`Challenge.writeOutput` escreve exatamente o formato oficial, nesta ordem:

```text
orders.size()
cada order de orders
aisles.size()
cada aisle de aisles
```

Equivalências:

| Contrato | Implementação Java |
| --- | --- |
| `n` | `challengeSolution.orders().size()` |
| Bloco de pedidos | Iteração sobre `Set<Integer> orders()` |
| `m` | `challengeSolution.aisles().size()` |
| Bloco de corredores | Iteração sobre `Set<Integer> aisles()` |
| Tipo | `ChallengeSolution(Set<Integer>, Set<Integer>)` |

Consequências:

- A ordem no arquivo é a ordem de iteração do `Set`; `HashSet` é não
  determinístico. Usar `LinkedHashSet` ou `TreeSet` para saída estável.
- `ChallengeSolution` com sets nulos causa `NullPointerException`; nunca
  retornar sets nulos.
- Se `ChallengeSolution` for `null`, `writeOutput` imprime
  `Solution not found` e **não abre nem trunca** o arquivo. Um arquivo antigo
  no mesmo caminho pode permanecer e ser validado por engano.
- O valor objetivo **não** é escrito; ele é calculado pelo checker.

---

## 4. Objetivo e restrições

### 4.1 Função objetivo

\[
\max\; Z(O',A') = \frac{\displaystyle\sum_{o\in O'}\sum_{i\in I_o} u_{oi}}{|A'|}
\]

- Numerador: **total de unidades** dos pedidos selecionados. Não é o número de
  itens distintos.
- Denominador: número de corredores visitados, após deduplicação do checker.
- A divisão é em ponto flutuante: Python `/` e Java `(double)`.
- Se `|A'| = 0`, o objetivo é indefinido e o checker lança
  `ZeroDivisionError`.

**Consequência central:** para um `O'` fixo, o numerador é constante. O melhor
`A'` é um conjunto de **cardinalidade mínima** que satisfaça a restrição de
cobertura. Qualquer corredor redundante reduz o objetivo; nunca emitir
corredores extras.

### 4.2 As três famílias de restrições

\[
\sum_{o\in O'}\sum_{i\in I_o} u_{oi} \ge LB \tag{2}
\]

\[
\sum_{o\in O'}\sum_{i\in I_o} u_{oi} \le UB \tag{3}
\]

\[
\forall i \in \bigcup_{o\in O'} I_o:\quad
\sum_{o\in O'} u_{oi} \;\le\; \sum_{a\in A'} u_{ai} \tag{4}
\]

Detalhes:

- `LB` e `UB` limitam **unidades totais**, não a quantidade de pedidos.
- Os limites são inclusivos.
- A restrição (4) é **agregada por item**: soma das unidades pedidas por todos
  os pedidos da wave contra soma das unidades disponíveis em todos os
  corredores visitados.
- Não há alocação por pedido, capacidade por corredor nem exigência de que cada
  corredor visitado seja usado.
- Itens não exigidos por nenhum pedido de `O'` não geram restrição.
- Um par `(O', A')` é viável se satisfizer (2), (3) e (4).
- A wave `O'` é viável se existir algum `A'` que satisfaça (4).

---

## 5. Semântica exata do `checker.py`

| Comportamento | Efeito |
| --- | --- |
| `read_output` aplica `set` em pedidos e corredores | Duplicatas não aumentam `n`, `m`, o numerador nem o denominador |
| Contagem declarada | Lida literalmente; o bloco seguinte começa após `num_orders` linhas |
| Faixa dos índices | Não validada |
| Índice de pedido/corredor fora da faixa | `IndexError` |
| Índice negativo | Aceito silenciosamente pelo Python (`-1` aponta para o último) |
| `i` da entrada | Lido, mas não armazenado nem usado |
| Pares repetidos na entrada | O último vence |
| Solução vazia com `m > 0` e `LB = 0` | `is_solution_feasible` retorna `True`; objetivo `0.0` |
| Solução com `m = 0` | `ZeroDivisionError` no cálculo do objetivo |
| Objetivo calculado | Sempre, mesmo se a solução for inviável; por isso `m = 0` derruba o checker |
| Arquivo vazio | `IndexError` em `lines[0]` |
| Corredores redundantes | Factível, mas com objetivo menor |
| `ChallengeSolver.isSolutionFeasible` | Rejeita `orders` ou `aisles` vazios; é mais restritivo que o checker oficial |

O `checker.py` é a fonte de verdade para viabilidade e valor objetivo.

---

## 6. Casos de borda

| Caso | Comportamento oficial | Regra para o solver |
| --- | --- | --- |
| **Solução vazia** `O' = ∅` | Se `LB = 0` e `A' ≠ ∅`: viável com objetivo `0.0`. Se `A' = ∅`: `ZeroDivisionError`. Se `LB > 0`: inviável | Só usar como último recurso; garantir `m ≥ 1`; nunca emitir `n = 0, m = 0` |
| **Arquivo de saída vazio** | `IndexError` | Sempre escrever as duas contagens |
| **`LB` inalcançável** | Nenhum par viável existe; o checker retorna `False` para qualquer solução. Não há sentinela oficial | Detectar cedo; não fabricar solução inviável. Nas 50 instâncias oficiais há solução de referência viável |
| **Item sem corredor** | Se um pedido exige `i` com oferta total zero, esse pedido viola (4) para qualquer `A'` | Pré-processar e excluir pedidos que exigem item com `Σ_a u_ai = 0` |
| **Oferta total insuficiente para um pedido** | Pedido individualmente impossível se `u_oi > Σ_a u_ai` | Excluir da busca |
| **Pedido com total acima de `UB`** | Inviável isoladamente e em qualquer wave, pois as quantidades são positivas | Excluir da busca |
| **`m = 0` com `n > 0`** | Inviável por (4) e objetivo indefinido | Nunca emitir |
| **Corredor redundante** | Viável, mas objetivo pior | Remover sempre |
| **IDs duplicados** | Deduplicados pelo checker | Emitir IDs únicos |
| **IDs fora da faixa** | `IndexError`; negativos "funcionam" por acidente | Validar `0 ≤ id < o` e `0 ≤ id < a` |
| **Contagem inconsistente** | O bloco seguinte é deslocado; erro de parse ou índices errados | Garantir que `n` e `m` coincidem com os blocos |
| **`LB = 0`** | Existe em `a/instance_0002.txt`; wave vazia é viável, mas o ótimo é `2.0` | Não confundir factibilidade com qualidade |
| **`LB = UB`** | Exige total exato; pode haver empate entre waves | Desempatar por menor `m` |

---

## 7. Invariantes obrigatórios para a implementação

1. `n ≥ 0`, `m ≥ 0`; se houver qualquer unidade coletada, `m ≥ 1`.
2. `n` e `m` iguais ao número de linhas dos blocos correspondentes.
3. IDs únicos, válidos e ordenados de forma determinística.
4. `LB ≤ Σ unidades ≤ UB`, com limites inclusivos.
5. Para todo item exigido:
   `demanda agregada ≤ oferta agregada nos corredores visitados`.
6. Nenhum corredor redundante na solução final.
7. Nunca retornar `null` quando existir solução viável; nunca retornar sets
   nulos.
8. Escrever apenas o formato oficial, sem valor objetivo.
9. Encerrar dentro de 600 s por instância, com margem de 5–10 s para a
   escrita.
10. Validar a solução final com `checker.py` antes de considerá-la concluída.

---

## 8. Verificação rápida

```bash
# Compilar e executar um dataset
mvn -q clean package
python run_challenge.py . datasets/a saida/a

# Validar uma instância
python checker.py datasets/a/instance_0001.txt saida/a/instance_0001.txt
```

Critérios de aceite da execução:

- `Is solution feasible: True`
- `Objective function value` maior que zero
- tempo abaixo de 600 s por instância
- nenhuma exceção em `stderr`
- solução não vazia quando a instância admitir solução

O `checker.py` depende de `numpy` (`requirements.txt`).

---

## 9. Evidência de validação do contrato

| Verificação | Resultado |
| --- | --- |
| Exemplo do enunciado (`0,1,2,4` / `1,3`) | `Is solution feasible: True`, objetivo `5.0` |
| 50 soluções de `best_solutions/` contra `checker.py` | 50/50 viáveis; objetivos idênticos ao `best_objectives.csv` |
| `a/instance_0002` (`LB = 0`): wave vazia + 1 corredor | `True`, objetivo `0.0` |
| `a/instance_0002`: wave vazia + 0 corredores | `ZeroDivisionError` |
| Instância sintética com item sem corredor | `False` |
| Instância sintética com `LB` inalcançável | `False` |
| Índice de pedido fora da faixa | `IndexError` |
| Índice negativo | Aceito silenciosamente (`-1` → último pedido) |
| Par `(item, qtd)` repetido na entrada | O último venceu (`2`, não `3`) |
| Auditoria das 50 instâncias | 640.988 pedidos; 2.514 individualmente impossíveis em 45 instâncias; 0 itens com oferta total zero; maior `LB = 8541`; `LB = 0` em 1 instância |

Nota de ambiente: o `numpy` não estava instalado no ambiente de auditoria. A
validação carregou o `checker.py` com um stub local equivalente para `np.sum`
(soma de inteiros), sem alterar o `checker.py` nem qualquer arquivo do
repositório.

---

## 10. Critérios de aceite da Onda 001

- [x] Fórmula do objetivo registrada.
- [x] Três famílias de restrições registradas: `LB`, `UB` e cobertura agregada
  por item.
- [x] Ordem dos dados, `O`, `I`, `A`, itens por pedido, itens por corredor e
  `LB/UB` descritos.
- [x] Formato de saída descrito linha a linha e comparado com
  `Challenge.writeOutput`.
- [x] Casos de borda listados: solução vazia, `LB` inalcançável, item sem
  corredor, `m = 0`, IDs inválidos, duplicatas e corredores redundantes.
- [x] Nenhum arquivo de código alterado.
- [x] Revisão cruzada com `checker.py`, `Challenge.java`, o exemplo do enunciado
  e as 50 instâncias.
