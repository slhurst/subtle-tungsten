// Plays an innings over by over. The page is either for bowling (#bowling: the user picks each bowler) or for
// batting (#batting: the bowler is picked for the opposition, and the user picks each new batter and can declare).
// Either way, play can stop for the user to review an umpire's decision.
// Each new ball is replayed in turn (see replay.js) before the page shows where the over has left things.
// Everything that sends a request, or chooses what to send, disabled while waiting for a reply or replaying one
var CONTROLS = "#sendBowler, input[name=bowler], #bowlNextOver, #declare, #sendBatter, #nextBatter, #sendReplacement, #replacement, "
        + "#nextBatterAggression, .aggression input, #fieldPresets input, #editField, #keepField, #playMode, #playCaptain, #takeReview, #acceptDecision, "
        + "#momentAgain, #takeNewBall, #roller input";

var stompClient = new StompJs.Client({
    brokerURL: (location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/match-websocket",
    onConnect: function () {
        setConnected(true);
        stompClient.subscribe("/user/queue/state", function (message) {
            receive(JSON.parse(message.body));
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

// How long the first connection may take before the page says it's connecting, and before it offers a reload
var CONNECTING_SHOWN_MS = 1000;
var RELOAD_OFFERED_MS = 8000;

function connect() {
    stompClient.activate();
    setTimeout(function () {
        $("#connecting").toggleClass("hidden", everConnected);
    }, CONNECTING_SHOWN_MS);
    setTimeout(function () {
        $("#reloadMatch").toggleClass("hidden", everConnected);
    }, RELOAD_OFFERED_MS);
}

// Whether the page has connected yet, after which a lost connection is told of instead
var everConnected = false;

var connected = false;
// Whether a request has been sent and not yet answered
var waiting = false;
// Whether the rest of the match is being simulated, whose answer is the next page
var leaving = false;

// Leaves the page to the form that simulates the rest of the match. The server plays it out before it answers, and
// anything the page did meanwhile, such as following a reply to the next innings, would take the answer's place
function leavePlay() {
    leaving = true;
    overRun.cancel();
    replay.cancel();
    moments.abandon();
    updateControls();
}

// Takes play up again on a page gone back to, which may have missed anything since
function returnToPlay() {
    leaving = false;
    if (connected) {
        requestState();
    }
}

function setConnected(isConnected) {
    connected = isConnected;
    // Any reply still owed was lost with the old connection
    waiting = false;
    if (!connected) {
        overRun.cancel();
        declareDialog.close();
        fieldPresets.closeEditor();
    }
    updateControls();
    everConnected = everConnected || connected;
    $("#connecting").toggleClass("hidden", everConnected);
    $("#connectionLost").toggleClass("hidden", connected || !everConnected);
}

function updateControls() {
    var busy = !connected || waiting || leaving || replay.active() || overRun.active();
    $(CONTROLS).prop("disabled", busy);
    bowlerPicker.restrict();
    // While auto-play runs the button stops it, so it stays usable during and between them
    $("#playOvers").prop("disabled", overRun.active() ? !connected : busy);
    $("#skipReplay").prop("disabled", !replay.active()).toggleClass("invisible", !replay.active());
}

// Plays the balls that matter in 3D (see moments.js), which holds the replay up while one is watched, at any speed
var replay = createReplay(showBalls, function (ball) {
    return moments.wants(ball);
});
var moments = createMoments({
    changed: updateControls
});
// The reply that will be shown once the replay in progress ends
var afterReplay = null;

function receive(newState) {
    if (leaving) {
        return;
    }
    // A reply to asking for the state never starts a replay: it shows how things stand now
    var asked = lastDestination === "/match/state";
    var catchingUp = catchingUpAfterError;
    catchingUpAfterError = false;
    waiting = false;
    if (newState.movedOn) {
        // This page is for an innings that's over, so it can't simply catch up
        location.replace("/match?matchId=" + newState.matchId + "&elsewhere=true");
        return;
    }
    if (newState.position) {
        position = newState.position;
    }
    // Where the match's moments are played, which their scripts leave out
    moments.dress(newState.setting);
    // Only a reply saying where the innings has got to carries this. It gives nothing away, so needn't wait for a replay
    if (!newState.error && !newState.inningsComplete) {
        showSaveWarning(newState.saveWarning);
    }
    var balls = newState.balls || [];

    if (replay.active()) {
        // Only possible after reconnecting part way through a replay. If nothing has happened since, carry on with it
        if (!newState.error && !replay.isNew(balls) && (!newState.inningsComplete || replay.endsInnings())) {
            if (!newState.inningsComplete) {
                afterReplay.state = newState;
            }
            updateControls();
            return;
        }
        replay.cancel();
        // A moment still being watched is of a ball that what's arrived has overtaken
        moments.abandon();
    }

    var from = replay.firstNew(balls);
    if (!asked) {
        from = settledFrom(balls, from);
    }
    var unseen = from < balls.length;
    replay.markSeen(balls);
    // A change of aggression, field, ball or roller bowls nothing, so mustn't bring back a break that play has already resumed from
    var showStoppage = !catchingUp && ["/match/aggression", "/match/field", "/match/keepField", "/match/newBall",
        "/match/roller"].indexOf(lastDestination) < 0;
    afterReplay = { state: newState, catchingUp: catchingUp, showStoppage: showStoppage };
    if (newState.inningsComplete) {
        // From here a refresh should show how the innings ended, not post the form that started it again
        history.replaceState(null, "", "/afterInnings?matchId=" + newState.matchId);
    }
    if (unseen && !asked) {
        startReplay(balls, from, newState.inningsComplete);
    } else {
        showCommentary(balls);
        if (unseen) {
            // Play has moved on without a replay, so the ball last described is no longer the latest
            $("#lastBall").text("");
        }
        if (balls.length) {
            $(document).trigger("ballsCaughtUp", [balls]);
        }
        finishReply();
    }
}

// A ball that play stopped on for a decision about its appeal was shown as the umpire gave it, without its moment.
// Once the decision is made, by the user or their captain, the server sends that ball's script, though the page has
// seen the ball: then the replay goes back to it, so the review or the wicket is watched before what follows.
// from: the index of the first ball the page hasn't seen. It gives the index to replay from
function settledFrom(balls, from) {
    var settled = balls.slice(0, from).findIndex(function (ball) {
        return moments.wants(ball);
    });
    return settled < 0 ? from : settled;
}

// Gets the page ready for the balls from index `from` on, without giving away how they turn out
function startReplay(balls, from, endsInnings) {
    // A moment being watched again makes way for play
    moments.skip();
    $("#bowlerError, #battingError").addClass("hidden");
    $("#creaseHeader").text("At the crease");
    // A batter just sent in is shown at the crease before the rest of the over
    if (from > 0) {
        showCrease(balls[from - 1].striker, balls[from - 1].nonStriker);
    }
    renderThisOver(symbols(balls.slice(0, from)));
    showCommentary(balls.slice(0, from));
    $("#thisOverRow").removeClass("hidden");
    $("#overControls, #overOptions, #bowlerControls").removeClass("hidden");
    // The verdict of a review in these balls would give them away
    $("#batterControls, #reviewControls, #reviewVerdict").addClass("hidden");
    replay.play(balls, from, endsInnings, finishReply);
    updateControls();
}

// Shows the balls of an over up to index `to`, of which those from `from` are new. A ball shown in its turn whose
// moment the user wants is played in 3D first, and the replay waits for the promise this then returns. Its result
// is only shown once the picture has got to it, so the score and the flourish don't give it away
function showBalls(balls, from, to, watched) {
    var ball = balls[to - 1];
    if (watched && moments.wants(ball)) {
        return moments.play(ball, function () {
            revealBalls(balls, from, to);
        });
    }
    revealBalls(balls, from, to);
    return null;
}

function revealBalls(balls, from, to) {
    var ball = balls[to - 1];
    $("#runs").text(ball.runs);
    $("#wickets").text(ball.wickets);
    $("#overs").text(ball.overs);
    showCrease(ball.striker, ball.nonStriker);
    renderThisOver(symbols(balls.slice(0, to)));
    $("#lastBall").text(describeBall(ball));
    showCommentary(balls.slice(0, to));
    announce(balls.slice(from, to).map(describeWithCallouts).join(". ") + ". "
            + $("#battingTeam").text() + " " + ball.runs + " for " + ball.wickets + ".");
    // For anything else that follows the replay, e.g. atmosphere.js
    $(document).trigger("ballsShown", [balls, from, to]);
}

function symbols(balls) {
    return balls.map(function (ball) {
        return ball.symbol;
    });
}

// Adds to what screen readers are told, keeping only the latest few messages in the page
function announce(text) {
    var region = $("#announcer");
    region.append($("<p>").text(text));
    region.children().slice(0, -3).remove();
}

// Shows everything held back until the replay ended, or moves on if the innings is over
function finishReply() {
    var newState = afterReplay.state;
    if (newState.inningsComplete) {
        postRedirect("/afterInnings", { matchId: newState.matchId });
        return;
    }
    updateState(newState, afterReplay.catchingUp, afterReplay.showStoppage);
    overRun.overShown(newState);
    // The page may be out of step with the server, e.g. if a reply was lost, so catch up
    if (newState.error && lastDestination !== "/match/state") {
        catchingUpAfterError = true;
        requestState();
    }
}

// How far the match had been played when the server last described it, sent with each request so the server can tell if
// another tab has played on since
var position = null;

// Where the last request went, so a reply can be matched to it
var lastDestination = null;
// Whether the state was asked for because a request was refused, in which case the refusal stays on screen
var catchingUpAfterError = false;

function send(destination, body) {
    lastDestination = destination;
    body.matchId = Number(document.body.dataset.matchId);
    body.position = position;
    stompClient.publish({
        destination: destination,
        // The server sends a moment's script only if the user's setting will have it played
        headers: { "content-type": "application/json", moments: moments.header() },
        body: JSON.stringify(body)
    });
    // Wait for the reply before allowing another request
    waiting = true;
    updateControls();
}

function requestState() {
    send("/match/state", {});
}

function chooseBowler() {
    overRun.clearStatus();
    bowl(bowlerPicker.chosen());
}

function bowlNextOver() {
    overRun.clearStatus();
    bowl(null);
}

// Asks for the next over: bowled by the bowler named if the user's side is bowling, otherwise by the opposition's choice
function bowl(bowlerName) {
    if ($("#bowling").length) {
        send("/match/bowler", { bowlerName: bowlerName });
    } else {
        send("/match/nextOver", {});
    }
}

// Offers the user's side a new ball once one is due, with the computer's captain's advice, or hides the offer
function showNewBall(newBall) {
    $("#newBall").toggleClass("hidden", !newBall);
    $("#newBallAdvice").text(newBall ? "The ball is " + newBall.age + " overs old. " + newBall.advice : "");
}

// Offers the user's side the rollers before an innings or a day's play, or hides them. One is always chosen, the
// captain's choice until the user makes their own, so they can just play on
function showRoller(offer) {
    $("#roller").toggleClass("hidden", !offer);
    if (!offer) {
        return;
    }
    var chosen = offer.options.filter(function (option) {
        return option.chosen;
    })[0];
    $("#roller" + chosen.roller).prop("checked", true);
    $("#rollerEffect").text(chosen.effect);
    $("#rollerAdvice").text(offer.advice);
}

var bowlerPicker = createBowlerPicker();
var overRun = createOverRun({
    // The first over of a run is bowled by the user's choice, and the rest by the captain's
    bowlFirst: function () {
        bowl(bowlerPicker.chosen());
    },
    bowlNext: function (state) {
        bowl(state.controls.suggestedBowler);
    },
    captain: function () {
        send("/match/captain", {});
    },
    resume: resumePlay,
    // Long enough to take in the end of one over before the next starts, or at a break to see what it is and why
    pause: function (atBreak) {
        return (atBreak ? { instant: 2000, normal: 3000, slow: 5000 } : { instant: 400, normal: 900, slow: 1800 })[
            replay.speed()];
    },
    changed: updateControls,
    announce: announce
});

function sendInReplacement() {
    send("/match/replacement", { playerName: $("#replacement").val() });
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
    group.find(".aggression-batter").text(batter || "");
    // Invisible at first, so that the page doesn't move during a replay (updateBatting hides it after)
    group.toggleClass("invisible", !batter);
    if (batter) {
        group.removeClass("hidden");
    }
    group.find('input[value="' + (aggression || "NEUTRAL") + '"]').prop("checked", true);
}

var fieldPresets = createFieldPresets(bowlerPicker, send);

var declareDialog = createDeclareDialog(function () {
    // The page may have moved on while the dialog was open
    if (!$("#declare").prop("disabled")) {
        overRun.clearStatus();
        send("/match/declare", {});
    }
});

function declare() {
    declareDialog.open($("#battingTeam").text() + " are " + $("#runs").text() + " for " + $("#wickets").text()
            + " after " + $("#overs").text() + " overs", $("#declare").attr("data-warning"));
}

// catchingUp: the state was sent to bring the page back in step after a refusal, so the refusal stays on screen.
// showStoppage: whether to draw attention to a break or a wicket that has stopped play, which isn't wanted if the user
// may already have dealt with it
function updateState(newState, catchingUp, showStoppage) {
    var chooseBatter = false;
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
        var rate = newState.scorecard ? newState.scorecard.runsPerOver : "-";
        $("#runsPerOver").text(rate);
        // Before a ball is bowled there's no rate to show
        $("#rpo").toggleClass("hidden", rate === "-");
        $("#requiredRunRate").text(newState.requiredRunRate || "");
        $("#requiredRpo").toggleClass("hidden", !newState.requiredRunRate);
        $("#nextBreak").text(newState.nextBreak);
        showCrease(atCrease(newState, "striker"), atCrease(newState, "nonStriker"));
        document.title = $("#battingTeam").text() + " " + newState.runs + "/" + newState.wickets + " · Subtle Tungsten";
        $("#creaseHeader").text(newState.needsBatter || newState.reviews.decision ? "At the crease"
                : "At the start of the next over");
        $("#summary").text(newState.summary || "").toggleClass("hidden", !newState.summary);
        renderThisOver(newState.thisOver || []);
        renderScorecard(newState.scorecard);
        renderInsight(newState.insight);
        showPitch(newState.pitch);
        // Setting the field mustn't undo the user's choice of who bowls next
        bowlerPicker.render(newState.controls, /^\/match\/(field|keepField|newBall)$/.test(lastDestination));
        showNewBall(newState.controls && newState.controls.newBall);
        showRoller(newState.controls && newState.controls.roller);
        // Between overs the user may have someone else in mind to bowl, whose field is the one to show
        var field = fieldPresets.render(newState.fieldControls) || newState.field;
        $(document).trigger("fieldShown", [field]);
        showReading(field);
        updateBatting(newState);
        updateReviews(newState.reviews);
        // During a break the scoreboard keeps showing the day being played; it moves on when play resumes
        if (newState.day && !newState.intervalTitle) {
            $("#day").text(newState.day);
        }
        if (newState.intervalTitle && showStoppage) {
            showInterval(newState);
            announce(newState.intervalTitle + "." + (newState.breakDetail ? " " + newState.breakDetail : ""));
        } else if (overRun.captainDecides(newState)) {
            // Auto-play leaves it to the captain, and says so
        } else if (newState.replacement && showStoppage) {
            announce(newState.replacement.concussed + " is concussed. Choose who replaces them.");
            chooseBatter = true;
        } else if (newState.needsBatter && showStoppage) {
            announce("Choose the next batter.");
            chooseBatter = true;
        } else if (newState.reviews.decision && showStoppage) {
            announce(newState.reviews.decision + ". " + newState.reviews.feeling + ". Review it or accept it.");
        }
        if (newState.reviews.verdict && showStoppage) {
            announce(newState.reviews.verdict + ".");
        }
    }
    updateControls();
    // A wicket that needs the user's choice moves them to it, once the choice can be made
    if (chooseBatter) {
        $(newState.replacement ? "#replacement" : "#nextBatter").trigger("focus");
    }
}

// The batter at one end in a state reply, in the same shape as in the replayed balls
function atCrease(state, role) {
    if (!state[role]) {
        return null;
    }
    return {
        name: state[role], hand: state[role + "Hand"], score: state[role + "Score"],
        ballsFaced: ballsFaced(state.scorecard, state[role]), aggression: state[role + "Aggression"]
    };
}

// Says what the striker makes of the field for the next ball, as how to play it is their own decision
function showReading(field) {
    var reading = field && field.reading;
    $("#strikerReading").text(reading || "").toggleClass("hidden", !reading);
}

// A run out can leave either end empty, waiting for the new batter
function showCrease(striker, nonStriker) {
    var batters = { striker: striker, nonStriker: nonStriker };
    Object.keys(batters).forEach(function (role) {
        var batter = batters[role];
        $("#" + role).text(batter ? batter.name : "New batter");
        $("#" + role + "Hand").text(batter ? batter.hand : "");
        $("#" + role + "Score").text(batter ? batter.score : "");
        // In brackets, as it follows the runs, e.g. "(12)"
        $("#" + role + "Balls").text(batter ? "(" + batter.ballsFaced + ")" : "");
        showAggression(role, batter && batter.name, batter && batter.aggression);
    });
}

// Shows either the next over, or the choice of who goes in after a wicket
function updateBatting(state) {
    if (!$("#batting").length) {
        return;
    }
    $("#nextBowler").text(state.nextBowler || "");
    $("#nextBowlerType").text(state.nextBowlerType || "");
    $("#nextBowlerAbility").text(state.nextBowlerAbility ?? "");
    // Invisible rather than hidden, so the Bowl next over button doesn't move when Declare appears or goes
    $("#declare").toggleClass("invisible", !state.canDeclare);
    if (state.declareWarning) {
        $("#declare").attr("data-warning", state.declareWarning);
    } else {
        $("#declare").removeAttr("data-warning");
    }
    // A concussed batter's replacement is chosen before whoever goes in next
    var replacing = Boolean(state.replacement);
    $("#overControls, #overOptions").toggleClass("hidden", state.needsBatter);
    // An end left empty has nobody to tell until the next batter is in, who is told as they're sent. showCrease has already
    // marked it invisible, and shows it again once there's a batter
    $(".aggression.invisible").addClass("hidden");
    $("#batterControls").toggleClass("hidden", !state.needsBatter || replacing);
    $("#replacementControls").toggleClass("hidden", !replacing);
    if (replacing) {
        $("#concussed").text(state.wicket);
        $("#replacement").empty().append(state.replacement.choices.map(function (b) {
            return $("<option>").val(b.name).text(b.name + " (" + b.hand + ")");
        }));
    }
    if (state.needsBatter) {
        $("#wicket").text(/ retired hurt/.test(state.wicket) ? state.wicket : "Wicket! " + state.wicket);
        $("#nextBatterAggression").val("NEUTRAL");
        $("#nextBatter").empty().append(state.batterChoices.map(function (b) {
            return $("<option>").val(b.name).text(b.name + " (" + b.hand + ")");
        }));
        $("#partOverBowler").text(state.nextBowler);
    }
}

// Shows the reviews left, the latest verdict, and, if play is waiting for one, the choice of whether to review. Call
// after updateBatting, as the choice takes the place of the usual controls
function updateReviews(reviews) {
    var batting = $("#battingTeam").text();
    $("#reviewsLeft").text("Reviews left: " + batting + " " + reviews.battingReviews + ", "
            + $("#reviewsLeft").attr("data-fielding") + " " + reviews.bowlingReviews).removeClass("hidden");
    $("#reviewVerdict").text(reviews.verdict || "").toggleClass("hidden", !reviews.verdict);
    var waitingFor = Boolean(reviews.decision);
    $("#reviewControls").toggleClass("hidden", !waitingFor);
    if ($("#bowling").length) {
        $("#bowlerControls").toggleClass("hidden", waitingFor);
    } else if (waitingFor) {
        $("#overControls, #overOptions, #batterControls").addClass("hidden");
    }
    if (waitingFor) {
        var left = $("#bowling").length ? reviews.bowlingReviews : reviews.battingReviews;
        $("#reviewDecision").text(reviews.decision);
        $("#reviewFeeling").text(reviews.feeling);
        $("#reviewCount").text("You have " + left + (left === 1 ? " review" : " reviews")
                + " left. You only lose one if the decision stands.");
    }
}

function decideReview(review) {
    overRun.clearStatus();
    send("/match/review", { review: review });
}

function ballsFaced(scorecard, name) {
    var batter = scorecard && scorecard.batters.find(function (b) {
        return b.name === name;
    });
    return batter ? batter.balls : 0;
}

function renderThisOver(balls) {
    $("#thisOver").empty().append(balls.map(function (ball) {
        // Extras end in lower-case letters, e.g. "1wd" or "4lb", and wickets in W, e.g. "W" or "1W" for a run out
        return $("<span>").addClass("ball").toggleClass("wicket", /W$/.test(ball))
                .toggleClass("boundary", ball === "4" || ball === "6").toggleClass("extra", /[a-z]$/.test(ball)).text(ball);
    }));
    $("#thisOverRow").toggleClass("hidden", balls.length === 0);
}

// Holds up play for lunch, tea, stumps or the weather until the user restarts it
function showInterval(state) {
    $("#intervalTitle").text(state.intervalTitle);
    $("#resumePlay").text(state.resumeLabel).data("day", state.day);
    $("#intervalDetail").text(state.breakDetail || "").toggleClass("hidden", !state.breakDetail);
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
    // A name opens its player's card (playerCards.js)
    var playerCell = function (name, side, cls) {
        return $("<td>").addClass(cls || "").append($("<button type='button' class='player-link'>")
            .attr({"data-player": name, "data-side": side}).text(name));
    };
    $("#battingRows").empty().append(sc.batters.map(function (b) {
        return $("<tr>").append(
            playerCell(b.name, "batting", "fw-semibold"), cell(b.dismissal, "text-body-secondary small"),
            cell(b.runs, "text-end fw-semibold"), cell(b.balls, "text-end"),
            cell(b.fours, "text-end"), cell(b.sixes, "text-end"), cell(b.strikeRate, "text-end"));
    }));
    $("#extrasDetail").text(sc.extras.detail);
    $("#extrasTotal").text(sc.extras.total);
    $("#didNotBat").text("Still to bat: " + sc.didNotBat.join(", ")).toggleClass("hidden", sc.didNotBat.length === 0);
    $("#bowlingRows").empty().append(sc.bowlers.map(function (b) {
        var bowler = playerCell(b.name, "bowling");
        if (b.injured) {
            bowler.append($("<span>").addClass("text-body-secondary small").text(" (injured)"));
        }
        return $("<tr>").append(
            bowler, cell(b.overs, "text-end"), cell(b.maidens, "text-end"),
            cell(b.runs, "text-end"), cell(b.wickets, "text-end fw-semibold"), cell(b.economy, "text-end"));
    }));
    $("#scorecard").removeClass("hidden");
}

// Not jQuery's ready, which can come between two deferred scripts, before those after this one (such as pitchMap.js) have
// been read. This always follows them all
document.addEventListener("DOMContentLoaded", function () {
    position = { innings: Number(document.body.dataset.innings), ball: Number(document.body.dataset.ball) };
    // A dialog's own form is left alone, as submitting it is how its button closes the dialog
    $("form").not("[method=dialog]").on("submit", function (e) {
        e.preventDefault();
    });
    bowlerPicker.start();
    fieldPresets.start();
    overRun.start();
    moments.start();
    playerCards.start();
    setUpShortcuts({
        // Escape leaves a moment's full window before it stops anything
        stop: function () {
            if (!moments.leaveFullWindow()) {
                overRun.stop();
            }
        }
    });
    $("#sendBowler").on("click", chooseBowler);
    $("#bowlNextOver").on("click", bowlNextOver);
    $("#sendBatter").on("click", sendInBatter);
    $("#sendReplacement").on("click", sendInReplacement);
    $("#declare").on("click", declare);
    $("#takeNewBall").on("click", function () {
        send("/match/newBall", {});
    });
    $("#roller").on("change", "input", function () {
        send("/match/roller", { roller: $(this).val() });
    });
    $("#takeReview").on("click", function () {
        decideReview(true);
    });
    $("#acceptDecision").on("click", function () {
        decideReview(false);
    });
    $(".aggression input").on("change", chooseAggression);
    $("#resumePlay").on("click", resumePlay);
    // Skipping while a moment is played skips the moment, and the replay goes on from there
    $("#skipReplay").on("click", function () {
        if (moments.playing()) {
            moments.skip();
        } else {
            replay.skip();
        }
    });
    $("#replaySpeed").val(replay.speed()).on("change", function () {
        replay.setSpeed($(this).val());
    });
    connect();
});
