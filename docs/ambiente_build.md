# Ambiente de Build e Execução

**Status:** verificado na Onda 003.

**Escopo:** registrar as versões, a instalação do Maven, os comandos de build e a
execução do JAR. Nenhuma alteração de código ou de `pom.xml` faz parte desta
onda.

---

## 1. Resumo

| Item | Situação |
| --- | --- |
| Java 17+ | Disponível: Java 21.0.13 no PATH e Java 17.0.21 em `JAVA_HOME` de build |
| Maven | Ausente inicialmente; instalado Maven 3.9.11 em espaço do usuário |
| Maven Wrapper | `./mvnw` com Maven 3.9.11, `only-script` e SHA-256 fixado |
| `timeout` | Disponível: GNU coreutils 9.10 em `/usr/bin/timeout` |
| Build | `mvn -q clean package` e `./mvnw -q clean package` concluídos com exit 0 |
| JAR | `target/ChallengeSBPO2025-1.0.jar` gerado |
| `pom.xml` | Inalterado; SHA-256 idêntico antes e depois |
| Execução | Smoke test do JAR com Java 17 e Java 21, exit 0 |

---

## 2. Versões registradas

### 2.1 Sistema operacional

```text
Fedora Linux 44
Linux fedora 7.3.3-200.fc44.x86_64 #1 SMP PREEMPT_DYNAMIC Fri Nov  6 20:34:09 UTC 2026 x86_64 GNU/Linux
```

### 2.2 Java padrão do PATH

```text
$ java -version
openjdk version "21.0.13" 2026-10-20 LTS
OpenJDK Runtime Environment Temurin-21.0.13+9 (build 21.0.13+9-LTS)
OpenJDK 64-Bit Server VM Temurin-21.0.13+9 (build 21.0.13+9-LTS, mixed mode, sharing)

$ javac -version
javac 21.0.13
```

Caminho: `/usr/lib/jvm/java-21-temurin-jdk/bin/java`.
`JAVA_HOME` padrão: `/usr/lib/jvm/java-21-temurin-jdk`.

### 2.3 Java 17 usado no build

```text
$ /usr/lib/jvm/java-17-temurin-jdk/bin/java -version
openjdk version "17.0.21" 2026-10-20
OpenJDK Runtime Environment Temurin-17.0.21+9 (build 17.0.21+9)
OpenJDK 64-Bit Server VM Temurin-17.0.21+9 (build 17.0.21+9, mixed mode, sharing)

$ /usr/lib/jvm/java-17-temurin-jdk/bin/javac -version
javac 17.0.21
```

Caminho: `/usr/lib/jvm/java-17-temurin-jdk`.

O `pom.xml` declara `maven.compiler.source=17` e `maven.compiler.target=17`.
Por isso, o build de referência usa o JDK 17, embora o Java 21 também seja
compatível com o bytecode gerado.

### 2.4 Maven

```text
$ mvn -version
Apache Maven 3.9.11 (3e54c93a704957b63ee3494413a2b544fd3d825b)
Maven home: /home/ed_dferreira/.local/opt/apache-maven-3.9.11
Java version: 21.0.13, vendor: Eclipse Adoptium, runtime: /usr/lib/jvm/java-21-temurin-jdk
Default locale: pt_BR, platform encoding: UTF-8
OS name: "linux", version: "7.3.3-200.fc44.x86_64", arch: "amd64", family: "unix"
```

Com o JDK 17 fixado para o build:

```text
$ JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk mvn -version
Apache Maven 3.9.11 (3e54c93a704957b63ee3494413a2b544fd3d825b)
Maven home: /home/ed_dferreira/.local/opt/apache-maven-3.9.11
Java version: 17.0.21, vendor: Eclipse Adoptium, runtime: /usr/lib/jvm/java-17-temurin-jdk
Default locale: pt_BR, platform encoding: UTF-8
OS name: "linux", version: "7.3.3-200.fc44.x86_64", arch: "amd64", family: "unix"
```

