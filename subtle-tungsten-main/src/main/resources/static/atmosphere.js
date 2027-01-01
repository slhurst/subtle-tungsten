// Adds to the innings page as app.js replays it: the ground, effects on the scoreboard for each ball's moment, and
// sound. It only listens for the page's events, so play goes on the same without it:
//   ballsShown(balls, from, to)  an over is shown up to index `to`, of which the balls from `from` are new
//   ballsCaughtUp(balls)         an over is shown as it stands, without being replayed
//   momentCue(ball, cue, settles)  a ball's moment, being watched in 3D, has got to a cue of its script. `settles` is
//                                whether it's the one that shows the result
//   fieldShown(field)            everything is shown, so the field is the one for the next ball

// How long a flourish stays up on the scoreboard, in ms
var FLOURISH_TIME = 1600;
// The flourish each kind of moment gets. A dropped chance gets none, and a review only the wicket it ends in
var FLOURISHES = { RESULT: "result", MILESTONE: "milestone", RECORD: "milestone", WICKET: "wicket", SIX: "six", FOUR: "four" };

var sound = createSound();
var flourishTimer = null;

function clearFlourish() {
    clearTimeout(flourishTimer);
    $(".scoreboard").removeClass("flourish-result flourish-milestone flourish-wicket flourish-six flourish-four");
    $(".flourish-badge").remove();
}

// "result", "milestone", "wicket", "six" or "four", or undefined for a ball that gets no flourish. The server decides
// which balls are moments, as only it knows a fifty or the winning runs
function flourishOf(ball) {
    if (!ball.moment) {
        return undefined;
    }
    return ball.moment.kind === "REVIEW" && ball.wicket ? "wicket" : FLOURISHES[ball.moment.kind];
}

// What the badge says of a milestone: the ball only says that it is one
function milestoneOf(ball) {
    if (ball.moment.kind === "RECORD") {
        return "RECORD!";
    }
    if (ball.wicket && !/^run out/.test(ball.dismissal)) {
        return "FIVE WICKETS!";
    }
    var batter = [ball.striker, ball.nonStriker].find(function (at) {
        return at && at.name === ball.batter;
    });
    return !batter ? "MILESTONE!" : batter.score >= 100 ? "HUNDRED!" : "FIFTY!";
}

function badgeOf(ball, kind) {
    return kind === "result" ? "THAT'S THE MATCH!" : kind === "milestone" ? milestoneOf(ball) : kind.toUpperCase() + "!";
}

// There are no sounds of their own for a milestone or a result, so they borrow the nearest
function soundOf(ball, kind) {
    var struck = ballKind(ball);
    if (kind === "result") {
        return struck === "wicket" ? "wicket" : "six";
    }
    if (kind === "milestone") {
        return struck === "other" ? "four" : struck;
    }
    return kind;
}

// What the crowd alone makes of a ball, by the sound that has the bat or the stumps in it too
var REACTIONS = { four: "cheer", six: "roar", wicket: "groan" };
// The ball whose result has been heard in 3D, or null
var heard = null;

// The sounds of a cue in a ball's 3D moment. Nothing sounds of the result until the cue that settles it
function soundsAt(ball, cue, settles) {
    var sounds = [];
    if (cue.kind === "BAT" && ["LEAVE", "MISS", "PADDED", "FLINCH"].indexOf(cue.detail) < 0) {
        sounds.push("bat");
    } else if (cue.kind === "BLOW") {
        sounds.push("blow");
    } else if (cue.kind === "STUMPS") {
        sounds.push("stumps");
    } else if (cue.kind === "APPEAL") {
        sounds.push("appeal");
    } else if (cue.kind === "CELEBRATE" && cue.detail) {
        // The celebration of a milestone or a win, and not only of the wicket
        sounds.push(cue.detail === "WIN" ? "roar" : "applause");
    }
    var kind = flourishOf(ball);
    if (settles && kind && cue.kind !== "CELEBRATE") {
        sounds.push(REACTIONS[soundOf(ball, kind)]);
    }
    return sounds;
}

$(document).on("momentCue", function (e, ball, cue, settles) {
    soundsAt(ball, cue, settles).forEach(sound.play);
    if (settles) {
        heard = ball;
    }
});

// kind: as flourishOf gives it
function showFlourish(ball, kind) {
    var scoreboard = $(".scoreboard");
    // Reading the width restarts the animation if the last ball got the same effect
    void scoreboard.width();
    scoreboard.addClass("flourish-" + kind);
    // Screen readers are told the result by app.js already
    scoreboard.append($("<div>").addClass("flourish-badge").attr("aria-hidden", "true").text(badgeOf(ball, kind)));
    flourishTimer = setTimeout(clearFlourish, FLOURISH_TIME);
}

// When several balls are shown at once, only the heaviest moment among them gets an effect, and of two as heavy the
// later
function highlightOf(balls) {
    return balls.filter(flourishOf).reduce(function (heaviest, ball) {
        return heaviest && heaviest.moment.weight > ball.moment.weight ? heaviest : ball;
    }, null);
}

$(document).on("ballsShown", function (e, balls, from, to) {
    var shown = balls.slice(from, to);
    drawGround(balls.slice(0, to));
    clearFlourish();
    var highlight = highlightOf(shown);
    // Watched in 3D, it was heard as it was seen
    var silent = shown.indexOf(heard) >= 0;
    heard = null;
    if (highlight) {
        var kind = flourishOf(highlight);
        showFlourish(highlight, kind);
        if (!silent) {
            sound.play(soundOf(highlight, kind));
        }
    } else if (!silent && shown.some(function (ball) {
        // Wides and byes, e.g. 1wd or 4b, go past everything, so make no sound. A leg bye knocks off the body
        return ball.shot && !/(wd|\db)$/.test(ball.symbol);
    })) {
        sound.play("bat");
    }
});

$(document).on("fieldShown", function (e, field) {
    // The fielder the latest ball went to stays picked out if they haven't moved
    showField(field, $("#groundField .fielder-active").attr("data-position"));
});

$(document).on("ballsCaughtUp", function (e, balls) {
    drawGround(balls);
});

$(function () {
    $("#soundControl").toggleClass("hidden", !sound.supported());
    $("#soundToggle").prop("checked", sound.on()).on("change", function () {
        sound.set(this.checked);
        // A sample, once the browser has let sound start
        setTimeout(function () {
            sound.play("bat");
        }, 100);
    });
    // A remembered choice can't take effect until the user does something on this page
    $(document).on("click keydown", sound.wake);
});
