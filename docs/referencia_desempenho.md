# Referência de Desempenho — Datasets A, B e X

**Status:** referência congelada na Onda 002.

**Fonte única:** `best_solutions/best_objectives.csv`.

Este documento define a linha de base objetiva para medir progresso. Ele **não
contém resultados do nosso solver**; qualquer valor obtido deve ser registrado
somente após execução real, na tabela de acompanhamento da seção 6.

---

## 1. Escopo e regras da referência

- O CSV é a fonte de verdade dos valores de referência. Não editar o CSV.
- O CSV tem 51 linhas: 1 cabeçalho + 50 instâncias.
- Distribuição: 20 instâncias em A, 15 em B e 15 em X.
- `best_objective` é o melhor valor **conhecido** entre as fases do desafio,
  não uma prova de otimalidade.
- Todos os valores de referência são positivos; não há referência igual a zero.
- Os valores da seção 2 são reproduzidos exatamente como estão no CSV, sem
  arredondamento.
- As estatísticas da seção 3 são derivadas do CSV e estão identificadas como
  tais.

---

## 2. Tabela de referência por dataset

### Dataset A

| Instância | Referência (valor exato do CSV) |
| --- | ---: |
| `instance_0001.txt` | `15.0` |
| `instance_0002.txt` | `2.0` |
| `instance_0003.txt` | `12.0` |
| `instance_0004.txt` | `3.5` |
| `instance_0005.txt` | `177.875` |
| `instance_0006.txt` | `691.0` |
| `instance_0007.txt` | `392.25` |
| `instance_0008.txt` | `162.94117647058823` |
| `instance_0009.txt` | `4.416666666666667` |
| `instance_0010.txt` | `17.112244897959183` |
| `instance_0011.txt` | `16.85` |
| `instance_0012.txt` | `11.25` |
| `instance_0013.txt` | `117.38461538461539` |
| `instance_0014.txt` | `181.63636363636363` |
| `instance_0015.txt` | `149.33333333333334` |
| `instance_0016.txt` | `85.0` |
| `instance_0017.txt` | `36.5` |
| `instance_0018.txt` | `117.2` |
| `instance_0019.txt` | `202.0` |
| `instance_0020.txt` | `5.0` |

### Dataset B

| Instância | Referência (valor exato do CSV) |
| --- | ---: |
| `instance_0001.txt` | `631.5` |
| `instance_0002.txt` | `180.63636363636363` |
| `instance_0003.txt` | `149.6` |
| `instance_0004.txt` | `155.94117647058823` |
| `instance_0005.txt` | `368.0` |
| `instance_0006.txt` | `84.02777777777777` |
| `instance_0007.txt` | `108.0` |
| `instance_0008.txt` | `227.1` |
| `instance_0009.txt` | `82.5` |
| `instance_0010.txt` | `444.0` |
| `instance_0011.txt` | `898.8` |
| `instance_0012.txt` | `567.6363636363636` |
| `instance_0013.txt` | `757.0` |
| `instance_0014.txt` | `885.1666666666666` |
| `instance_0015.txt` | `166.14285714285714` |

### Dataset X

| Instância | Referência (valor exato do CSV) |
| --- | ---: |
| `instance_0001.txt` | `70.84848484848484` |
| `instance_0002.txt` | `217.66666666666666` |
| `instance_0003.txt` | `667.6666666666666` |
| `instance_0004.txt` | `202.75` |
| `instance_0005.txt` | `628.6666666666666` |
| `instance_0006.txt` | `191.85714285714286` |
| `instance_0007.txt` | `115.15384615384616` |
| `instance_0008.txt` | `438.22222222222223` |
| `instance_0009.txt` | `819.875` |
| `instance_0010.txt` | `964.625` |
| `instance_0011.txt` | `1060.0` |
| `instance_0012.txt` | `1339.6666666666667` |
| `instance_0013.txt` | `1060.7142857142858` |
| `instance_0014.txt` | `1633.6666666666667` |
| `instance_0015.txt` | `263.90909090909093` |

---

## 3. Estatísticas derivadas do CSV

Valores de exibição arredondados para 6 casas decimais. Cálculos devem usar o
valor completo do CSV, nunca o valor arredondado.

| Dataset | Instâncias | Mínimo | Máximo | Soma | Média | Mediana |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A | 20 | 2.000000 | 691.000000 | 2400.249400 | 120.012470 | 60.750000 |
| B | 15 | 82.500000 | 898.800000 | 5706.051205 | 380.403414 | 227.100000 |
| X | 15 | 70.848485 | 1633.666667 | 9675.288406 | 645.019227 | 628.666667 |
| Global | 50 | 2.000000 | 1633.666667 | 17781.589012 | 355.631780 | 181.136364 |

