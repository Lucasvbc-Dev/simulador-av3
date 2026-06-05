package com.filesim.shell;

import com.filesim.FileSystemSimulator;
import com.filesim.model.File;

import java.util.Arrays;
import java.util.Scanner;

public class Shell {

    private static final String PROMPT_COLOR  = "\u001B[36m";  // ciano
    private static final String SUCCESS_COLOR = "\u001B[32m";  // verde
    private static final String ERROR_COLOR   = "\u001B[31m";  // vermelho
    private static final String INFO_COLOR    = "\u001B[33m";  // amarelo
    private static final String RESET         = "\u001B[0m";

    private final FileSystemSimulator fs;
    private final Scanner scanner;
    private boolean running;

    public Shell(FileSystemSimulator fs) {
        this.fs = fs;
        this.scanner = new Scanner(System.in);
        this.running = true;
    }

    public void run() {
        printBanner();
        while (running) {
            System.out.print(PROMPT_COLOR + fs.getCurrentDirectory().getAbsolutePath() + " $ " + RESET);
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;
            processCommand(line);
        }
    }


    private void processCommand(String line) {
        String[] tokens = tokenize(line);
        if (tokens.length == 0) return;

        String cmd = tokens[0].toLowerCase();
        String[] args = Arrays.copyOfRange(tokens, 1, tokens.length);

        try {
            switch (cmd) {
                case "ls"            -> cmdLs(args);
                case "tree"          -> cmdTree(args);
                case "cd"            -> cmdCd(args);
                case "pwd"           -> cmdPwd();
                case "mkdir"         -> cmdMkdir(args);
                case "rmdir"         -> cmdRmdir(args);
                case "mvdir"         -> cmdMvdir(args);
                case "cpdir"         -> cmdCpdir(args);
                case "touch"         -> cmdTouch(args);
                case "write"         -> cmdWrite(args);
                case "cat"           -> cmdCat(args);
                case "rm"            -> cmdRm(args);
                case "mv"            -> cmdMv(args);
                case "cp"            -> cmdCp(args);
                case "journal"       -> cmdJournal();
                case "clear-journal" -> cmdClearJournal();
                case "help"          -> cmdHelp();
                case "exit", "quit"  -> cmdExit();
                default              -> error("Comando desconhecido: '" + cmd + "'. Digite 'help' para ajuda.");
            }
        } catch (Exception e) {
            error(e.getMessage());
        }
    }


    private void cmdLs(String[] args) {
        String path = args.length > 0 ? args[0] : null;
        fs.list(path, true);
    }

    private void cmdTree(String[] args) {
        String path = args.length > 0 ? args[0] : null;
        fs.tree(path, "", true);
    }

    private void cmdCd(String[] args) {
        requireArgs(args, 1, "cd <caminho>");
        fs.changeDirectory(args[0]);
    }

    private void cmdPwd() {
        info(fs.getCurrentDirectory().getAbsolutePath());
    }

    private void cmdMkdir(String[] args) {
        requireArgs(args, 1, "mkdir <nome>");
        fs.createDirectory(args[0]);
        success("Diretório criado: " + args[0]);
    }

    private void cmdRmdir(String[] args) {
        requireArgs(args, 1, "rmdir <nome> [-f]");
        boolean force = args.length > 1 && args[1].equals("-f");
        fs.deleteDirectory(args[0], force);
        success("Diretório removido: " + args[0]);
    }

    private void cmdMvdir(String[] args) {
        requireArgs(args, 2, "mvdir <caminho> <novo-nome>");
        fs.renameDirectory(args[0], args[1]);
        success("Diretório renomeado para: " + args[1]);
    }

    private void cmdCpdir(String[] args) {
        requireArgs(args, 2, "cpdir <origem> <destino>");
        fs.copyDirectory(args[0], args[1]);
        success("Diretório copiado para: " + args[1]);
    }

    private void cmdTouch(String[] args) {
        requireArgs(args, 1, "touch <nome>");
        File f = fs.createFile(args[0], "");
        success("Arquivo criado: " + f.getAbsolutePath());
    }

    private void cmdWrite(String[] args) {
        requireArgs(args, 2, "write <nome> <conteúdo>");
        String content = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

        try {
            fs.writeFile(args[0], content);
            success("Arquivo atualizado: " + args[0]);
        } catch (IllegalArgumentException e) {
            File f = fs.createFile(args[0], content);
            success("Arquivo criado: " + f.getAbsolutePath());
        }
    }

