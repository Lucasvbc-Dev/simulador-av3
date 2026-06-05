package com.filesim.model;


public class File extends FileNode {

    private static final long serialVersionUID = 2L;

    private String content;

    public File(String name, Directory parent) {
        super(name, parent);
        this.content = "";
    }

    public File(String name, Directory parent, String content) {
        super(name, parent);
        this.content = content != null ? content : "";
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content != null ? content : "";
        touch();
    }

    public void appendContent(String data) {
        this.content += data;
        touch();
    }

    @Override
    public boolean isDirectory() {
        return false;
    }

    @Override
    public long getSize() {
        return content.length();
    }


    public File deepCopy(String newName, Directory newParent) {
        return new File(newName, newParent, this.content);
    }

    @Override
    public String toString() {
        return String.format("[F] %-30s %6d bytes  %s", name, getSize(), modifiedAt.toLocalDate());
    }
}
