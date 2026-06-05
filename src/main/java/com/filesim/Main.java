package com.filesim;

import com.filesim.shell.Shell;


public class Main {

    public static void main(String[] args) {
        String fsFile = (args.length > 0) ? args[0] : "filesystem.fs";

        System.out.println("[FS-SIM] Arquivo de sistema de arquivos: " + fsFile);

        FileSystemSimulator simulator = new FileSystemSimulator(fsFile);
        Shell shell = new Shell(simulator);
        shell.run();
    }
}
