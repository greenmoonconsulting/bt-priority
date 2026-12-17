#!/bin/bash
# Rules.java (what BT Priority does next) checked on the PC with plain Java: bash tests/test_rules.sh
set -e
cd "$(dirname "$0")/.."
J=${JAVA_HOME:-$HOME/jdk17}/bin
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
$J/javac -nowarn -d "$OUT" android/src/greenmoon/btpriority/Rules.java tests/TestRules.java
$J/java -cp "$OUT" greenmoon.btpriority.TestRules
