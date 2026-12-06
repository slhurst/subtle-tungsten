// Plays several overs in a row, one request at a time, so each is replayed as usual. It stops early when something
// happens that the user may want to act on: a wicket, a break, a milestone or a refusal. The end of the innings needs
// no check, as the page then moves on.

// options.bowlFirst() and options.bowlNext(state) ask for an over; options.pause() is how long to leave between overs,
// in ms; options.changed() is called when what's enabled may have changed; options.announce(text) tells screen readers
function createOverRun(options) {
    // The run in progress, or null
    var run = null;

    function showStatus(text) {
        $("#playStatus").text(text).toggleClass("hidden", !text);
    }

    function showButton() {
        $("#playOvers").text(run ? "Stop" : "Play overs");
    }

    function overs(n) {
        return n + (n === 1 ? " over" : " overs");
    }

    function discard() {
        clearTimeout(run.timer);
        run = null;
        showButton();
    }

    // reason: why the run stopped, or null if it played everything asked for
    function end(reason) {
        var message = reason ? "Stopped after " + run.played + " of " + overs(run.total) + ": " + reason
                : "Played " + overs(run.played);
        discard();
        showStatus(message);
        options.announce(message + ".");
        options.changed();
    }

    // Why play should stop after the over a reply describes, or null if it can carry on
    function stopReason(state) {
        if (state.reviews && state.reviews.decision) {
            return "there's a decision to review";
        }
        if (state.needsBatter || (state.balls || []).some(function (ball) { return ball.wicket; })) {
            return "a wicket fell";
        }
        return state.intervalTitle || (state.controls && state.controls.milestone) || null;
    }

    function begin() {
        run = { total: Number($("#playCount").val()), played: 0, timer: null, stopping: false };
        showButton();
        showStatus("Playing over 1 of " + run.total);
        options.bowlFirst();
    }

    function stop() {
        if (!run) {
            return;
        }
        // Between overs there's nothing to wait for. Otherwise the over under way is seen through
        if (run.timer) {
            end("you stopped play");
        } else {
            run.stopping = true;
            showStatus("Stopping after this over");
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
        },

        stop: stop,

        // Call once the page shows where an over, or a refusal, has left things
        overShown: function (state) {
            if (!run || run.timer) {
                return;
            }
            if (state.error) {
                end("the over couldn't be bowled");
                return;
            }
            run.played++;
            var reason = stopReason(state);
            if (!reason && run.stopping && run.played < run.total) {
                reason = "you stopped play";
            }
            if (reason || run.played === run.total) {
                end(reason);
                return;
            }
            run.timer = setTimeout(function () {
                run.timer = null;
                showStatus("Playing over " + (run.played + 1) + " of " + run.total);
                options.bowlNext(state);
            }, options.pause());
            options.changed();
        },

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
