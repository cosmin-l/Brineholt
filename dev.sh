#!/bin/sh
# compile everything without Gradle and run a dev tool: ./dev.sh Shots
set -e
cd "$(dirname "$0")"
mkdir -p build/dev build/shots
javac -d build/dev src/main/java/brineholt/*.java $(ls src/test/java/brineholt/*.java | grep -v Test.java)
java -Djava.awt.headless=true -cp "build/dev;src/main/resources" "brineholt.$@"
