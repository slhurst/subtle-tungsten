#!/usr/bin/env bash
echo "Starting test"
curl -X POST -H "Content-type:application/json" -d '{"clientId":"1926c5f7-bac3-459e-958c-69dfae705636","playerTeamId":1,"oppositionTeamId":2}' localhost:8080/startmatch
curl -X POST -H "Content-type:application/json" -d '{"clientId":"1926c5f7-bac3-459e-958c-69dfae705636","matchId":1,"battingTeamId":1,"bowlingTeamId":2}' localhost:8080/startinnings
curl -X POST -H "Content-type:application/json" -d '{"clientId":"1926c5f7-bac3-459e-958c-69dfae705636","name":"DW Steyn"}' localhost:8080/choosebowler
curl -X POST -H "Content-type:application/json" -d '{"clientId":"1926c5f7-bac3-459e-958c-69dfae705636","name":"M Morkel"}' localhost:8080/choosebowler
echo "Finished test, check logs"
