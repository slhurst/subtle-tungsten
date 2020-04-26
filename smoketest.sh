#!/usr/bin/env bash
echo "Starting test"
client=`curl --silent -X POST -H "Content-type:application/json" -d '{"clientBaseEndpoint":"themoon"}' localhost:8080/registerclient`
echo "Client ID:"$client
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"playerTeamId":1,"oppositionTeamId":2}' localhost:8080/startmatch
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"matchId":1,"battingTeamId":1,"bowlingTeamId":2}' localhost:8080/startinnings
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"name":"DW Steyn"}' localhost:8080/choosebowler
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"name":"M Morkel"}' localhost:8080/choosebowler
echo "Finished test, check logs"
