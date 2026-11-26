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
        $("#strikerHand").text(newState.strikerHand);
        $("#strikerScore").text(newState.strikerScore);
        $("#nonStriker").text(newState.nonStriker);
        $("#nonStrikerHand").text(newState.nonStrikerHand);
        $("#nonStrikerScore").text(newState.nonStrikerScore);
        $("#summary").text(newState.summary || "").toggleClass("hidden", !newState.summary);
        renderScorecard(newState.scorecard);
        if (newState.defaultBowler) {
            $("#bowler").val(newState.defaultBowler);
        }
        // During a break the scoreboard keeps showing the day being played; it moves on when play resumes
        if (newState.day && !newState.intervalTitle) {
            $("#day").text(newState.day);
        }
        if (newState.intervalTitle) {
            showInterval(newState);
        }
    }
    $("#sendBowler").prop("disabled", false);
}

// Holds up play for lunch, tea or stumps until the user restarts it
function showInterval(state) {
    $("#intervalTitle").text(state.intervalTitle);
    $("#resumePlay").text(state.resumeLabel).data("day", state.day);
    $("#intervalSummary").text(state.summary || "").toggleClass("hidden", !state.summary);
    $("#bowling").addClass("hidden");
    $("#interval").removeClass("hidden");
}

function resumePlay() {
    $("#day").text($("#resumePlay").data("day"));
    $("#interval").addClass("hidden");
    $("#bowling").removeClass("hidden");
}

function renderScorecard(sc) {
    if (!sc) {
        return;
    }
    var cell = function (text, cls) {
        return $("<td>").addClass(cls || "").text(text);
    };
    $("#battingRows").empty().append(sc.batters.map(function (b) {
        return $("<tr>").append(
            cell(b.name, "fw-semibold"), cell(b.dismissal, "text-body-secondary small"),
            cell(b.runs, "text-end fw-semibold"), cell(b.balls, "text-end"),
            cell(b.fours, "text-end"), cell(b.sixes, "text-end"));
    }));
    $("#didNotBat").text("Did not bat: " + sc.didNotBat.join(", ")).toggleClass("hidden", sc.didNotBat.length === 0);
    $("#bowlingRows").empty().append(sc.bowlers.map(function (b) {
        return $("<tr>").append(
            cell(b.name), cell(b.overs, "text-end"), cell(b.maidens, "text-end"),
            cell(b.runs, "text-end"), cell(b.wickets, "text-end fw-semibold"));
    }));
    $("#scorecard").removeClass("hidden");
}

$(function () {
    $("form").on("submit", function (e) {
        e.preventDefault();
    });
    $("#sendBowler").on("click", chooseBowler);
    $("#resumePlay").on("click", resumePlay);
});