### 2.5 `timeout`

```text
$ command -v timeout
/usr/bin/timeout

$ timeout --version
timeout (GNU coreutils) 9.10
```

O `run_challenge.py` usa `timeout` no Linux e `gtimeout` no macOS.

---

## 3. Instalação do Maven

O Maven não estava instalado:

```text
$ mvn -version
/bin/bash: linha 1: mvn: comando não encontrado
```

Não havia `sudo` sem senha, então a instalação foi feita em espaço do usuário,
sem alterar o sistema e sem tocar no repositório.

### 3.1 Origem e integridade

| Item | Valor |
| --- | --- |
| Versão | Apache Maven 3.9.11 |
| URL | `https://archive.apache.org/dist/maven/maven-3/3.9.11/binaries/apache-maven-3.9.11-bin.tar.gz` |
| Tamanho | 9.160.848 bytes |
| SHA-512 esperado | `bcfe4fe305c962ace56ac7b5fc7a08b87d5abd8b7e89027ab251069faebee516b0ded8961445d6d91ec1985dfe30f8153268843c89aa392733d1a3ec956c9978` |
| SHA-512 calculado | idêntico ao esperado |
| Destino | `/home/ed_dferreira/.local/opt/apache-maven-3.9.11` |
| Executável | `/home/ed_dferreira/.local/bin/mvn` (symlink) |

O arquivo `.sha512` do Apache contém apenas o hash, sem nome de arquivo; a
verificação foi feita comparando o hash calculado com o conteúdo do arquivo.

### 3.2 Comandos executados

```bash
mkdir -p ~/.local/opt
cd /tmp/opencode/maven-install
curl -fsSL --retry 3 -O \
  https://archive.apache.org/dist/maven/maven-3/3.9.11/binaries/apache-maven-3.9.11-bin.tar.gz
curl -fsSL --retry 3 -O \
  https://archive.apache.org/dist/maven/maven-3/3.9.11/binaries/apache-maven-3.9.11-bin.tar.gz.sha512

esperado="$(tr -d '[:space:]' < apache-maven-3.9.11-bin.tar.gz.sha512)"
calculado="$(sha512sum apache-maven-3.9.11-bin.tar.gz | awk '{print $1}')"
test "$esperado" = "$calculado"

tar -xzf apache-maven-3.9.11-bin.tar.gz -C ~/.local/opt
ln -sfn ~/.local/opt/apache-maven-3.9.11/bin/mvn ~/.local/bin/mvn
ln -sfn ~/.local/opt/apache-maven-3.9.11/bin/mvnDebug ~/.local/bin/mvnDebug
```

`~/.local/bin` já estava no `PATH`, então o comando `mvn` passou a ser
encontrado sem alterar `~/.bashrc`. Em outra máquina, instalar Maven 3.9.11 ou
superior e garantir que `mvn` esteja no `PATH`.

### 3.3 Maven Wrapper no repositório

Para o build não depender do Maven global, o repositório inclui o Maven
Wrapper. Ele foi gerado com o plugin oficial 3.3.4 e fixa o Maven 3.9.11:

| Arquivo | Função |
| --- | --- |
| `mvnw` | Script Linux/macOS; executável |
| `mvnw.cmd` | Script Windows |
| `.mvn/wrapper/maven-wrapper.properties` | Versão, URL e checksum da distribuição |

Conteúdo de `.mvn/wrapper/maven-wrapper.properties`:

```properties
wrapperVersion=3.3.4
distributionType=only-script
distributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip
distributionSha256Sum=0d7125e8c91097b36edb990ea5934e6c68b4440eef4ea96510a0f6815e7eeadb
```

Detalhes:

- `distributionType=only-script` baixa a distribuição do Maven diretamente e
  **não** versiona `maven-wrapper.jar`.
