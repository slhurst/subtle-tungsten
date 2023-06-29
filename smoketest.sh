#!/usr/bin/env bash
echo "Starting test"
client=`curl --silent -X POST -H "Content-type:application/json" -d '{"clientBaseEndpoint":"themoon"}' localhost:5000/registerclient`
echo "Client ID:"$client
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"playerTeamId":1,"oppositionTeamId":2,"type":"TEST"}' localhost:5000/startmatch
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"matchId":1,"battingTeamId":1,"bowlingTeamId":2}' localhost:5000/startinnings
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"matchId":1,"bowlerName":"DW Steyn"}' localhost:5000/nextover
curl -X POST -H "Content-type:application/json" -d '{"clientId":'$client',"matchId":1,"bowlerName":"M Morkel"}' localhost:5000/nextover
echo "Finished test, check logs"
