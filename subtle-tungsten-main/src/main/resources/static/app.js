// Plays an innings over by over. The page is either for bowling (#bowling: the user picks each bowler) or for
// batting (#batting: the bowler is picked for the opposition, and the user picks each new batter and can declare).
// Everything that sends a request, disabled while waiting for a reply
var CONTROLS = "#sendBowler, #bowlNextOver, #declare, #sendBatter, .aggression input";

var stompClient = new StompJs.Client({
    brokerURL: (location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/match-websocket",
    onConnect: function () {
        setConnected(true);
        stompClient.subscribe("/user/queue/state", function (message) {
            var newState = JSON.parse(message.body);
            var catchingUp = catchingUpAfterError;
            catchingUpAfterError = false;
            if (newState.inningsComplete) {
                postRedirect("/afterInnings", { matchId: newState.matchId });
            } else {
                updateState(newState, catchingUp);
                // The page may be out of step with the server, e.g. if a reply was lost, so catch up
                if (newState.error && lastDestination !== "/match/state") {
                    catchingUpAfterError = true;
                    requestState();
                }
            }
        });
        // Catch up with anything that happened while disconnected, e.g. an over whose reply never arrived
        requestState();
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
    $(CONTROLS).prop("disabled", !connected);
    $("#connectionLost").toggleClass("hidden", connected);
}

// Where the last request went, so a reply can be matched to it
var lastDestination = null;
// Whether the state was asked for because a request was refused, in which case the refusal stays on screen
var catchingUpAfterError = false;

function send(destination, body) {
    lastDestination = destination;
    body.matchId = Number(document.body.dataset.matchId);
    stompClient.publish({
        destination: destination,
        headers: { "content-type": "application/json" },
        body: JSON.stringify(body)
    });
    // Wait for the reply before allowing another request
    $(CONTROLS).prop("disabled", true);
}

function requestState() {
    send("/match/state", {});
}

function chooseBowler() {
    send("/match/bowler", { bowlerName: $("#bowler").val() });
}

function bowlNextOver() {
    send("/match/nextOver", {});
}

function sendInBatter() {
    send("/match/nextBatter", { batterName: $("#nextBatter").val(), aggression: $("#nextBatterAggression").val() });
}

// Batter names by role ("striker" or "nonStriker"), so a change of aggression goes to whoever is at that end now
var battersAtCrease = {};

function chooseAggression() {
    var role = $(this).closest(".aggression").data("batter");
    send("/match/aggression", { batterName: battersAtCrease[role], aggression: $(this).val() });
}

function showAggression(role, batter, aggression) {
    battersAtCrease[role] = batter;
    var group = $('.aggression[data-batter="' + role + '"]');
    group.toggleClass("invisible", !batter);
    group.find('input[value="' + (aggression || "NEUTRAL") + '"]').prop("checked", true);
}

function declare() {
    var warning = $("#declare").attr("data-warning");
    if (confirm(warning ? warning + "\n\nDeclare anyway?" : "Declare the innings closed?")) {
        send("/match/declare", {});
    }
}

// catchingUp: the state was sent to bring the page back in step after a refusal. The refusal stays on screen, and a
// break the user may already have resumed from isn't shown again
function updateState(newState, catchingUp) {
    var error = newState.error;
    if (!catchingUp) {
        $("#bowlerError, #battingError").addClass("hidden");
    }
    if (error) {
        $("#bowlerError, #battingError").removeClass("hidden").text(error);
    } else {
        $("#runs").text(newState.runs);
        $("#wickets").text(newState.wickets);
        $("#overs").text(newState.scorecard ? newState.scorecard.overs : newState.overs);
        $("#runsPerOver").text(newState.scorecard ? newState.scorecard.runsPerOver : "-");
        $("#requiredRunRate").text(newState.requiredRunRate || "");
        $("#requiredRpo").toggleClass("hidden", !newState.requiredRunRate);
        $("#nextBreak").text(newState.nextBreak);
        $("#striker").text(newState.striker || "New batter");
        $("#strikerHand").text(newState.strikerHand || "");
        $("#strikerScore").text(newState.striker ? newState.strikerScore : "");
        // A run out can leave either end waiting for the new batter
        $("#nonStriker").text(newState.nonStriker || "New batter");
        $("#nonStrikerHand").text(newState.nonStrikerHand || "");
        $("#nonStrikerScore").text(newState.nonStriker ? newState.nonStrikerScore : "");
        $("#strikerBalls").text(newState.striker ? ballsFaced(newState.scorecard, newState.striker) : "");
        $("#nonStrikerBalls").text(newState.nonStriker ? ballsFaced(newState.scorecard, newState.nonStriker) : "");
        document.title = $("#battingTeam").text() + " " + newState.runs + "/" + newState.wickets + " · Subtle Tungsten";
        $("#creaseHeader").text(newState.needsBatter ? "At the crease" : "At the start of the next over");
        $("#summary").text(newState.summary || "").toggleClass("hidden", !newState.summary);
        renderThisOver(newState.thisOver || []);
        renderScorecard(newState.scorecard);
        if (newState.defaultBowler) {
            $("#bowler").val(newState.defaultBowler);
        }
        updateBatting(newState);
        // During a break the scoreboard keeps showing the day being played; it moves on when play resumes
        if (newState.day && !newState.intervalTitle) {
            $("#day").text(newState.day);
        }
        if (newState.intervalTitle && !catchingUp) {
            showInterval(newState);
        }
    }
    $(CONTROLS).prop("disabled", false);
}

// Shows either the next over, or the choice of who goes in after a wicket
function updateBatting(state) {
    if (!$("#batting").length) {
        return;
    }
    showAggression("striker", state.striker, state.strikerAggression);
    showAggression("nonStriker", state.nonStriker, state.nonStrikerAggression);
    $("#nextBowler").text(state.nextBowler || "");
    $("#nextBowlerType").text(state.nextBowlerType || "");
    // Invisible rather than hidden, so the Bowl next over button doesn't move when Declare appears or goes
    $("#declare").toggleClass("invisible", !state.canDeclare);
    if (state.declareWarning) {
        $("#declare").attr("data-warning", state.declareWarning);
    } else {
        $("#declare").removeAttr("data-warning");
    }
    $("#overControls").toggleClass("hidden", state.needsBatter);
    $("#batterControls").toggleClass("hidden", !state.needsBatter);
    if (state.needsBatter) {
        $("#wicket").text("Wicket! " + state.wicket);
        $("#nextBatterAggression").val("NEUTRAL");
        $("#nextBatter").empty().append(state.batterChoices.map(function (b) {
            return $("<option>").val(b.name).text(b.name + " (" + b.hand + ")");
        }));
        $("#partOverBowler").text(state.nextBowler);
    }
}

// The balls a batter has faced, in brackets as they follow the runs, e.g. "(12)"
function ballsFaced(scorecard, name) {
    var batter = scorecard && scorecard.batters.find(function (b) {
        return b.name === name;
    });
    return "(" + (batter ? batter.balls : 0) + ")";
}

function renderThisOver(balls) {
    $("#thisOver").empty().append(balls.map(function (ball) {
        // Extras end in lower-case letters, e.g. "1wd" or "4lb", and wickets in W, e.g. "W" or "1W" for a run out
        return $("<span>").addClass("ball").toggleClass("wicket", /W$/.test(ball))
                .toggleClass("boundary", ball === "4" || ball === "6").toggleClass("extra", /[a-z]$/.test(ball)).text(ball);
    }));
    $("#thisOverRow").toggleClass("hidden", balls.length === 0);
}

// Holds up play for lunch, tea or stumps until the user restarts it
function showInterval(state) {
    $("#intervalTitle").text(state.intervalTitle);
    $("#resumePlay").text(state.resumeLabel).data("day", state.day);
    $("#intervalSummary").text(state.summary || "").toggleClass("hidden", !state.summary);
    $("#bowling, #batting").addClass("hidden");
    $("#interval").removeClass("hidden");
}

function resumePlay() {
    $("#day").text($("#resumePlay").data("day"));
    $("#interval").addClass("hidden");
    $("#bowling, #batting").removeClass("hidden");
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
    $("#extrasDetail").text(sc.extras.detail);
    $("#extrasTotal").text(sc.extras.total);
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
    $("#bowlNextOver").on("click", bowlNextOver);
    $("#sendBatter").on("click", sendInBatter);
    $("#declare").on("click", declare);
    $(".aggression input").on("change", chooseAggression);
    $("#resumePlay").on("click", resumePlay);
});
