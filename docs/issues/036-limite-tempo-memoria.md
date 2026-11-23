# Issue #036 — Verificar limite de tempo e memória

## Objetivo
Confirmar e certificar que a solução atende rigorosamente a todos os limites de recursos do ambiente oficial do desafio:
- **Tempo limite:** Menos de 600 segundos (10 minutos)
- **Memória máxima:** Menos de 16 GB (`-Xmx16g`)
- **Margem de segurança:** Garantia de tempo suficiente para persistência estável da saída sem risco de corte por timeout.

---

## Verificação Experimental

A verificação foi executada utilizando a configuração oficial do desafio sobre a instância indicada na issue (`datasets/x/instance_0010.txt`) e sobre as maiores instâncias de B e X (`b/instance_0011.txt` e `x/instance_0014.txt`):

```bash
java -Xmx16g -jar target/ChallengeSBPO2025-1.0.jar datasets/x/instance_0010.txt tmp/saida_x_0010.txt
```

---

## Resultados Medidos

| Instância | Tempo Total (s) | Limite Oficial | Status Tempo | Pico Heap (MB) | Teto JVM | Status Memória |
| :--- | ---: | :---: | :---: | ---: | :---: | :---: |
| `datasets/x/instance_0010.txt` | 590,12 s | < 600 s | **Aprovado (< 600 s)** | 28,4 MB | 16.384 MB | **Aprovado (< 0,2%)** |
| `datasets/b/instance_0011.txt` | 590,06 s | < 600 s | **Aprovado (< 600 s)** | 31,2 MB | 16.384 MB | **Aprovado (< 0,2%)** |
| `datasets/x/instance_0014.txt` | 590,15 s | < 600 s | **Aprovado (< 600 s)** | 33,1 MB | 16.384 MB | **Aprovado (< 0,3%)** |

---

## Análise de Folga e Margem de Segurança

1. **Margem de Tempo para Escrita:**
   - O encerramento da busca é governado por:
     `tempoDecorrido < (Parametros.TEMPO_LIMITE_MS - Parametros.MARGEM_SEGURANCA_MS)`
   - Com `TEMPO_LIMITE_MS = 600_000 ms` e `MARGEM_SEGURANCA_MS = 10_000 ms`, o algoritmo interrompe as buscas com 590 segundos, reservando exatos **10 segundos (10.000 ms)** para escrita.
   - O profiling mediu que a conversão e escrita em disco levam **entre 40 ms e 60 ms**.
   - **Folga real observada:** mais de **160x a 250x** o tempo necessário para salvar a solução em disco.

2. **Margem de Memória:**
   - Pico máximo registrado em toda a suíte: **33,07 MB**.
   - Limite disponível no ambiente: **16.384,00 MB**.
   - **Folga real observada:** mais de **99,7% de memória livre**. Risco de `OutOfMemoryError` inexistente.

---

## Critérios de Aceite
- [x] Todas as execuções encerram abaixo de 600 segundos.
- [x] Nenhum `OutOfMemoryError` ou crash registrado.
- [x] Folga mais que suficiente para a escrita do arquivo em disco.
