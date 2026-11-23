# Issue #032 — Comparação com o baseline oficial

## Objetivo
Medir a distância entre os resultados obtidos pelo solver no dataset A (issue #031) e as referências oficiais disponibilizadas em `best_solutions/best_objectives.csv`.

## Tabela de Comparação por Instância (Dataset A)

| Instância | Obtido | Referência | Razão (Obtido / Ref.) | Distância (%) | Status |
| :--- | ---: | ---: | ---: | ---: | :---: |
| instance_0001.txt | 15.0000 | 15.0000 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0002.txt | 2.0000 | 2.0000 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0003.txt | 12.0000 | 12.0000 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0004.txt | 3.5000 | 3.5000 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0005.txt | 72.0492 | 177.8750 | 0.4051 | -59.49% | Investigar |
| instance_0006.txt | 228.9412 | 691.0000 | **0.3313** | **-66.87%** | **Pior caso** |
| instance_0007.txt | 132.6552 | 392.2500 | 0.3382 | -66.18% | Investigar |
| instance_0008.txt | 59.1667 | 162.9412 | 0.3631 | -63.69% | Investigar |
| instance_0009.txt | 4.4167 | 4.4167 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0010.txt | 14.3417 | 17.1122 | 0.8381 | -16.19% | Próximo |
| instance_0011.txt | 13.5789 | 16.8500 | 0.8059 | -19.41% | Próximo |
| instance_0012.txt | 11.2500 | 11.2500 | **1.0000** | 0.00% | Ótimo atingido |
| instance_0013.txt | 57.6290 | 117.3846 | 0.4909 | -50.91% | Investigar |
| instance_0014.txt | 76.4713 | 181.6364 | 0.4210 | -57.90% | Investigar |
| instance_0015.txt | 67.9412 | 149.3333 | 0.4550 | -54.50% | Investigar |
| instance_0016.txt | 62.8333 | 85.0000 | 0.7392 | -26.08% | Bom |
| instance_0017.txt | 26.8000 | 36.5000 | 0.7342 | -26.58% | Bom |
| instance_0018.txt | 77.6667 | 117.2000 | 0.6627 | -33.73% | Médio |
| instance_0019.txt | 108.7500 | 202.0000 | 0.5384 | -46.16% | Investigar |
| instance_0020.txt | 5.0000 | 5.0000 | **1.0000** | 0.00% | Ótimo atingido |

## Síntese Estatística e Destaques

- **Média da razão (Obtido / Referência):** **0.7062** (70,62% da referência oficial).
- **Ótimos atingidos (Razão = 1.0000):** 7 instâncias (35% do dataset A: `0001`, `0002`, `0003`, `0004`, `0009`, `0012`, `0020`).
- **Pior caso destacado:** `instance_0006.txt`, com razão de **0.3313** (apenas 33,13% da qualidade da referência, déficit de **66,87%**). Em seguida destacam-se `instance_0007.txt` (0.3382) e `instance_0008.txt` (0.3631).

## Instâncias para Investigação

As instâncias que apresentaram razão inferior a 0.60 (déficit superior a 40%) foram:
- `instance_0005.txt` (razão 0.4051)
- `instance_0006.txt` (razão 0.3313)
- `instance_0007.txt` (razão 0.3382)
- `instance_0008.txt` (razão 0.3631)
- `instance_0013.txt` (razão 0.4909)
- `instance_0014.txt` (razão 0.4210)
- `instance_0015.txt` (razão 0.4550)
- `instance_0019.txt` (razão 0.5384)

### Diagnóstico
Essas instâncias possuem grande densidade de pedidos e corredores com alta sobreposição de estoque. A heurística construtiva inicial tende a incluir pedidos que forçam muitos corredores adicionais de baixa utilidade marginal. A busca local precisa de melhor diversificação (ajuste de RCL e tamanho de tenure tabu) para escapar de mínimos locais e aproximar-se dos baselines de alta produtividade.
