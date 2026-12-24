// Draws the pitch map beside the ground (see partials/ground.mustache): what can be seen on the pitch, and where the
// over's balls landed. The server measures every place from the stumps at its own end, with the line as a bowler sees
// it when bowling towards that end.

// The picture's middle, the stumps at each end, how far apart the stumps really are, and the scale across, which is
// much wider than the scale along so that lines can be told apart
var PITCH_MAP = { middle: 40, top: 12, bottom: 188, lengthM: 20.12, unitsPerCm: .35 };
PITCH_MAP.unitsPerMetre = (PITCH_MAP.bottom - PITCH_MAP.top) / PITCH_MAP.lengthM;

// What the latest state said can be seen, and the balls of the over shown so far
var pitchState = null;
var pitchBalls = [];

// Where a place goes in the picture. The end being batted at is at the bottom, where a bowler coming down the picture
// has their right on its left
function pitchPoint(facing, end, fromStumpsM, lineCm) {
    var batting = end === facing;
    // Balls far too wide, and full tosses, which would land behind the stumps, are kept just inside the picture
    var across = Math.max(-34, Math.min(34, lineCm * PITCH_MAP.unitsPerCm));
    var along = Math.max(0, fromStumpsM) * PITCH_MAP.unitsPerMetre;
    return {
        x: PITCH_MAP.middle + (batting ? -across : across),
        y: batting ? PITCH_MAP.bottom - along : PITCH_MAP.top + along
    };
}

function drawMark(group, facing, mark) {
    var centre = pitchPoint(facing, mark.end, mark.fromStumpsM, mark.lineCm);
    var width = mark.widthCm * PITCH_MAP.unitsPerCm;
    var height = mark.lengthM * PITCH_MAP.unitsPerMetre;
    var kind = "pitch-" + mark.kind.toLowerCase().replace(/_/g, "-");
    if (mark.kind === "CRACK") {
        // A jagged line along the longer side of the area it covers
        var upright = height >= width;
        var points = [0, 1, 2, 3, 4].map(function (i) {
            var along = i / 4 - .5;
            var aside = i % 2 ? .2 : -.2;
            return (centre.x + width * (upright ? aside : along)) + " " + (centre.y + height * (upright ? along : aside));
        });
        group.appendChild(svgElement("path", { "class": kind, d: "M" + points.join("L") }));
        return;
    }
    var patch = svgElement("ellipse", { "class": kind, cx: centre.x, cy: centre.y, rx: width / 2, ry: height / 2 });
    if (mark.kind === "ROUGH") {
        // Deeper rough is darker, though even the shallowest that shows can be made out
        patch.setAttribute("fill-opacity", Math.min(.85, .25 + mark.strength));
    }
    group.appendChild(patch);
}

function drawPitchMap() {
    var marks = document.getElementById("pitchMarks");
    var dots = document.getElementById("pitchBalls");
    if (!marks || !dots) {
        return;
    }
    var latest = pitchBalls[pitchBalls.length - 1];
    // Ends swap every over, so the over being replayed says which way round to draw, ahead of the next state
    var facing = latest && latest.landing ? latest.landing.end : pitchState && pitchState.facing;
    marks.textContent = "";
    (pitchState ? pitchState.marks : []).forEach(function (mark) {
        drawMark(marks, facing, mark);
    });
    dots.textContent = "";
    pitchBalls.forEach(function (ball, i) {
        if (!ball.landing) {
            return;
        }
        var spot = pitchPoint(facing, ball.landing.end, ball.landing.fromStumpsM, ball.landing.lineCm);
        var last = i === pitchBalls.length - 1;
        var classes = "pitched pitched-" + ballKind(ball) + (last ? " pitched-latest" : "")
                + (ball.landing.fromStumpsM <= 0 ? " pitched-full-toss" : "");
        dots.appendChild(svgElement("circle", { "class": classes, cx: spot.x, cy: spot.y, r: last ? 3.5 : 2.5 }));
    });
    $("#pitchCaption").text(describeLengths(pitchBalls));
}

// The lengths the pitch map's dots show, in words, as its picture is hidden from screen readers and tells them apart
// only by where the dots are. The server names each ball's length, which depends on the bowler's pace
var LENGTH_ORDER = ["full toss", "yorker", "full", "good length", "back of a length", "short"];

function describeLengths(balls) {
    var counts = {};
    // Anything but the bowler's stock ball, in the order they were first bowled
    var variations = {};
    balls.forEach(function (ball) {
        if (ball.landing && ball.landing.length) {
            counts[ball.landing.length] = (counts[ball.landing.length] || 0) + 1;
        }
        if (ball.landing && ball.landing.variation) {
            variations[ball.landing.variation] = (variations[ball.landing.variation] || 0) + 1;
        }
    });
    var said = LENGTH_ORDER.filter(function (length) {
        return counts[length];
    }).map(function (length) {
        return counts[length] + " " + length;
    });
    var varied = Object.keys(variations).map(function (kind) {
        return variations[kind] + " " + (variations[kind] > 1 ? kind.replace(/y$/, "ie") + "s" : kind);
    });
    return (said.length ? "Where this over's balls landed: " + said.join(", ") + "." : "")
            + (varied.length ? " Among them " + varied.join(", ") + "." : "");
}

// Called with each state reply, once any replay of it is over
function showPitch(pitch) {
    pitchState = pitch;
    drawPitchMap();
}

// The balls themselves arrive as they do for the ground (see atmosphere.js)
$(document).on("ballsShown", function (e, balls, from, to) {
    pitchBalls = balls.slice(0, to);
    drawPitchMap();
});

$(document).on("ballsCaughtUp", function (e, balls) {
    pitchBalls = balls;
    drawPitchMap();
});
