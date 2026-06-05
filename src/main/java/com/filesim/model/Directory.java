package com.filesim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;


public class Directory extends FileNode {

    private static final long serialVersionUID = 3L;

    private final List<FileNode> children;

    public Directory(String name, Directory parent) {
        super(name, parent);
        this.children = new ArrayList<>();
    }

    @Override
    public boolean isDirectory() {
        return true;
    }

    @Override
    public long getSize() {
        return children.stream().mapToLong(FileNode::getSize).sum();
    }


    public void addChild(FileNode node) {
        if (findChild(node.getName()).isPresent()) {
            throw new IllegalArgumentException("Já existe um item chamado '" + node.getName() + "' neste diretório.");
        }
        children.add(node);
        node.setParent(this);
        touch();
    }

    public boolean removeChild(String name) {
        boolean removed = children.removeIf(n -> n.getName().equals(name));
        if (removed) touch();
        return removed;
    }

    public Optional<FileNode> findChild(String name) {
        return children.stream()
                .filter(n -> n.getName().equals(name))
                .findFirst();
    }

    public Optional<File> findFile(String name) {
        return children.stream()
                .filter(n -> !n.isDirectory() && n.getName().equals(name))
                .map(n -> (File) n)
                .findFirst();
    }

    public Optional<Directory> findDirectory(String name) {
        return children.stream()
                .filter(n -> n.isDirectory() && n.getName().equals(name))
                .map(n -> (Directory) n)
                .findFirst();
    }

    public List<FileNode> getChildren() {
        return Collections.unmodifiableList(children);
    }

    public List<File> getFiles() {
        return children.stream()
                .filter(n -> !n.isDirectory())
                .map(n -> (File) n)
                .collect(java.util.stream.Collectors.toList());
    }

    public List<Directory> getSubDirectories() {
        return children.stream()
                .filter(FileNode::isDirectory)
                .map(n -> (Directory) n)
                .collect(java.util.stream.Collectors.toList());
    }

    public boolean isEmpty() {
        return children.isEmpty();
    }

    public int childCount() {
        return children.size();
    }


    public Directory deepCopy(String newName, Directory newParent) {
        Directory copy = new Directory(newName, newParent);
        for (FileNode child : children) {
            if (child.isDirectory()) {
                Directory subCopy = ((Directory) child).deepCopy(child.getName(), copy);
                copy.children.add(subCopy);
            } else {
                File fileCopy = ((File) child).deepCopy(child.getName(), copy);
                copy.children.add(fileCopy);
            }
        }
        return copy;
    }

    @Override
    public String toString() {
        return String.format("[D] %-30s %3d item(s)    %s", name, children.size(), modifiedAt.toLocalDate());
    }
}
