#!/bin/sh
# Proves the attack timings are fair: see CombatSim.java
cd "$(dirname "$0")/../.." && mkdir -p build/sim && javac -d build/sim src/main/java/com/tensquared/voidreaver/combat/*.java tools/sim/CombatSim.java && java -cp build/sim CombatSim
