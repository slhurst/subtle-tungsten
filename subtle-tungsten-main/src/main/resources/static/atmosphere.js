// Adds to the innings page as app.js replays it: the ground, effects on the scoreboard for wickets and boundaries, and
// sound. It only listens for the page's events, so play goes on the same without it:
//   ballsShown(balls, from, to)  an over is shown up to index `to`, of which the balls from `from` are new
//   ballsCaughtUp(balls)         an over is shown as it stands, without being replayed
//   fieldShown(field)            everything is shown, so the field is the one for the next ball

// How long a wicket or boundary stays up on the scoreboard, in ms
var FLOURISH_TIME = 1600;
// Rarest first: when several balls are shown at once, only the first of these among them gets an effect
var HIGHLIGHTS = ["wicket", "six", "four"];

var sound = createSound();
var flourishTimer = null;

function clearFlourish() {
    clearTimeout(flourishTimer);
    $(".scoreboard").removeClass("flourish-wicket flourish-six flourish-four");
    $(".flourish-badge").remove();
}

// kind: one of HIGHLIGHTS
function showFlourish(kind) {
    var scoreboard = $(".scoreboard");
    // Reading the width restarts the animation if the last ball got the same effect
    void scoreboard.width();
    scoreboard.addClass("flourish-" + kind);
    // Screen readers are told the result by app.js already
    scoreboard.append($("<div>").addClass("flourish-badge").attr("aria-hidden", "true").text(kind.toUpperCase() + "!"));
    flourishTimer = setTimeout(clearFlourish, FLOURISH_TIME);
}

function highlightOf(balls) {
    var kinds = balls.map(ballKind);
    return HIGHLIGHTS.find(function (kind) {
        return kinds.indexOf(kind) >= 0;
    });
}

$(document).on("ballsShown", function (e, balls, from, to) {
    var shown = balls.slice(from, to);
    drawGround(balls.slice(0, to));
    clearFlourish();
    var highlight = highlightOf(shown);
    if (highlight) {
        showFlourish(highlight);
        sound.play(highlight);
    } else if (shown.some(function (ball) {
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
