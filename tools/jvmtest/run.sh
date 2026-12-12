#!/bin/sh
# Runs the host SOCKS5 engine tests on a desktop JVM (needs kotlinc). Usage: tools/jvmtest/run.sh
set -e
R=app/src/main/java/ir/mrpc/hotshare
kotlinc -nowarn $R/core/Wire.kt $R/host/Socks5Server.kt $R/host/DiscoveryResponder.kt tools/jvmtest/Socks5ServerTest.kt -include-runtime -d /tmp/hs-test.jar
java -jar /tmp/hs-test.jar
