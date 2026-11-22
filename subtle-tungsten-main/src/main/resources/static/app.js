var stompClient = null;

function setConnected(connected) {
    $("#connect").prop("disabled", connected);
    $("#disconnect").prop("disabled", !connected);
    if (connected) {
        $("#conversation").show();
    }
    else {
        $("#conversation").hide();
    }
    $("#greetings").html("");
}

function connect() {
    var socket = new SockJS('/match-websocket');
    stompClient = Stomp.over(socket);
    stompClient.connect({}, function (frame) {
        setConnected(true);
        console.log('Connected: ' + frame);
        stompClient.subscribe('/user/queue/state', function (state) {
            var newState = JSON.parse(state.body);
            if (newState.inningsComplete) {
                postRedirect("/afterInnings", { matchId: newState.matchId });
            } else {
                updateState(newState);
            }
        });
    });
}

function disconnect() {
    if (stompClient !== null) {
        stompClient.disconnect();
    }
    setConnected(false);
    console.log("Disconnected");
}

function chooseBowler() {
    var nextOver = { matchId: Number(document.body.dataset.matchId), bowlerName: $("#bowler").val() };
    stompClient.send("/match/bowler", { "content-type": "application/json" }, JSON.stringify(nextOver));
    $("button#sendBowler").addClass("hidden");
}

function updateState(newState) {
    var error = newState.error;
    if (error) {
        $("b#bowlerError").removeClass("hidden");
        $("b#bowlerError").html(error);
    } else {
        $("b#bowlerError").addClass("hidden");
        $("h2#score").html("Score: "+newState.runs+"/"+newState.wickets);
        $("h2#overs").html("Overs: "+newState.overs);
        $("h2#striker").html("Striker (at start of next over): "+newState.striker);
        $("h2#strikerScore").html("Score: "+newState.strikerScore);
        $("h2#nonStriker").html("Non-striker (at start of next over): "+newState.nonStriker);
        $("h2#nonStrikerScore").html("Score: "+newState.nonStrikerScore);
        if (newState.defaultBowler) {
            $("#bowler").val(newState.defaultBowler);
        }
    }
    $("button#sendBowler").removeClass("hidden");
}

$(function () {
    $("form").on('submit', function (e) {
        e.preventDefault();
    });
    $( "#connect" ).click(function() { connect(); });
    $( "#disconnect" ).click(function() { disconnect(); });
    $( "#sendBowler" ).click(function() { chooseBowler(); });
});