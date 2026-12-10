#!/bin/sh
# Compile the Java backend and start FindIt Campus (macOS / Linux)
cd "$(dirname "$0")"
mkdir -p out
javac -d out backend/*.java || exit 1
echo "Starting server... open http://localhost:8080"
java -cp out Server
