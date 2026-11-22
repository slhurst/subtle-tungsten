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
    $("button#sendBowler").addClass("hidden");
}

function updateState(newState) {
    var error = newState.error;
    if (error) {
        $("b#bowlerError").removeClass("hidden").text(error);
    } else {
        $("b#bowlerError").addClass("hidden");
        $("h2#score").text("Score: " + newState.runs + "/" + newState.wickets);
        $("h2#overs").text("Overs: " + newState.overs);
        $("h2#striker").text("Striker (at start of next over): " + newState.striker);
        $("h2#strikerScore").text("Score: " + newState.strikerScore);
        $("h2#nonStriker").text("Non-striker (at start of next over): " + newState.nonStriker);
        $("h2#nonStrikerScore").text("Score: " + newState.nonStrikerScore);
        if (newState.defaultBowler) {
            $("#bowler").val(newState.defaultBowler);
        }
    }
    $("button#sendBowler").removeClass("hidden");
}

$(function () {
    $("form").on("submit", function (e) {
        e.preventDefault();
    });
    $("#sendBowler").on("click", chooseBowler);
});
