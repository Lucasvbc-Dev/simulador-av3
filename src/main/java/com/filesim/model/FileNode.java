package com.filesim.model;

import java.io.Serializable;
import java.time.LocalDateTime;


public abstract class FileNode implements Serializable {

    private static final long serialVersionUID = 1L;

    protected String name;
    protected Directory parent;
    protected LocalDateTime createdAt;
    protected LocalDateTime modifiedAt;

    public FileNode(String name, Directory parent) {
        this.name = name;
        this.parent = parent;
        this.createdAt = LocalDateTime.now();
        this.modifiedAt = LocalDateTime.now();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        this.modifiedAt = LocalDateTime.now();
    }

    public Directory getParent() {
        return parent;
    }

    public void setParent(Directory parent) {
        this.parent = parent;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getModifiedAt() {
        return modifiedAt;
    }

    public void touch() {
        this.modifiedAt = LocalDateTime.now();
    }


    public String getAbsolutePath() {
        if (parent == null) {
            return "/";
        }
        String parentPath = parent.getAbsolutePath();
        if (parentPath.equals("/")) {
            return "/" + name;
        }
        return parentPath + "/" + name;
    }

    public abstract boolean isDirectory();

    public abstract long getSize();

    @Override
    public String toString() {
        return name;
    }
}