- O SHA-256 da distribuição está fixado; o script valida o download.
- O primeiro `./mvnw` baixa o Maven para
  `~/.m2/wrapper/dists/apache-maven-3.9.11/`; execuções seguintes usam o cache.
- O wrapper foi executado com Java 17 (build completo) e Java 21
  (`./mvnw -version`).
- O `pom.xml` não foi alterado para adicionar o wrapper.

Comando usado para gerar:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk mvn wrapper:wrapper -Dmaven=3.9.11
```

> O `run_challenge.py` continua chamando `mvn` diretamente. O wrapper é o
> caminho recomendado para build manual e CI; para usar o runner oficial,
> mantenha o Maven no `PATH` ou execute o JAR manualmente após `./mvnw`.

---

## 4. Build

### 4.1 Integridade do `pom.xml`

```text
$ sha256sum pom.xml
43dd71eef090769c4fc8f5120c7178bdc63985bf874bfb61db8b24e85fd98e9a  pom.xml
```

O mesmo hash foi obtido depois do build. `git diff --exit-code -- pom.xml`
retornou 0 antes e depois da compilação.

### 4.2 Comando e resultado

```bash
cd /home/ed_dferreira/Code/Github/APA-Trabalho_Final
JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk ./mvnw -q clean package
```

Alternativa com Maven global:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk mvn -q clean package
```

| Execução | Tempo | Resultado |
| --- | ---: | --- |
| Primeiro build com `mvn` (repositório Maven frio) | 8,08 s | exit 0 |
| Segundo build com `mvn` (cache aquecido) | 3,66 s | exit 0 |
| Build com `./mvnw` (Java 17) | 3,59 s | exit 0 |
| Build com `./mvnw` em ambiente limpo, sem `~/.local/bin` | 3,51 s | exit 0 |

O `-q` suprime a saída normal; o exit code 0 e a presença do JAR confirmam o
sucesso. O teste em ambiente limpo usou `PATH=/usr/local/bin:/usr/bin:/bin`,
sem o Maven global, comprovando que o wrapper é autossuficiente.

### 4.3 Artefato gerado

```text
target/ChallengeSBPO2025-1.0.jar          684.367 bytes
target/original-ChallengeSBPO2025-1.0.jar  11.537 bytes
```

O JAR principal é o artefato exigido pelo desafio:

```text
$ ls -l target/ChallengeSBPO2025-1.0.jar
-rw-r--r--. 1 ed_dferreira ed_dferreira 684367 ... target/ChallengeSBPO2025-1.0.jar
```

Hashes observados em builds limpos do mesmo código:

```text
d859747210cf642765556d487e208d0cb3f15e3f4115bf955854fb5c85eb1aba  # mvn, 1º build
3f7b5b7b24a967792e08ec61bb84c2e3397412317bf8f2aad762d9f464e40cb9  # mvn, 2º build
e3cc03a62196ff916a90075729ce46c7323ca8cc0ca3f84c0ed41fd7a99498a1  # ./mvnw
```

Todos geraram o mesmo nome, tamanho, classes e bytecode, mas o hash variou por
metadados de tempo do JAR; o `pom.xml` não define
`project.build.outputTimestamp`. Portanto, a repetibilidade verificada é de
**comando e artefato**, não bit-a-bit. Alterar o POM para build bit-a-bit não
faz parte desta onda.

### 4.4 Conteúdo e bytecode

Manifesto:

```text
Manifest-Version: 1.0
Created-By: Maven JAR Plugin 3.4.2
Build-Jdk-Spec: 17
Class-Path: lib/commons-lang3-3.17.0.jar
Main-Class: org.sbpo2025.challenge.Challenge
```

Classes principais presentes:

```text
org/sbpo2025/challenge/Challenge.class
org/sbpo2025/challenge/ChallengeSolver.class
org/sbpo2025/challenge/ChallengeSolution.class
org/apache/commons/lang3/time/StopWatch.class
```

