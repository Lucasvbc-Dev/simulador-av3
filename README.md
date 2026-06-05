# 🗂️ Simulador de Sistema de Arquivos com Journaling

> Trabalho acadêmico — Sistemas Operacionais  
> Linguagem: **Java 21** · Modo: **Shell interativo** · Persistência: **WAL Journaling**

---

## Sumário

1. [Introdução ao Sistema de Arquivos com Journaling](#1-introdução-ao-sistema-de-arquivos-com-journaling)
2. [Arquitetura do Simulador](#2-arquitetura-do-simulador)
3. [Implementação em Java](#3-implementação-em-java)
4. [Instalação e Funcionamento](#4-instalação-e-funcionamento)
5. [Referências](#5-referências)

---

## 1. Introdução ao Sistema de Arquivos com Journaling

### O que é um Sistema de Arquivos?

Um **sistema de arquivos** (File System) é o componente de um sistema operacional responsável por organizar, armazenar e recuperar dados em dispositivos de armazenamento (HDs, SSDs, pendrives, etc.). Ele define como os dados são organizados em estruturas lógicas — **arquivos** e **diretórios** — e mapeia essas estruturas para blocos físicos no dispositivo.

**Importância:**
- Abstrai a complexidade do hardware de armazenamento para aplicações e usuários
- Garante organização e acesso eficiente aos dados
- Controla permissões e integridade dos dados
- Permite que múltiplos processos acessem dados simultaneamente com segurança

Exemplos reais de sistemas de arquivos: `ext4` e `btrfs` (Linux), `NTFS` e `FAT32` (Windows), `APFS` e `HFS+` (macOS).

### Journaling

**Journaling** é uma técnica de integridade de dados utilizada por sistemas de arquivos modernos para se recuperar de falhas (quedas de energia, travamentos, erros de hardware) sem corrompimento dos dados.

A ideia central é: **antes de executar qualquer operação no sistema de arquivos, registrá-la em um log (journal)**. Assim, se o sistema falhar no meio de uma operação, ao reiniciar ele consegue verificar o log e:

- Completar a operação (se ela estava quase concluída)
- Desfazê-la (rollback, se não havia sido confirmada)

#### Tipos de Journaling

| Tipo | Descrição | Exemplo |
|------|-----------|---------|
| **Write-Ahead Logging (WAL)** | A intenção de cada operação é gravada no log *antes* de ocorrer. Confirma-se após o sucesso. | `ext3`, `ext4` |
| **Log-Structured File System** | Todo o sistema de arquivos é um log sequencial. Escritas sempre ao final. | `LFS`, `F2FS` |
| **Copy-on-Write (CoW)** | Nunca sobrescreve dados existentes. Cria cópias e depois atualiza ponteiros atomicamente. | `btrfs`, `ZFS`, `APFS` |
| **Journaling de Metadados** | Registra apenas mudanças em metadados (inodes, diretórios), não nos dados em si. | Padrão do `ext4` |
| **Journaling Completo (Full)** | Registra metadados e dados. Mais seguro, porém mais lento. | `ext4` com `data=journal` |

**Este simulador implementa o modelo WAL**, que é o mais difundido na prática (usado pelo `ext4`, `PostgreSQL`, `SQLite`, entre outros).

#### Ciclo de vida de uma operação com WAL

```
  ┌─────────────┐    ┌─────────────┐    ┌──────────────────────┐
  │  OPERAÇÃO   │───▶│  JOURNAL    │───▶│  EXECUÇÃO REAL        │
  │  solicitada │    │  PENDING ✏️ │    │  (modifica a árvore)  │
  └─────────────┘    └─────────────┘    └──────────┬───────────┘
                                                    │
                            ┌───────────────────────┴────────────┐
                            │ Sucesso?                            │
                        Sim ▼                               Não ▼
                   ┌──────────────┐                   ┌──────────────┐
                   │  COMMITTED ✔ │                   │  ABORTED  ✘  │
                   └──────────────┘                   └──────────────┘
```

---

## 2. Arquitetura do Simulador

### Estrutura de Diretórios do Projeto

```
filesystem-simulator/
├── src/
│   └── main/java/com/filesim/
│       ├── Main.java                  ← Ponto de entrada
│       ├── FileSystemSimulator.java   ← Núcleo do simulador
│       ├── model/
│       │   ├── FileNode.java          ← Classe base abstrata
│       │   ├── File.java              ← Representa um arquivo
│       │   └── Directory.java         ← Representa um diretório
│       ├── journal/
│       │   ├── JournalEntry.java      ← Uma entrada do log
│       │   └── Journal.java           ← Gerenciador do WAL
│       └── shell/
│           └── Shell.java             ← Interface de linha de comando
├── build.sh                           ← Script de compilação
├── fs-simulator.jar                   ← JAR executável (após build)
└── README.md
```

### Estruturas de Dados

#### Árvore de diretórios (em memória)

O sistema de arquivos é representado como uma **árvore n-ária** de objetos Java:

```
  root (Directory)
  ├── documentos (Directory)
  │   ├── trabalho (Directory)
  │   │   └── relatorio.txt (File)
  │   └── readme.txt (File)
  └── fotos (Directory)
```

Cada nó herda de `FileNode` (serializable), que armazena:
- `name` — nome do item
- `parent` — referência ao diretório pai (ponteiro bidirecional)
- `createdAt`, `modifiedAt` — timestamps

#### Arquivos (`File`)

| Campo | Tipo | Descrição |
|-------|------|-----------|
| `name` | `String` | Nome do arquivo |
| `content` | `String` | Conteúdo (simulação de bytes) |
| `parent` | `Directory` | Diretório pai |
| `createdAt` | `LocalDateTime` | Data de criação |
| `modifiedAt` | `LocalDateTime` | Data de modificação |

#### Diretórios (`Directory`)

| Campo | Tipo | Descrição |
|-------|------|-----------|
| `name` | `String` | Nome do diretório |
| `children` | `List<FileNode>` | Filhos (arquivos e subdiretórios) |
| `parent` | `Directory` | Diretório pai (`null` para raiz) |

#### Persistência em disco

O estado completo da árvore é serializado em um arquivo binário `.fs` (serialização Java nativa). A cada operação bem-sucedida, o arquivo é reescrito.

### Journaling — Estrutura do Log

O journal é persistido em arquivo texto `.journal` (ex: `filesystem.fs.journal`), com **uma entrada por linha**, no formato:

```
<id>|<timestamp>|<status>|<operação>|<origem>|<destino>|<dados-extras>
```

**Exemplo real:**
```
1|2026-06-02 19:13:47.542|COMMITTED|CREATE_DIR|/documentos||
2|2026-06-02 19:13:47.578|COMMITTED|CREATE_DIR|/fotos||
5|2026-06-02 19:13:47.605|COMMITTED|CREATE_FILE|/documentos/readme.txt||Bem-vindo ao simulador
6|2026-06-02 19:13:47.611|COMMITTED|COPY_FILE|/documentos/readme.txt|/documentos/trabalho/copia-readme.txt|
```

**Status possíveis:**

| Status | Significado |
|--------|-------------|
| `PENDING` | Operação registrada, ainda não executada |
| `COMMITTED` | Operação executada com sucesso |
| `ABORTED` | Operação cancelada/falhou |

**Operações registradas:**

`CREATE_FILE` · `CREATE_DIR` · `DELETE_FILE` · `DELETE_DIR` · `RENAME_FILE` · `RENAME_DIR` · `COPY_FILE` · `COPY_DIR` · `WRITE_FILE`

---

## 3. Implementação em Java

### Classe `FileSystemSimulator`

Núcleo do sistema. Mantém a árvore em memória e expõe métodos para cada operação, todos com suporte a journaling:

```java
// Exemplo de método com WAL
public File copyFile(String srcPath, String dstPath) {
    File src = resolveFile(srcPath);
    // ...
    JournalEntry entry = journal.begin(OperationType.COPY_FILE, src.getAbsolutePath(), dstFullPath, null);
    try {
        File copy = src.deepCopy(dstName, dstParent);
        dstParent.addChild(copy);
        save();                    // persiste no .fs
        journal.commit(entry);     // marca COMMITTED no .journal
        return copy;
    } catch (Exception e) {
        journal.abort(entry);      // marca ABORTED em caso de falha
        throw e;
    }
}
```

**Métodos principais:**

| Método | Descrição |
|--------|-----------|
| `createFile(path, content)` | Cria arquivo com conteúdo |
| `writeFile(path, content)` | Sobrescreve conteúdo de arquivo |
| `copyFile(src, dst)` | Copia arquivo |
| `deleteFile(path)` | Remove arquivo |
| `renameFile(path, newName)` | Renomeia arquivo |
| `createDirectory(path)` | Cria diretório |
| `copyDirectory(src, dst)` | Copia diretório recursivamente |
| `deleteDirectory(path, force)` | Remove diretório (`force=true` remove recursivo) |
| `renameDirectory(path, newName)` | Renomeia diretório |
| `list(path, showAll)` | Lista conteúdo de diretório |
| `tree(path, ...)` | Exibe árvore de diretórios |
| `resolve(path)` | Resolve caminho para `FileNode` |
| `changeDirectory(path)` | Altera diretório corrente |

### Classe `FileNode` (abstrata)

```java
public abstract class FileNode implements Serializable {
    protected String name;
    protected Directory parent;
    protected LocalDateTime createdAt, modifiedAt;

    public abstract boolean isDirectory();
    public abstract long getSize();
    public String getAbsolutePath() { ... }
}
```

### Classe `File`

Estende `FileNode`. Armazena conteúdo como `String`. Implementa `deepCopy()` para operações de cópia.

### Classe `Directory`

Estende `FileNode`. Gerencia a lista de filhos (`List<FileNode>`). Métodos: `addChild`, `removeChild`, `findChild`, `findFile`, `findDirectory`, `deepCopy` (recursivo).

### Classe `Journal`

Gerencia o log WAL:

```java
public JournalEntry begin(OperationType op, String src, String dst, String extraData)
public void commit(JournalEntry entry)
public void abort(JournalEntry entry)
public List<JournalEntry> getPendingEntries()   // para recuperação de crash
```

Ao inicializar, verifica entradas `PENDING` e as marca como `ABORTED` (recuperação automática após crash).

### Classe `JournalEntry`

Representa uma única entrada do log com: `id`, `operation`, `sourcePath`, `destinationPath`, `extraData` (para rollback), `timestamp`, `status`.

### Classe `Shell`

Shell interativo com suporte a aspas (`"texto com espaços"`). Faz dispatch de comandos para o `FileSystemSimulator`.

---

## 4. Instalação e Funcionamento

### Pré-requisitos

| Requisito | Versão mínima |
|-----------|---------------|
| **Java JDK** | 21 ou superior |
| **Sistema Operacional** | Windows, Linux ou macOS |
| **Terminal** | Qualquer terminal com suporte a ANSI (recomendado) |

#### Verificar Java instalado

```bash
java -version
javac -version
```

Se não estiver instalado, baixe em: https://adoptium.net/

### Compilação

```bash
# Clone ou extraia o projeto
cd filesystem-simulator

# Linux / macOS
chmod +x build.sh
./build.sh

# Windows (PowerShell)
mkdir out
Get-ChildItem -Recurse -Filter "*.java" src | ForEach-Object { $_.FullName } > sources.txt
javac -d out @sources.txt
jar cfm fs-simulator.jar build-manifest.mf -C out .
```

Após o build, o arquivo `fs-simulator.jar` será gerado na raiz do projeto.

### Execução

```bash
# Usando arquivo padrão (filesystem.fs)
java -jar fs-simulator.jar

# Usando arquivo personalizado
java -jar fs-simulator.jar meu-sistema.fs
```

O simulador criará automaticamente os arquivos `.fs` e `.journal` no diretório atual.

### Comandos do Shell

```
ARQUIVOS
  touch <arq>              Cria arquivo vazio
  write <arq> <texto>      Cria ou sobrescreve arquivo com texto
  cat <arq>                Exibe conteúdo do arquivo
  rm <arq>                 Remove arquivo
  mv <arq> <novo-nome>     Renomeia arquivo
  cp <origem> <destino>    Copia arquivo

DIRETÓRIOS
  mkdir <dir>              Cria diretório
  rmdir <dir> [-f]         Remove diretório (-f = recursivo)
  mvdir <dir> <novo-nome>  Renomeia diretório
  cpdir <origem> <destino> Copia diretório recursivamente

NAVEGAÇÃO
  cd <caminho>             Muda diretório corrente
  pwd                      Exibe caminho atual
  ls [caminho]             Lista conteúdo do diretório
  tree [caminho]           Exibe árvore de diretórios

JOURNAL
  journal                  Exibe o log de todas as operações
  clear-journal            Limpa o journal

GERAL
  help                     Exibe esta ajuda
  exit / quit              Salva e encerra o simulador
```

### Exemplo de sessão completa

```
/ $ mkdir projetos
  ✔ Diretório criado: projetos

/ $ mkdir projetos/java
  ✔ Diretório criado: projetos/java

/ $ write projetos/java/Main.java "public class Main { }"
  ✔ Arquivo criado: /projetos/java/Main.java

/ $ cp projetos/java/Main.java projetos/java/Backup.java
  ✔ Arquivo copiado para: /projetos/java/Backup.java

/ $ mv projetos/java/Backup.java OldMain.java
  ✔ Arquivo renomeado para: OldMain.java

/ $ tree
/
└── projetos/
    └── java/
        ├── Main.java  (22 bytes)
        └── OldMain.java  (22 bytes)

/ $ journal
  === JOURNAL DE OPERAÇÕES ===
  ──────────────────────────────────────────────────────────
  #1  2026-06-02  ✔ COMMITTED  CREATE_DIR   /projetos
  #2  2026-06-02  ✔ COMMITTED  CREATE_DIR   /projetos/java
  #3  2026-06-02  ✔ COMMITTED  CREATE_FILE  /projetos/java/Main.java
  #4  2026-06-02  ✔ COMMITTED  COPY_FILE    /projetos/java/Main.java → /projetos/java/Backup.java
  #5  2026-06-02  ✔ COMMITTED  RENAME_FILE  /projetos/java/Backup.java → OldMain.java

/ $ exit
  Salvando e encerrando... Até logo!
```

### Arquivos gerados

| Arquivo | Descrição |
|---------|-----------|
| `filesystem.fs` | Estado completo do sistema de arquivos (serialização Java) |
| `filesystem.fs.journal` | Log WAL de todas as operações |

> O sistema de arquivos é **persistente**: ao reiniciar o simulador com o mesmo arquivo `.fs`, todo o conteúdo anterior é restaurado automaticamente.

---

## 5. Referências

- SILBERSCHATZ, A.; GALVIN, P. B.; GAGNE, G. **Operating System Concepts**. 10ª ed. Wiley, 2018.
- TANENBAUM, A. S. **Modern Operating Systems**. 4ª ed. Pearson, 2014.
- The Linux Kernel Documentation — *Filesystem Journalling*: https://www.kernel.org/doc/html/latest/filesystems/ext4/journal.html
- Oracle Java Documentation — *Java Serialization*: https://docs.oracle.com/en/java/
- SQLite WAL Documentation: https://www.sqlite.org/wal.html

---

> **Disciplina:** Sistemas Operacionais  
> **Linguagem:** Java 21  
> **Padrão de journaling:** Write-Ahead Logging (WAL)
