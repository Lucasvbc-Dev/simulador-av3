#!/bin/bash
# ─────────────────────────────────────────────────
# Script de build do FS Simulator
# ─────────────────────────────────────────────────

set -e

SRC_DIR="src/main/java"
OUT_DIR="out"
JAR_NAME="fs-simulator.jar"
MAIN_CLASS="com.filesim.Main"

echo "==> Limpando output anterior..."
rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

echo "==> Compilando fontes Java..."
find "$SRC_DIR" -name "*.java" > sources.txt
javac -d "$OUT_DIR" @sources.txt
rm sources.txt

echo "==> Criando MANIFEST..."
mkdir -p "$OUT_DIR/META-INF"
cat > "$OUT_DIR/META-INF/MANIFEST.MF" << EOF
Manifest-Version: 1.0
Main-Class: $MAIN_CLASS
EOF

echo "==> Empacotando JAR..."
cd "$OUT_DIR"
jar cfm "../$JAR_NAME" META-INF/MANIFEST.MF .
cd ..

echo ""
echo "✔ Build concluído: $JAR_NAME"
echo ""
echo "Para executar:"
echo "  java -jar $JAR_NAME [arquivo.fs]"
echo ""
