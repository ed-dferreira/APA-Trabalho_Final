# Issue #030 — Build e checker em instância pequena

## Execução

- `./mvnw -q clean package` concluiu sem erro.
- A instância `datasets/a/instance_0001.txt` foi executada pelo JAR gerado.
- `checker.py` confirmou `Is solution feasible: True` e objetivo `15.0`.
- A execução terminou dentro do limite de 600 segundos.

## Artefatos

A solução verificada foi salva em `/tmp/saida.txt`.