O `commons-lang3` foi incluído pelo `maven-shade-plugin`, então o JAR executa
sem depender de um diretório `lib/` externo.

Versão do bytecode:

```text
$ javap -verbose -classpath target/ChallengeSBPO2025-1.0.jar \
    org.sbpo2025.challenge.Challenge | grep 'major version'
  major version: 61
```

`major version 61` corresponde a Java 17.

---

## 5. Execução

### 5.1 Smoke test com Java 17

```bash
rm -f /tmp/opencode/smoke_saida.txt
timeout 30s java -jar target/ChallengeSBPO2025-1.0.jar \
  datasets/a/instance_0002.txt /tmp/opencode/smoke_saida.txt
```

Resultado:

```text
EXIT=0
stderr: Solution not found
arquivo de saída: não criado
```

O `ChallengeSolver.solve` ainda retorna `null` nesta etapa, portanto
`Challenge.writeOutput` imprime `Solution not found` e não cria o arquivo. Isso
é o comportamento esperado do framework atual, não uma falha de build ou de
ambiente. A validação de soluções reais ocorrerá quando o `core/` for ligado ao
solver.

### 5.2 Smoke test com Java 21

```bash
timeout 30s java -jar target/ChallengeSBPO2025-1.0.jar \
  datasets/a/instance_0002.txt /tmp/opencode/smoke21_saida.txt
```

Resultado: `EXIT=0`, mesma mensagem `Solution not found`. O bytecode Java 17
executa no Java 21.

### 5.3 Uso sem argumentos

```bash
java -jar target/ChallengeSBPO2025-1.0.jar
```

Resultado:

```text
Usage: java -jar target/ChallengeSBPO2025-1.0.jar <inputFilePath> <outputFilePath>
EXIT=0
```

---

## 6. Receita reproduzível

Em um shell novo:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk

cd /home/ed_dferreira/Code/Github/APA-Trabalho_Final
./mvnw -version
./mvnw -q clean package

test -f target/ChallengeSBPO2025-1.0.jar
java -jar target/ChallengeSBPO2025-1.0.jar
```

Alternativa com Maven global: substituir `./mvnw` por `mvn` e garantir que
`$HOME/.local/bin` esteja no `PATH`.

Observações:

- O primeiro `./mvnw` baixa o Maven 3.9.11 para `~/.m2/wrapper/dists` e valida o
  SHA-256 fixado; precisa de rede na primeira execução.
- O primeiro build também baixa dependências e plugins para
  `~/.m2/repository`; builds seguintes usam o cache.
- `./mvnw -q clean package` remove `target/` antes de reconstruir.
- `target/` está no `.gitignore`; o build não adiciona artefatos ao Git.
- Não é necessário alterar `pom.xml`, dependências ou versão de Java.
- O `run_challenge.py` chama `mvn` diretamente; para usá-lo, mantenha o Maven
  global no `PATH`. Para rodar apenas o JAR, use o comando `java -jar` acima.

---

## 7. Critérios de aceite da Onda 003

- [x] `java -version` registrado.
- [x] `mvn -version` registrado, com Java 21 padrão e Java 17 de build.
- [x] Maven instalado por estar ausente.
- [x] `timeout` confirmado em `/usr/bin/timeout`.
- [x] `mvn -q clean package` executado com exit 0.
- [x] `target/ChallengeSBPO2025-1.0.jar` gerado.
- [x] `pom.xml` inalterado (SHA-256 antes e depois).
- [x] Maven Wrapper adicionado: `mvnw`, `mvnw.cmd` e `.mvn/wrapper/maven-wrapper.properties`.
- [x] `./mvnw -q clean package` funciona sem Maven global.
- [x] JAR executado com Java 17 e Java 21.
- [x] Nenhum arquivo Java alterado; apenas scripts de build foram adicionados.