    private void cmdCat(String[] args) {
        requireArgs(args, 1, "cat <nome>");
        var node = fs.resolve(args[0]);
        if (node.isEmpty() || node.get().isDirectory()) {
            throw new IllegalArgumentException("Arquivo não encontrado: " + args[0]);
        }
        com.filesim.model.File file = (com.filesim.model.File) node.get();
        System.out.println("\n── " + file.getAbsolutePath() + " ──────────────────────");
        System.out.println(file.getContent().isEmpty() ? "(arquivo vazio)" : file.getContent());
        System.out.println("──────────────────────────────────────────────────\n");
    }

    private void cmdRm(String[] args) {
        requireArgs(args, 1, "rm <nome>");
        fs.deleteFile(args[0]);
        success("Arquivo removido: " + args[0]);
    }

    private void cmdMv(String[] args) {
        requireArgs(args, 2, "mv <caminho> <novo-nome>");
        fs.renameFile(args[0], args[1]);
        success("Arquivo renomeado para: " + args[1]);
    }

    private void cmdCp(String[] args) {
        requireArgs(args, 2, "cp <origem> <destino>");
        File copy = fs.copyFile(args[0], args[1]);
        success("Arquivo copiado para: " + copy.getAbsolutePath());
    }

    private void cmdJournal() {
        System.out.println("\n  === JOURNAL DE OPERAÇÕES ===");
        fs.getJournal().printAll();
    }

    private void cmdClearJournal() {
        fs.getJournal().clear();
        success("Journal limpo.");
    }

    private void cmdExit() {
        System.out.println(INFO_COLOR + "\n  Salvando e encerrando... Até logo!\n" + RESET);
        fs.save();
        running = false;
    }

    private void cmdHelp() {
        System.out.println(INFO_COLOR + """

  ╔══════════════════════════════════════════════════════════════════╗
  ║           SIMULADOR DE SISTEMA DE ARQUIVOS — AJUDA              ║
  ╠═════════════════════════╦════════════════════════════════════════╣
  ║ ARQUIVOS                ║ DIRETÓRIOS                             ║
  ╠═════════════════════════╬════════════════════════════════════════╣
  ║ touch <arq>             ║ mkdir <dir>                            ║
  ║ write <arq> <texto>     ║ rmdir <dir> [-f]   (-f = recursivo)   ║
  ║ cat <arq>               ║ mvdir <dir> <novo>                     ║
  ║ rm <arq>                ║ cpdir <src> <dst>                      ║
  ║ mv <arq> <novo>         ║                                        ║
  ║ cp <src> <dst>          ║                                        ║
  ╠═════════════════════════╩════════════════════════════════════════╣
  ║ NAVEGAÇÃO                                                        ║
  ║  cd <caminho>   pwd   ls [caminho]   tree [caminho]              ║
  ╠══════════════════════════════════════════════════════════════════╣
  ║ JOURNAL                                                          ║
  ║  journal         clear-journal                                   ║
  ╠══════════════════════════════════════════════════════════════════╣
  ║  help    exit / quit                                             ║
  ╚══════════════════════════════════════════════════════════════════╝
  """ + RESET);
    }


    private void success(String msg) {
        System.out.println(SUCCESS_COLOR + "  ✔ " + msg + RESET);
    }

    private void error(String msg) {
        System.out.println(ERROR_COLOR + "  ✘ Erro: " + msg + RESET);
    }

    private void info(String msg) {
        System.out.println(INFO_COLOR + "  " + msg + RESET);
    }

    private void requireArgs(String[] args, int n, String usage) {
        if (args.length < n) {
            throw new IllegalArgumentException("Uso: " + usage);
        }
    }


    private String[] tokenize(String line) {
        java.util.List<String> tokens = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuote = false;

        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuote = !inQuote;
            } else if (c == ' ' && !inQuote) {
                if (!cur.isEmpty()) {
                    tokens.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (!cur.isEmpty()) tokens.add(cur.toString());
        return tokens.toArray(new String[0]);
    }


    private void printBanner() {
        System.out.println(INFO_COLOR + """
  
  ███████╗███████╗    ███████╗██╗███╗   ███╗
  ██╔════╝██╔════╝    ██╔════╝██║████╗ ████║
  █████╗  ███████╗    ███████╗██║██╔████╔██║
  ██╔══╝  ╚════██║    ╚════██║██║██║╚██╔╝██║
  ██║     ███████║    ███████║██║██║ ╚═╝ ██║
  ╚═╝     ╚══════╝    ╚══════╝╚═╝╚═╝     ╚═╝
  
  Simulador de Sistema de Arquivos com Journaling (WAL)
  Digite 'help' para ver os comandos disponíveis.
  """ + RESET);
    }
}
