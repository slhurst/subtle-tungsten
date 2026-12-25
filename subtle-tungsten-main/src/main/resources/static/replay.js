// Replays the balls of an over one at a time. The server bowls a whole over at once and sends every ball of it, so this
// keeps track of which balls the page has seen, queues the new ones, and shows them at the speed the user has chosen.

// How long to leave between balls, and how long the last ball of an innings stays up before the page moves on, in ms
var REPLAY_SPEEDS = {
    instant: { betweenBalls: 0, endOfInnings: 1500 },
    normal: { betweenBalls: 900, endOfInnings: 2000 },
    slow: { betweenBalls: 1800, endOfInnings: 3000 }
};

// show(balls, from, to, watched) is called to show an over up to index `to`, of which the balls from `from` are new.
// watched says the ball is being shown on its own, in its turn, rather than with the rest of the over at once. Then
// show may hold the replay up, e.g. while a ball's moment is played in 3D, by returning a promise: the next ball waits
// until it's kept, and then the usual time. A broken promise holds nothing up.
// holds(ball) says whether show would hold the replay up on that ball if it were watched. The instant speed shows an
// over at once but for those balls, which it shows in their turn, so a key moment is played at every speed
function createReplay(show, holds) {
    holds = holds || function () {
        return false;
    };
    // Storage can be unavailable, e.g. in a private window, in which case the choice lasts for the page only
    var speed = null;
    try {
        speed = localStorage.getItem("replaySpeed");
    } catch (e) {
        // Use the default until the user chooses
    }
    if (!REPLAY_SPEEDS.hasOwnProperty(speed)) {
        speed = window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "normal";
    }

    // The latest over seen, counting from 1, and how many of its deliveries
    var seen = { over: 0, count: 0 };
    // The replay in progress, or null
    var current = null;
    var timer = null;

    // The index of the first of these balls, all of one over, that hasn't been seen; their number if all have
    function firstNew(balls) {
        if (balls.length === 0 || balls[0].over < seen.over) {
            return balls.length;
        }
        return balls[0].over > seen.over ? 0 : Math.min(seen.count, balls.length);
    }

    function isNew(balls) {
        return firstNew(balls) < balls.length;
    }

    function markSeen(balls) {
        if (isNew(balls)) {
            seen = { over: balls[0].over, count: balls.length };
        }
    }

    // Shows the balls up to index `to`, and then waits before the next: once what's shown lets go, if it holds on
    function showUpTo(to, watched) {
        var from = current.next;
        current.next = to;
        // Showing the rest of the over lets go of any ball being held on to
        current.hold = null;
        var held = show(current.balls, from, to, watched);
        if (!watched || !held || typeof held.then !== "function") {
            wait();
            return;
        }
        var replaying = current;
        var hold = {};
        current.hold = hold;
        var release = function () {
            // By now the replay may have been cancelled, or have moved on without waiting
            if (current === replaying && current.hold === hold) {
                current.hold = null;
                wait();
            }
        };
        held.then(release, release);
    }

    function step() {
        if (current.next === current.balls.length) {
            finish();
            return;
        }
        if (speed === "instant") {
            var held = nextHeld();
            if (held < 0) {
                showUpTo(current.balls.length, false);
            } else if (held > current.next) {
                // The balls before it at once, and then, as the wait is nothing, the ball itself in its turn
                showUpTo(held, false);
            } else {
                showUpTo(held + 1, true);
            }
        } else {
            showUpTo(current.next + 1, true);
        }
    }

    // The index of the next ball to be shown that would hold the replay up, or -1 if none would
    function nextHeld() {
        for (var i = current.next; i < current.balls.length; i++) {
            if (holds(current.balls[i])) {
                return i;
            }
        }
        return -1;
    }

    // Waits before the next ball. The last needs no pause after it, unless the page is about to move on
    function wait() {
        clearTimeout(timer);
        if (current.next < current.balls.length) {
            timer = setTimeout(step, REPLAY_SPEEDS[speed].betweenBalls);
        } else if (current.endsInnings) {
            timer = setTimeout(finish, REPLAY_SPEEDS[speed].endOfInnings);
        } else {
            finish();
        }
    }

    function finish() {
        var done = current.done;
        cancel();
        done();
    }

    function cancel() {
        clearTimeout(timer);
        current = null;
    }

    return {
        firstNew: firstNew,
        isNew: isNew,
        markSeen: markSeen,
        cancel: cancel,

        // Shows the balls from index `from` on, the first straight away, then calls done
        play: function (balls, from, endsInnings, done) {
            cancel();
            markSeen(balls);
            current = { balls: balls, next: from, endsInnings: endsInnings, done: done, hold: null };
            step();
        },

        // Shows the rest at once. At the end of an innings they stay up for a moment; skipping again moves straight on
        skip: function () {
            if (!current) {
                return;
            }
            if (current.next === current.balls.length) {
                finish();
                return;
            }
            showUpTo(current.balls.length, false);
        },

        // Whether the replay is waiting for the ball it last showed to let go
        holding: function () {
            return current !== null && current.hold !== null;
        },

        active: function () {
            return current !== null;
        },

        endsInnings: function () {
            return current !== null && current.endsInnings;
        },

        speed: function () {
            return speed;
        },

        // Takes effect straight away on a replay in progress, except that a ball being held on to is seen out
        setSpeed: function (choice) {
            speed = choice;
            try {
                localStorage.setItem("replaySpeed", choice);
            } catch (e) {
                // The choice isn't remembered, but still applies to this page
            }
            if (current && !current.hold) {
                wait();
            }
        }
    };
}

// What happened off a ball, e.g. "13.4 JM Anderson to HM Amla: FOUR"
function describeBall(ball) {
    return (ball.over - 1) + "." + ball.ball + " " + ball.bowler + " to " + ball.batter + ": " + describeOutcome(ball);
}

function describeOutcome(ball) {
    var count = function (n, noun) {
        return n + " " + noun + (n === 1 ? "" : "s");
    };
    // The symbol starts with the runs, if there were any, and ends with the kind of extra, if it was one
    var runs = parseInt(ball.symbol, 10) || 0;
    if (ball.wicket) {
        return (runs ? count(runs, "run") + ", then " : "") + "WICKET! " + ball.dismissed + " " + ball.dismissal;
    }
    switch (ball.symbol.replace(/^\d+/, "")) {
        case "wd":
            return runs === 1 ? "wide" : "wide, " + count(runs, "run");
        case "nb":
            return "no-ball, " + count(runs, "run");
        case "b":
            return count(runs, "bye");
        case "lb":
            return count(runs, "leg bye");
        case "p":
            return count(runs, "penalty run");
        default:
            return runs === 0 ? "no run" : runs === 4 ? "FOUR" : runs === 6 ? "SIX" : count(runs, "run");
    }
}
