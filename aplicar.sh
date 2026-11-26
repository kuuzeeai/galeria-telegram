#!/data/data/com.termux/files/usr/bin/bash
# Uso: bash aplicar.sh   (desde la carpeta de tu repositorio)
set -e
ZIP="${1:-$HOME/storage/downloads/galeria-mejoras.zip}"
[ -d .git ] || { echo "Entra primero a la carpeta del repo (cd galeria-telegram)"; exit 1; }
[ -f "$ZIP" ] || { echo "No encuentro $ZIP"; exit 1; }
unzip -o "$ZIP" -x aplicar.sh
git add -A
git commit -m "Respaldo de favoritos/albumes, agrupar por dia, barra de tiempo, atras predictivo, tema oscuro, release ligero y codigo ordenado"
git push
