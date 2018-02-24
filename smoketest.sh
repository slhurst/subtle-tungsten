#!/usr/bin/env bash
CLIENT_ID=$1
echo "Starting test for client "$CLIENT_ID
curl -X POST -H "application/json" -d '{"clientId":'$CLIENT_ID',"playerTeamId":1,"oppositionTeamId":2}' localhost:4567/startmatch
curl -X POST -H "application/json" -d '{"clientId":'$CLIENT_ID',"matchId":0,"battingTeamId":1,"bowlingTeamId":2}' localhost:4567/startinnings
curl -X POST -H "application/json" -d '{"clientId":'$CLIENT_ID',"name":"DW Steyn"}' localhost:4567/choosebowler
curl -X POST -H "application/json" -d '{"clientId":'$CLIENT_ID',"name":"M Morkel"}' localhost:4567/choosebowler
echo "Finished test, check logs"
