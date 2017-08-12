#!/usr/bin/env bash
echo "Starting test"
curl -X POST -H "application/json" -d '{"clientId":"68b4ecdb-0b54-4c5c-a4d6-89f2f607ba8a","playerTeamId":1,"oppositionTeamId":2}' localhost:4567/startmatch
curl -X POST -H "application/json" -d '{"clientId":"68b4ecdb-0b54-4c5c-a4d6-89f2f607ba8a","matchId":1,"battingTeamId":1,"bowlingTeamId":2}' localhost:4567/startinnings
curl -X POST -H "application/json" -d '{"clientId":"68b4ecdb-0b54-4c5c-a4d6-89f2f607ba8a","name":"DW Steyn"}' localhost:4567/choosebowler
curl -X POST -H "application/json" -d '{"clientId":"68b4ecdb-0b54-4c5c-a4d6-89f2f607ba8a","name":"M Morkel"}' localhost:4567/choosebowler
echo "Finished test, check logs"