Observações:

- A média global é a média simples das 50 referências, não a média das médias
  dos datasets.
- As referências não são comparáveis diretamente entre datasets; A, B e X têm
  escalas e tamanhos diferentes.
- Para acompanhar progresso, usar a razão por instância e a média das razões,
  não a média dos objetivos.

---

## 4. Métricas

Para cada instância `i` de um dataset:

| Métrica | Definição |
| --- | --- |
| `viavel_i` | `1` se o `checker.py` imprimir `Is solution feasible: True`; `0` caso contrário |
| `z_i` | Valor de `Objective function value` impresso pelo checker, se viável; indefinido se inviável |
| `z_ref_i` | Valor de `best_objective` do CSV para a instância |
| `r_i` | `z_i / z_ref_i` se viável e `z_ref_i > 0`; `0` se inviável |
| `gap_i` | `1 - r_i` |
| `t_i` | Tempo de parede em segundos da execução da instância |

Agregados por dataset e global:

| Métrica | Fórmula | Uso |
| --- | --- | --- |
| Taxa de viabilidade | `(1/N) * Σ viavel_i` | Porta de aceitação; meta `1.0` |
| Razão média | `(1/N) * Σ r_i` | Métrica primária de progresso |
| Razão média sobre viáveis | média de `r_i` apenas com `viavel_i = 1` | Diagnóstico de qualidade |
| Razão mínima | `min(r_i)` | Detectar instâncias problemáticas |
| Tempo médio / p95 / máximo | estatísticas de `t_i` | Controle do limite de 600 s |

Regras de cálculo:

1. **Inviável contribui com razão zero.** Isso impede que uma solução inviável
   seja compensada por boas soluções em outras instâncias.
2. **Erro, crash, arquivo vazio ou formato inválido contam como inviável**
   (`viavel_i = 0`), não como ausência de dado.
3. **Não arredondar antes de agregar.** Arredondar apenas na apresentação.
4. **Razão maior que 1 é permitida.** Significa que o resultado superou o
   melhor valor conhecido no CSV; não truncar em 1.0.
5. **Objetivo é calculado pelo `checker.py`.** Não recalcular com outra fórmula
   e não usar o valor do CSV como se fosse resultado obtido.
6. `z_ref_i = 0` não ocorre no CSV atual. Se ocorrer no futuro, a razão é
   indefinida e a instância deve ser reportada separadamente, não dividida por
   zero.

### 4.1 Tempo de execução

- `t_i` é o tempo de parede por instância, incluindo inicialização da JVM e
  escrita do arquivo de saída.
- A compilação (`mvn clean package`) não entra em `t_i`; ela é etapa de setup.
- Limite oficial: **600 s por instância**. A meta operacional é encerrar com
  margem de 5–10 s e registrar `T_max`.
- O tempo total do dataset é secundário; a comparação oficial é por instância.

### 4.2 Protocolo de medição

Para cada rodada:

1. Compilar uma única vez:

   ```bash
   mvn -q clean package
   ```

2. Usar um diretório de saída novo, sem arquivos de rodadas anteriores.

3. Executar cada instância diretamente, medindo o tempo de parede:

   ```bash
   /usr/bin/time -f "%e" -o /tmp/tempo_instancia.txt \
     java -Xmx16g -jar target/ChallengeSBPO2025-1.0.jar \
     datasets/a/instance_0001.txt saida/rodada_XX/a/instance_0001.txt
   ```

4. Validar cada saída com o checker oficial:

   ```bash
   python checker.py datasets/a/instance_0001.txt \
     saida/rodada_XX/a/instance_0001.txt
   ```

5. Registrar uma linha por instância com o esquema:

   ```text
   dataset,instance,run_id,commit,timestamp,feasible,objective,reference,ratio,time_s
   ```

6. Para decisões de ajuste em que a variabilidade importar, repetir 3 vezes e
   usar a mediana. A avaliação oficial é uma única execução; não fixar semente.

---

## 5. Metas

