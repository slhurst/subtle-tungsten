// Draws the paths of the balls of an over on the picture of the ground (see partials/ground.mustache). The server says
// which way each ball went and how far, as its "shot".

// Where the striker stands, and the boundary rope, in the picture's coordinates
var GROUND = { striker: { x: 100, y: 112 }, centre: { x: 100, y: 100 }, rope: 88 };

// The point a ball reaches: reach is a percentage of the way from the striker to the rope on that bearing
function shotEnd(shot) {
    var angle = shot.bearing * Math.PI / 180;
    var dx = Math.sin(angle);
    var dy = -Math.cos(angle);
    var fromCentreX = GROUND.striker.x - GROUND.centre.x;
    var fromCentreY = GROUND.striker.y - GROUND.centre.y;
    var along = fromCentreX * dx + fromCentreY * dy;
    var toRope = -along + Math.sqrt(along * along - fromCentreX * fromCentreX - fromCentreY * fromCentreY
            + GROUND.rope * GROUND.rope);
    // Beyond the rope there's only a little room in the picture, so a six's extra distance is shrunk to fit
    var share = Math.min(shot.reach, 100) / 100 + Math.max(shot.reach - 100, 0) * .004;
    return { x: GROUND.striker.x + dx * toRope * share, y: GROUND.striker.y + dy * toRope * share };
}

// "wicket", "six", "four" or "other"
function ballKind(ball) {
    if (ball.wicket) {
        return "wicket";
    }
    var runs = parseInt(ball.symbol, 10);
    // A no-ball's symbol counts the one-run penalty too, so a boundary off one reads 5nb or 7nb
    if (/nb$/.test(ball.symbol)) {
        runs -= 1;
    } else if (/wd$/.test(ball.symbol)) {
        // Wides to the rope aren't celebrated
        return "other";
    }
    // Byes and leg byes to the rope aren't hit there, but are still four
    return runs === 6 ? "six" : runs === 4 ? "four" : "other";
}

function svgElement(name, attributes) {
    var element = document.createElementNS("http://www.w3.org/2000/svg", name);
    Object.keys(attributes).forEach(function (key) {
        element.setAttribute(key, attributes[key]);
    });
    return element;
}

function drawShot(group, ball, latest) {
    var start = GROUND.striker;
    var end = shotEnd(ball.shot);
    // A ball in the air is drawn as a curve, bowed to one side of the straight line
    var path = "M" + start.x + " " + start.y + (ball.shot.aerial
            ? "Q" + ((start.x + end.x) / 2 - (end.y - start.y) * .2) + " " + ((start.y + end.y) / 2 + (end.x - start.x) * .2)
            : "L") + " " + end.x + " " + end.y;
    var shot = svgElement("g", { "class": "shot shot-" + ballKind(ball) + (latest ? " shot-latest" : "") });
    shot.appendChild(svgElement("path", { d: path, pathLength: 1 }));
    shot.appendChild(svgElement("circle", { cx: end.x, cy: end.y, r: latest ? 3.5 : 2 }));
    group.appendChild(shot);
}

// Draws the fielders in a group of their own. Each is placed as a shot's end is, by bearing and reach, and is marked
// with its position's name in data-position, so that others can pick them out or listen for clicks
function drawFielders(group, fielders) {
    group.textContent = "";
    fielders.forEach(function (fielder) {
        var at = shotEnd(fielder);
        var dot = svgElement("circle", { "class": "fielder", cx: at.x, cy: at.y, r: 2.3,
            "data-position": fielder.position });
        var title = svgElement("title", {});
        title.textContent = fielder.label + (fielder.name ? ": " + fielder.name : "");
        dot.appendChild(title);
        group.appendChild(dot);
    });
}

// Shows a field as the server describes it, picking out the position the latest ball went to, if any
function showField(field, wentTo) {
    var group = document.getElementById("groundField");
    if (!group || !field) {
        return;
    }
    drawFielders(group, field.fielders);
    $(group).children('[data-position="' + wentTo + '"]').addClass("fielder-active");
    $("#fieldCaption").text("Field: " + field.label);
    showWind(field.wind);
}

// Points the arrow in the corner of the picture the way the wind blows for the field's over. It comes with the field as
// the wind blows the other way across the picture from the other end. There's none in a calm
function showWind(wind) {
    $("#groundWind").toggleClass("hidden", !wind);
    if (wind) {
        $("#groundWindArrow").attr("transform", "rotate(" + wind.bearing + ")");
        $("#groundWindMph").text(wind.mph + " mph");
    }
}

// Shows the balls of one over bowled so far, the last of them picked out
function drawGround(balls) {
    var group = document.getElementById("groundShots");
    if (!group || balls.length === 0) {
        return;
    }
    group.textContent = "";
    balls.forEach(function (ball, i) {
        if (ball.shot) {
            drawShot(group, ball, i === balls.length - 1);
        }
    });
    var last = balls[balls.length - 1];
    showField(last.field, last.shot && last.shot.position);
    document.getElementById("groundCaption").textContent = (last.over - 1) + "." + last.ball + " " + last.batter + ": "
            + describeOutcome(last) + (last.shot ? " (" + (last.shot.played ? last.shot.played + ", " : "") + last.shot.region + ")" : "");
}

// Shows or hides the picture, leaving the line in words under it either way
function showGroundPicture(show) {
    $("#groundPicture").toggleClass("hidden", !show);
    $("#groundToggle").attr("aria-expanded", String(show));
}

$(function () {
    // The same width as where the page drops to one column (see insight.css). Only how the page starts depends on it
    showGroundPicture(!window.matchMedia("(max-width: 991.98px)").matches);
    $("#groundToggle").on("click", function () {
        showGroundPicture($("#groundPicture").hasClass("hidden"));
    });
});
