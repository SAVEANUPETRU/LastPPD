#!/bin/bash

CLIENTS=10          # C
RUN_TIME=30         # cat timp sta serverul pornit (s)
T_SIGNING=4         # timp maxim de confirmare (s)
PLIST="2 4 8"       # valori pentru P
AUDITS="5 10"       # intervale de audit (s)
DOC=documentation.txt

javac *.java || exit 1

log() { echo "$1" | tee -a $DOC; }

> $DOC
log "C=$CLIENTS, durata=${RUN_TIME}s, T_signing=${T_SIGNING}s"
log ""
log "Audit (s) | P | Cereri | Timp mediu (ms) | Throughput (cereri/s) | Erori stoc"

for A in $AUDITS; do
  for P in $PLIST; do
    java Server $P $A $RUN_TIME $T_SIGNING > server.log 2>&1 &
    SERVER=$!
    sleep 1
    kill -0 $SERVER 2>/dev/null || { log "EROARE: serverul nu a pornit (vezi server.log)"; exit 1; }

    java Client $CLIENTS > client_${A}s_p$P.log 2>&1
    wait $SERVER
    mv audit_${A}s.txt result_${A}s_p$P.txt

    N=$(grep "Cereri procesate" server.log | cut -d: -f2)
    AVG=$(grep "Timp mediu" server.log | cut -d: -f2)
    TH=$(grep "Throughput" server.log | cut -d: -f2)
    ERR=$(grep -c "EROARE" result_${A}s_p$P.txt)
    log "$A | $P |$N |$AVG |$TH | $ERR"
  done
done

log ""
log "Gata. Rezultatele sunt in $DOC si result_*.txt"
