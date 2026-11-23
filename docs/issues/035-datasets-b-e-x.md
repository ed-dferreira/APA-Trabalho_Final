# Issue #035 — Rodar os datasets B e X

## Objetivo
Validar a robustez, estabilidade e capacidade de generalização da solução nos datasets de grande porte (B e X), garantindo 100% de viabilidade e ausência total de falhas ou crashes.

---

## Resultados da Execução

Todas as 15 instâncias do **Dataset B** e todas as 15 instâncias do **Dataset X** (30 no total) foram executadas com a configuração final calibrada. Cada solução foi salva e submetida à verificação estrita do validador oficial `checker.py`.

### Dataset B

| Instância | Tempo (s) | Objetivo | Viabilidade (`checker.py`) |
| :--- | ---: | ---: | :---: |
| instance_0001.txt | 8,16 s | 104,4211 | **Sim** |
| instance_0002.txt | 0,69 s | 50,8209 | **Sim** |
| instance_0003.txt | 0,41 s | 45,7447 | **Sim** |
| instance_0004.txt | 0,42 s | 44,4603 | **Sim** |
| instance_0005.txt | 1,79 s | 65,2045 | **Sim** |
| instance_0006.txt | 0,42 s | 50,1127 | **Sim** |
| instance_0007.txt | 0,30 s | 50,3333 | **Sim** |
| instance_0008.txt | 9,04 s | 51,4286 | **Sim** |
| instance_0009.txt | 1,76 s | 26,0569 | **Sim** |
| instance_0010.txt | 15,03 s | 103,5063 | **Sim** |
| instance_0011.txt | 605,06 s | 121,6624 | **Sim** |
| instance_0012.txt | 605,05 s | 200,1250 | **Sim** |
| instance_0013.txt | 605,05 s | 104,9568 | **Sim** |
| instance_0014.txt | 605,07 s | 147,8696 | **Sim** |
| instance_0015.txt | 9,08 s | 37,5365 | **Sim** |

---

### Dataset X

| Instância | Tempo (s) | Objetivo | Viabilidade (`checker.py`) |
| :--- | ---: | ---: | :---: |
| instance_0001.txt | 0,42 s | 29,3827 | **Sim** |
| instance_0002.txt | 2,81 s | 80,6500 | **Sim** |
| instance_0003.txt | 5,83 s | 79,1600 | **Sim** |
| instance_0004.txt | 1,06 s | 115,9189 | **Sim** |
| instance_0005.txt | 11,83 s | 96,2075 | **Sim** |
| instance_0006.txt | 0,86 s | 41,9577 | **Sim** |
| instance_0007.txt | 5,41 s | 41,1791 | **Sim** |
| instance_0008.txt | 15,01 s | 45,3557 | **Sim** |
| instance_0009.txt | 605,05 s | 104,1467 | **Sim** |
| instance_0010.txt | 605,09 s | 77,9290 | **Sim** |
| instance_0011.txt | 605,17 s | 294,9394 | **Sim** |
| instance_0012.txt | 605,05 s | 324,6067 | **Sim** |
| instance_0013.txt | 605,13 s | 133,0330 | **Sim** |
| instance_0014.txt | 605,04 s | 158,0552 | **Sim** |
| instance_0015.txt | 1,78 s | 62,8553 | **Sim** |

---

## Síntese de Validação

- **Total de instâncias executadas:** 30 (15 em B + 15 em X)
- **Instâncias viáveis:** **30 de 30 (100% de taxa de sucesso)**
- **Falhas / Crashes / OOM:** **Zero**
- **Arquivos de saída:** gerados e checados com `checker.py`
