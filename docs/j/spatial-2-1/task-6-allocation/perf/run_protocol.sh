#!/bin/bash
# Frozen spatial §2.1 performance protocol, interleaved final/control runs (task-6-allocation).
# usage: run_protocol.sh FINAL_LIBDIR CONTROL_LIBDIR   (run from the repository root)
# Each run: /usr/bin/time -l java -Xms512m -Xmx2g -XX:+UseSerialGC -cp 'LIB/*' SpatialAcceptance OUT 3
# Before each run, waits (max 10 min) for the 1-minute load average to fall below 2.5.
set -u
FINAL=$1; CONTROL=$2; HERE=docs/j/spatial-2-1/task-6-allocation/perf; LOG=$HERE/runs.log
echo "final jars:   $(shasum -a 256 $FINAL/*.jar | awk '{print $1}' | tr '\n' ' ')" >> $LOG
echo "control jars: $(shasum -a 256 $CONTROL/*.jar | awk '{print $1}' | tr '\n' ' ')" >> $LOG
for spec in final-2c3dff0-run1:$FINAL control-47c89c7-run1:$CONTROL final-2c3dff0-run2:$FINAL control-47c89c7-run2:$CONTROL final-2c3dff0-run3:$FINAL control-47c89c7-run3:$CONTROL; do
  name=${spec%%:*}; lib=${spec#*:}
  for i in $(seq 1 120); do
    l=$(sysctl -n vm.loadavg | awk '{print $2}'); awk "BEGIN{exit !($l < 2.5)}" && break; sleep 5
  done
  echo "$(date +%H:%M:%S) start $name load=$(sysctl -n vm.loadavg)" >> $LOG
  /usr/bin/time -l java -Xms512m -Xmx2g -XX:+UseSerialGC -cp "$lib/*" io.github.unofficialret3.cssim.batch.SpatialAcceptance $HERE/$name 3 > $HERE/$name-stdout.log 2> $HERE/$name-time.log
  echo "$(date +%H:%M:%S) end $name exit=$? load=$(sysctl -n vm.loadavg)" >> $LOG
done
echo DONE >> $LOG
