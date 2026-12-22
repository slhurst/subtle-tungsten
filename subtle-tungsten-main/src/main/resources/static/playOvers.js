// Auto-play: plays on by itself for a stretch the user picks, one request at a time, so each over is replayed as usual.
// The stretch is a number of overs, or open-ended until a wicket, the next break, a bowling change or an expensive over.
// Whatever the stretch, it stops when the new ball falls due to the user's side, since taking it is the user's call and
// play would otherwise bowl on with the old one.
// Play goes on through breaks, after a longer pause, unless the stretch is to the next break. When play waits for the
// user's side to choose the next batter or whether to review, the computer's captain decides if the user has said so,
// and otherwise the run stops. A refusal stops it too. The end of the innings needs no check, as the page then moves on.

// options.bowlFirst() and options.bowlNext(state) ask for an over; options.captain() asks the computer's captain to make
// the decision play is waiting on; options.resume() takes away a break shown on the page; options.pause(atBreak) is how
// long to leave before the next request, in ms; options.changed() is called when what's enabled may have changed;
// options.announce(text) tells screen readers
function createOverRun(options) {
    // The stretches that aren't a number of overs
    var UNTIL = {
        wicket: "until a wicket",
        "break": "until the next break",
        change: "until a bowling change",
        expensive: "until an expensive over"
    };

    // The run in progress, or null
    var run = null;

    function showStatus(text) {
        $("#playStatus").text(text).toggleClass("hidden", !text);
    }

    function showButton() {
        $("#playOvers").text(run ? "Stop" : "Start");
    }

    function overs(n) {
        return n + (n === 1 ? " over" : " overs");
    }

    // Text from the server starts with a capital, as it's written to stand alone, and follows a colon here. What it
    // sends leads with an ordinary word ("Bowling change: …", "Lunch on day 1", "Rain stopped play"). A player's name
    // keeps its capitals: the server writes one as two words or more, each capitalised ("John Smith"), or with
    // initials ("JM Anderson")
    function lowerFirst(text) {
        var words = text.split(/[\s:]+/);
        var name = words[0].length > 1 && words[0] === words[0].toUpperCase() || /^[A-Z]/.test(words[1] || "");
        return name ? text : text.charAt(0).toLowerCase() + text.slice(1);
    }

    // Whether the page is offering the user's side the new ball
    function newBallOffered() {
        var offer = $("#newBall");
        return offer.length > 0 && !offer.hasClass("hidden");
    }

    function wicketsDown() {
        return Number($("#wickets").text()) || 0;
    }

    // What the run will do about wickets, reviews and breaks, for the line under the controls
    function describe() {
        var mode = $("#playMode").val();
        var captain = $("#playCaptain").prop("checked");
        var batting = $("#batting").length > 0;
        var decisions;
        if (mode === "wicket") {
            decisions = "Stops at a wicket" + (captain ? "; your captain decides reviews" : " or review");
        } else if (captain) {
            decisions = batting ? "Your captain sends in batters and decides reviews" : "Your captain decides reviews";
        } else {
            decisions = "Stops for a wicket or review";
        }
        var breaks = mode === "break" ? "Stops at the break" : "Plays on through breaks";
        return decisions + ". " + breaks + "." + (batting ? "" : " Your captain picks bowlers after the first over.");
    }

    function showHint() {
        $("#playHint").text(describe());
    }

    function playing() {
        var over = "Playing over " + (run.played + 1);
        return run.total ? over + " of " + run.total : over + ", " + UNTIL[run.mode];
    }

    function discard() {
        clearTimeout(run.timer);
        run = null;
        showButton();
    }

    // reason: why the run stopped, or null if it played everything asked for
    function end(reason) {
        var message = !reason ? "Played " + overs(run.played)
                : "Stopped after " + (run.total ? run.played + " of " + overs(run.total) : overs(run.played)) + ": "
                + reason;
        discard();
        showStatus(message);
        options.announce(message + ".");
        options.changed();
    }

    // Whether play is waiting on the user's side to choose a batter or whether to review
    function waitingOnUser(state) {
        return state.needsBatter || Boolean(state.reviews && state.reviews.decision);
    }

    function captainDecides(state) {
        return run !== null && !run.stopping && run.captain && waitingOnUser(state)
                && !(run.mode === "wicket" && state.needsBatter);
    }

    // Why play should stop before the next over, after one that has been finished, or null if it can carry on.
    // wicketFell: whether a wicket has fallen since the last over finished
    function stopReason(state, wicketFell) {
        var controls = state.controls || {};
        if (wicketFell && (run.mode === "wicket" || !run.captain)) {
            return "a wicket fell";
        }
        if (run.mode === "break" && state.intervalTitle) {
            return lowerFirst(state.intervalTitle);
        }
        if (run.mode === "expensive" && controls.expensiveOver) {
            return controls.expensiveOver;
        }
        if (run.mode === "change" && controls.bowlingChange) {
            return lowerFirst(controls.bowlingChange);
        }
        // Only a new ball that has come due during the run stops it: one already on offer when it started is one the
        // user chose to bowl on without, and it stays on offer at every over after
        if (controls.newBall && !run.newBallOffered) {
            return "the new ball is due";
        }
        if (run.stopping && run.played !== run.total) {
            return "you stopped play";
        }
        return null;
    }

    // Leaves the decision play is waiting on to the captain, or stops if the user would rather make it
    function decide(state) {
        if (run.stopping) {
            end("you stopped play");
        } else if (run.mode === "wicket" && state.needsBatter) {
            end("a wicket fell");
        } else if (!run.captain) {
            end(state.needsBatter ? "a wicket fell" : "there's a decision to review");
        } else {
            var message = state.replacement ? "Your captain is choosing a concussion replacement"
                    : state.needsBatter ? "Your captain is choosing the next batter"
                    : "Your captain is deciding whether to review";
            showStatus(message);
            options.announce(message + ".");
            run.request = "captain";
            wait(false, options.captain);
        }
    }

    // Sends the next request once the pause is over
    function wait(atBreak, next) {
        run.timer = setTimeout(function () {
            run.timer = null;
            next();
        }, options.pause(atBreak));
        options.changed();
    }

    function begin() {
        var mode = $("#playMode").val();
        run = {
            mode: mode, total: UNTIL[mode] ? null : Number(mode), captain: $("#playCaptain").prop("checked"),
            played: 0, wickets: wicketsDown(), timer: null, stopping: false, request: "over",
            newBallOffered: newBallOffered()
        };
        showButton();
        showStatus(playing());
        options.bowlFirst();
    }

    function stop() {
        if (!run) {
            return;
        }
        // Between requests there's nothing to wait for. Otherwise the one under way is seen through. Stopping during a
        // break leaves it on screen, for the user to resume play as usual
        if (run.timer) {
            end("you stopped play");
        } else {
            run.stopping = true;
            showStatus("Stopping when this over is done");
        }
    }

    return {
        start: function () {
            $("#playOvers").on("click", function () {
                if (run) {
                    stop();
                } else {
                    begin();
                }
            });
            $("#playMode, #playCaptain").on("change", showHint);
            showHint();
        },

        stop: stop,

        // Call once the page shows where a reply, or a refusal, has left things
        overShown: function (state) {
            if (!run || run.timer) {
                return;
            }
            if (state.error) {
                end(run.request === "captain" ? "your captain couldn't decide" : "the over couldn't be bowled");
                return;
            }
            if (waitingOnUser(state)) {
                decide(state);
                return;
            }
            // The over is finished. One that waited on the captain is counted only now, as the captain's reply
            // bowls the rest of the same over, never a new one
            run.played++;
            var reason = stopReason(state, state.wickets > run.wickets);
            run.wickets = state.wickets;
            run.newBallOffered = Boolean(state.controls && state.controls.newBall);
            if (reason || run.played === run.total) {
                end(reason);
                return;
            }
            var atBreak = Boolean(state.intervalTitle);
            showStatus(atBreak ? state.intervalTitle + ". Play goes on shortly" : playing());
            wait(atBreak, function () {
                if (atBreak) {
                    options.resume();
                }
                showStatus(playing());
                run.request = "over";
                options.bowlNext(state);
            });
        },

        // Whether the run will leave the decision this reply waits on to the captain, so the user needn't be asked
        captainDecides: captainDecides,

        // Gives up on the run without a word, e.g. because the connection has gone
        cancel: function () {
            if (run) {
                discard();
                showStatus("");
            }
        },

        // Removes the message about the last run
        clearStatus: function () {
            showStatus("");
        },

        active: function () {
            return run !== null;
        }
    };
}