| Meta | Critério | Situação |
| --- | --- | --- |
| M1 — Viabilidade total | `100%` das 50 instâncias com `viavel_i = 1` | Obrigatória em toda rodada |
| M2 — Melhora progressiva | `R_med_global` maior que a da rodada anterior, mesmo protocolo | Obrigatória para aceitar uma rodada |
| M3 — Qualidade por dataset | `R_med_A`, `R_med_B` e `R_med_X` acompanhadas e não esquecidas em favor de um único dataset | Obrigatória no relatório |
| M4 — Pior instância | `R_min` monitorada; empate em `R_med_global` só é aceito se `R_min` aumentar | Critério de desempate |
| M5 — Tempo | Toda instância abaixo de 600 s, com margem de 5–10 s | Obrigatória |
| M6 — Formato | Nenhum crash, arquivo vazio, saída nula ou erro de parse | Obrigatória |

Meta aspiracional, não medida nesta onda:

- `r_i = 1.0` em todas as instâncias significa empatar com o melhor valor
  conhecido; `r_i > 1.0` significa novo melhor valor conhecido.
- A meta final é maximizar `R_med_global` e aproximar todas as razões de 1.0,
  sem sacrificar a viabilidade.

### 5.1 Critério de aceitação de uma rodada

Uma rodada é aceita somente se todas as condições abaixo forem verdadeiras:

1. As 50 instâncias foram executadas e validadas pelo `checker.py`.
2. `Taxa de viabilidade = 1.0` em A, B e X.
3. Nenhum `t_i >= 600 s`.
4. Nenhum crash, arquivo vazio ou saída inválida.
5. `R_med_global` é estritamente maior que a da rodada anterior sob o mesmo
   protocolo; se houver empate, `R_min` deve ser maior.

Regressões em instâncias individuais são registradas, mas não bloqueiam a
rodada se o agregado global melhorar. A viabilidade, por outro lado, é binária:
qualquer instância inviável reprova a rodada.

---

## 6. Acompanhamento de rodadas

Tabela de agregados. Preencher **somente após execução real**; célula vazia não
significa zero e `—` significa “ainda não medido”.

| Rodada | Data | Commit | A (n=20) | B (n=15) | X (n=15) | Global (n=50) | Viabilidade | T_max (s) |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| baseline | — | — | — | — | — | — | — | — |

Adicionar uma linha por rodada executada. Definições das colunas:

- `A`, `B`, `X`, `Global`: `R_med` do respectivo conjunto.
- `Viabilidade`: taxa agregada nas 50 instâncias.
- `T_max`: maior `t_i` observado, em segundos.
- `Commit`: hash curto do código executado.
- `Data`: data da execução, não a data deste documento.

Resultados por instância devem ser mantidos no esquema da seção 4.2; este
documento guarda apenas os agregados.

---

## 7. Verificação da referência

Comandos e resultados observados diretamente no CSV:

```bash
wc -l best_solutions/best_objectives.csv
# 51

awk -F, 'NR>1 {c[$1]++} END {for (d in c) print d, c[d]}' \
  best_solutions/best_objectives.csv
# a 20
# b 15
# x 15
```

Conferências realizadas:

| Verificação | Resultado |
| --- | --- |
| Linhas totais do CSV | 51 (1 cabeçalho + 50 instâncias) |
| Linhas de dados | 50 |
| Instâncias em A | 20 |
| Instâncias em B | 15 |
| Instâncias em X | 15 |
| Duplicatas `(dataset, instance)` | 0 |
| Referências menores ou iguais a zero | 0 |
| Instâncias do CSV sem arquivo em `datasets/` | 0 |
| Instâncias do CSV sem arquivo em `best_solutions/` | 0 |
| Soluções de `best_solutions/` viáveis no `checker.py` | 50/50 |
| Diferença máxima entre objetivo recalculado e CSV | `0.000e+00` |

Nota de ambiente: o `numpy` não estava instalado; a conferência 50/50 carregou
o `checker.py` com um stub local equivalente para `np.sum` (soma de inteiros),
sem alterar o checker nem qualquer arquivo do repositório.

A última conferência é apenas uma validação de consistência entre o CSV e os
arquivos de solução; os valores da tabela de referência continuam sendo os do
CSV.

---

## 8. Critérios de aceite da Onda 002

- [x] Tabela de referência pronta para A, B e X.
- [x] Critério de comparação definido: viabilidade, objetivo, razão e tempo.
- [x] Metas registradas: 100% de viabilidade e melhora progressiva da razão
  média.
- [x] Nenhum resultado inventado; todos os valores de referência vêm do CSV.
- [x] Contagem de linhas e valores conferidos diretamente no CSV.
- [x] Nenhum arquivo de código alterado.
