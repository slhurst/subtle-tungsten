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
        stompClient.subscribe('/topic/state', function (state) {
            updateState(JSON.parse(state.body));
        });
        stompClient.subscribe('/topic/afterInnings', function (matchId) {
            $.redirect("/afterInnings",
                            { matchId: JSON.parse(matchId.body) },
                            "POST"
                    );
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
    var bowler = $("#bowler").val()
    stompClient.send("/match/bowler", {}, bowler);
    $("button#sendBowler").addClass("hidden");
    //TODO: disallow using the same bowler twice (maybe on server side)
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
        $("h2#striker").html("Striker: "+newState.striker);
        $("h2#strikerScore").html("Score: "+newState.strikerScore);
        $("h2#nonStriker").html("Non-striker: "+newState.nonStriker);
        $("h2#nonStrikerScore").html("Score: "+newState.nonStrikerScore);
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