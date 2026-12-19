#!/bin/bash
# Rejoue la mise à jour d'une base existante (apt install libxerial-sqlite-jdbc-java)
set -e; cd "$(dirname "$0")"; rm -rf out/tb; mkdir -p out/tb
J=/usr/share/java/sqlite-jdbc.jar:/usr/share/java/slf4j-api.jar:/usr/share/java/slf4j-nop.jar
javac -encoding UTF-8 -d out/tb $(find test-base -name '*.java') src/fr/panierliens/{Item,Links,Html,Store,Classeur,Sauvegarde,Export}.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "out/tb:$J" -Djdbc.drivers=org.sqlite.JDBC fr.panierliens.TestBase out/tb/data "$@"
