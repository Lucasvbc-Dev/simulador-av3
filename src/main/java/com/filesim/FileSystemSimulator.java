package com.filesim;

import com.filesim.journal.Journal;
import com.filesim.journal.JournalEntry;
import com.filesim.journal.JournalEntry.OperationType;
import com.filesim.model.Directory;
import com.filesim.model.File;
import com.filesim.model.FileNode;

import java.io.*;
import java.nio.file.*;
import java.util.Optional;

public class FileSystemSimulator {


    private final String fsFilePath;
    private final Journal journal;


    private Directory root;
    private Directory currentDirectory;


    public FileSystemSimulator(String fsFilePath) {
        this.fsFilePath = fsFilePath;
        this.journal = new Journal(fsFilePath);
        loadOrCreate();
    }


    private void loadOrCreate() {
        Path p = Paths.get(fsFilePath);
        if (Files.exists(p)) {
            try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(fsFilePath))) {
                root = (Directory) ois.readObject();
                System.out.println("[FS] Sistema de arquivos carregado: " + fsFilePath);
            } catch (Exception e) {
                System.err.println("[FS] Falha ao carregar — criando novo sistema de arquivos.");
                createFreshRoot();
            }
        } else {
            createFreshRoot();
            System.out.println("[FS] Novo sistema de arquivos criado: " + fsFilePath);
        }
        currentDirectory = root;

        recoverPending();
    }

    private void createFreshRoot() {
        root = new Directory("", null); // raiz sem nome → caminho "/"
    }

    public void save() {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(fsFilePath))) {
            oos.writeObject(root);
        } catch (IOException e) {
            throw new RuntimeException("[FS] Erro ao salvar sistema de arquivos: " + e.getMessage(), e);
        }
    }

    private void recoverPending() {
        for (JournalEntry e : journal.getPendingEntries()) {
            System.out.println("[JOURNAL] Recuperando entrada órfã #" + e.getId() + " → ABORTED");
            journal.abort(e);
        }
    }


    public Directory getRoot()             { return root; }
    public Directory getCurrentDirectory() { return currentDirectory; }
    public Journal   getJournal()          { return journal; }


    public Optional<FileNode> resolve(String path) {
        if (path == null || path.isEmpty()) return Optional.of(currentDirectory);
        if (path.equals("/")) return Optional.of(root);

        Directory base = path.startsWith("/") ? root : currentDirectory;
        String[] parts = path.replaceAll("^/+", "").split("/");

        FileNode current = base;
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (current instanceof Directory dir && dir.getParent() != null) {
                    current = dir.getParent();
                }
                continue;
            }
            if (!(current instanceof Directory dir)) return Optional.empty();
            Optional<FileNode> child = dir.findChild(part);
            if (child.isEmpty()) return Optional.empty();
            current = child.get();
        }
        return Optional.of(current);
    }

    public Directory resolveDirectory(String path) {
        return resolve(path)
                .filter(FileNode::isDirectory)
                .map(n -> (Directory) n)
                .orElseThrow(() -> new IllegalArgumentException("Diretório não encontrado: " + path));
    }

    public void changeDirectory(String path) {
        currentDirectory = resolveDirectory(path);
    }


    public File createFile(String path, String content) {
        String[] parts = splitParentAndName(path);
        String parentPath = parts[0];
        String name       = parts[1];

        Directory parent = parentPath.isEmpty() ? currentDirectory : resolveDirectory(parentPath);
        String fullPath = parent.getAbsolutePath().equals("/")
                ? "/" + name : parent.getAbsolutePath() + "/" + name;

        JournalEntry entry = journal.begin(OperationType.CREATE_FILE, fullPath, null, content);
        try {
            File file = new File(name, parent, content);
            parent.addChild(file);
            save();
            journal.commit(entry);
            return file;
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public void writeFile(String path, String content) {
        File file = resolveFile(path);
        String oldContent = file.getContent();
        JournalEntry entry = journal.begin(OperationType.WRITE_FILE, file.getAbsolutePath(), null, oldContent);
        try {
            file.setContent(content);
            save();
            journal.commit(entry);
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public File copyFile(String srcPath, String dstPath) {
        File src = resolveFile(srcPath);

        String[] parts = splitParentAndName(dstPath);
        String dstParentPath = parts[0];
        String dstName       = parts[1].isEmpty() ? src.getName() : parts[1];

        Directory dstParent = dstParentPath.isEmpty() ? currentDirectory : resolveDirectory(dstParentPath);
        String dstFullPath = dstParent.getAbsolutePath().equals("/")
                ? "/" + dstName : dstParent.getAbsolutePath() + "/" + dstName;

        JournalEntry entry = journal.begin(OperationType.COPY_FILE, src.getAbsolutePath(), dstFullPath, null);
        try {
            File copy = src.deepCopy(dstName, dstParent);
            dstParent.addChild(copy);
            save();
            journal.commit(entry);
            return copy;
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public void deleteFile(String path) {
        File file = resolveFile(path);
        Directory parent = file.getParent();
        String fullPath = file.getAbsolutePath();

        JournalEntry entry = journal.begin(OperationType.DELETE_FILE, fullPath, null, file.getContent());
        try {
            parent.removeChild(file.getName());
            save();
            journal.commit(entry);
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public void renameFile(String path, String newName) {
        File file = resolveFile(path);
        String oldPath = file.getAbsolutePath();

        JournalEntry entry = journal.begin(OperationType.RENAME_FILE, oldPath, newName, null);
        try {
            file.setName(newName);
            save();
            journal.commit(entry);
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }


    public Directory createDirectory(String path) {
        String[] parts = splitParentAndName(path);
        String parentPath = parts[0];
        String name       = parts[1];

        Directory parent = parentPath.isEmpty() ? currentDirectory : resolveDirectory(parentPath);
        String fullPath = parent.getAbsolutePath().equals("/")
                ? "/" + name : parent.getAbsolutePath() + "/" + name;

        JournalEntry entry = journal.begin(OperationType.CREATE_DIR, fullPath, null, null);
        try {
            Directory dir = new Directory(name, parent);
            parent.addChild(dir);
            save();
            journal.commit(entry);
            return dir;
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public Directory copyDirectory(String srcPath, String dstPath) {
        Directory src = resolveDirectory(srcPath);

        String[] parts = splitParentAndName(dstPath);
        String dstParentPath = parts[0];
        String dstName       = parts[1].isEmpty() ? src.getName() : parts[1];

        Directory dstParent = dstParentPath.isEmpty() ? currentDirectory : resolveDirectory(dstParentPath);
        String dstFullPath = dstParent.getAbsolutePath().equals("/")
                ? "/" + dstName : dstParent.getAbsolutePath() + "/" + dstName;

        JournalEntry entry = journal.begin(OperationType.COPY_DIR, src.getAbsolutePath(), dstFullPath, null);
        try {
            Directory copy = src.deepCopy(dstName, dstParent);
            dstParent.addChild(copy);
            save();
            journal.commit(entry);
            return copy;
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public void deleteDirectory(String path, boolean force) {
        Directory dir = resolveDirectory(path);

        if (!force && !dir.isEmpty()) {
            throw new IllegalStateException(
                    "Diretório não está vazio. Use 'rmdir -f' para forçar remoção recursiva.");
        }
        if (dir == root) throw new IllegalArgumentException("Não é possível apagar o diretório raiz.");
        if (dir == currentDirectory) throw new IllegalArgumentException(
                "Não é possível apagar o diretório atual. Navegue para outro diretório primeiro.");

        Directory parent = dir.getParent();
        String fullPath = dir.getAbsolutePath();

        JournalEntry entry = journal.begin(OperationType.DELETE_DIR, fullPath, null, null);
        try {
            parent.removeChild(dir.getName());
            save();
            journal.commit(entry);
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }

    public void renameDirectory(String path, String newName) {
        Directory dir = resolveDirectory(path);
        if (dir == root) throw new IllegalArgumentException("Não é possível renomear o diretório raiz.");

        String oldPath = dir.getAbsolutePath();
        JournalEntry entry = journal.begin(OperationType.RENAME_DIR, oldPath, newName, null);
        try {
            dir.setName(newName);
            save();
            journal.commit(entry);
        } catch (Exception e) {
            journal.abort(entry);
            throw e;
        }
    }


    public void list(String path, boolean showAll) {
        Directory dir = path == null || path.isEmpty()
                ? currentDirectory : resolveDirectory(path);

        System.out.println("\n  Diretório: " + dir.getAbsolutePath());
        System.out.println("  " + "─".repeat(65));

        if (dir.isEmpty()) {
            System.out.println("  (diretório vazio)");
        } else {
            for (FileNode child : dir.getChildren()) {
                if (child.isDirectory()) {
                    System.out.println("  " + child);
                }
            }
            for (FileNode child : dir.getChildren()) {
                if (!child.isDirectory()) {
                    System.out.println("  " + child);
                }
            }
        }
        System.out.printf("%n  Total: %d diretório(s), %d arquivo(s)  —  %d bytes%n",
                dir.getSubDirectories().size(),
                dir.getFiles().size(),
                dir.getSize());
        System.out.println();
    }

    public void tree(String path, String prefix, boolean isLast) {
        Directory dir = path == null || path.isEmpty()
                ? currentDirectory : resolveDirectory(path);
        printTree(dir, "", true);
    }

    private void printTree(Directory dir, String prefix, boolean isRoot) {
        String displayName = isRoot ? dir.getAbsolutePath() : dir.getName() + "/";
        System.out.println(prefix + displayName);

        var children = dir.getChildren();
        for (int i = 0; i < children.size(); i++) {
            FileNode child = children.get(i);
            boolean last = (i == children.size() - 1);
            String connector = last ? "└── " : "├── ";
            String childPrefix = prefix + (last ? "    " : "│   ");

            if (child.isDirectory()) {
                printTree((Directory) child, prefix + connector, false);
            } else {
                File f = (File) child;
                System.out.printf("%s%s%s  (%d bytes)%n",
                        prefix, connector, f.getName(), f.getSize());
            }
        }
    }


    private File resolveFile(String path) {
        return resolve(path)
                .filter(n -> !n.isDirectory())
                .map(n -> (File) n)
                .orElseThrow(() -> new IllegalArgumentException("Arquivo não encontrado: " + path));
    }


    private String[] splitParentAndName(String path) {
        if (path == null || path.isEmpty()) return new String[]{"", ""};
        int slash = path.lastIndexOf('/');
        if (slash == -1) return new String[]{"", path};
        String parent = path.substring(0, slash);
        String name   = path.substring(slash + 1);
        return new String[]{parent.isEmpty() ? "/" : parent, name};
    }
}
