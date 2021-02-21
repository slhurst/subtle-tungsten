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
        document.getElementById("score").innerHTML = "<h1 id=\"score\">Score: "+newState.runs+"/"+newState.wickets+"</h1>";
        document.getElementById("striker").innerHTML = "<h2 id=\"striker\">Striker: "+newState.striker+"</h2>";
        document.getElementById("nonStriker").innerHTML = "<h2 id=\"nonStriker\">Non-striker: "+newState.nonStriker+"</h2>";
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