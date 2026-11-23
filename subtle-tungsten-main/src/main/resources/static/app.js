var stompClient = new StompJs.Client({
    brokerURL: (location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/match-websocket",
    onConnect: function () {
        setConnected(true);
        stompClient.subscribe("/user/queue/state", function (message) {
            var newState = JSON.parse(message.body);
            if (newState.inningsComplete) {
                postRedirect("/afterInnings", { matchId: newState.matchId });
            } else {
                updateState(newState);
            }
        });
    },
    onWebSocketClose: function () {
        setConnected(false); // the client reconnects automatically
    },
    onStompError: function (frame) {
        console.error("Broker reported error: " + frame.headers["message"], frame.body);
    }
});

function connect() {
    stompClient.activate();
}

function setConnected(connected) {
    $("#sendBowler").prop("disabled", !connected);
}

function chooseBowler() {
    var nextOver = { matchId: Number(document.body.dataset.matchId), bowlerName: $("#bowler").val() };
    stompClient.publish({
        destination: "/match/bowler",
        headers: { "content-type": "application/json" },
        body: JSON.stringify(nextOver)
    });
    $("#sendBowler").prop("disabled", true);
}

function updateState(newState) {
    var error = newState.error;
    if (error) {
        $("#bowlerError").removeClass("hidden").text(error);
    } else {
        $("#bowlerError").addClass("hidden");
        $("#runs").text(newState.runs);
        $("#wickets").text(newState.wickets);
        $("#overs").text(newState.overs);
        $("#striker").text(newState.striker);
        $("#strikerScore").text(newState.strikerScore);
        $("#nonStriker").text(newState.nonStriker);
        $("#nonStrikerScore").text(newState.nonStrikerScore);
        if (newState.defaultBowler) {
            $("#bowler").val(newState.defaultBowler);
        }
    }
    $("#sendBowler").prop("disabled", false);
}

$(function () {
    $("form").on("submit", function (e) {
        e.preventDefault();
    });
    $("#sendBowler").on("click", chooseBowler);
});
