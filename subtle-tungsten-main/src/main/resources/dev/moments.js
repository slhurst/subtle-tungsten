// The development page for key moments (docs/3d-moments.md): it plays a script of each kind on the stage, so that the
// drawing can be looked at without playing a match until one of each turns up.
//
// ?moment=six&hand=left&bowler=spin&arm=left&category=women chooses what is played. Adding w=3.5 shows the one
// frame that many seconds into watching it, and t=2600 the frame at that time in the script, as a picture, which is how
// a headless browser's screenshot gets something to show. camera=SIDE_ON films it all with one camera, and
// from=1,2,3&at=0,1,9&fov=20 with one put anywhere. stroke=PULL has the striker play that stroke at the ball, and
// reach=1.6 has the catch taken that far from where the catcher stands, which is a dive. sky=RAIN changes the weather.
// played=1 plays the moment through and then shows its last frame and how it ended, salute=1 has the striker raise the
// bat after a six, and script=/some.json plays a script fetched from there instead of a made-up one.
//
// None of the scripts is written here. The page asks the server's director for its script of a made-up ball
// (/dev/moments/script/runOut, from DevMomentBalls), so what is shown, cameras and all, is what a match would send. A
// season's moments (the title, the cup and promotion) are the director's too (/dev/moments/season/cup), at a ground it
// makes up for them, since where the side celebrates depends on where the stands are; seed=7 asks for another of the
// same kind.

// The kinds of ball there are, which DevMomentBalls makes, and a season's moments
const TITLES = {
    bowled: "Bowled", lbw: "LBW", caughtSlip: "Caught at slip", caughtDeep: "Caught in the deep",
    caughtBehind: "Caught behind", four: "Four", six: "Six", reviewOut: "Review: out",
    reviewOverturned: "Review: out after all", reviewLeg: "Review: pitched outside leg",
    reviewOff: "Review: struck outside off", reviewMissing: "Review: missing", reviewCall: "Review: umpire\u2019s call",
    reviewCatch: "Review: catch behind", stumped: "Stumped", missedStumping: "Missed stumping", runOut: "Run out",
    runOutDirect: "Run out, direct hit", runOutSecond: "Run out going for two",
    runOutThird: "Run out going for three", dropped: "Dropped",
    droppedSlip: "Dropped at slip", hitWicket: "Hit wicket", fifty: "Fifty", hundred: "Hundred with a four",
    fiveFor: "Five wickets", winningRuns: "Winning runs", finalWicket: "Final wicket", ramp: "Ramp for four",
    reverseSweep: "Reverse sweep for four", switchHit: "Switch hit for six", noBall: "Four off a no-ball",
    hitOnBody: "Hit in the ribs", hitOnHead: "Hit on the helmet", hitOnGlove: "Hit on the gloves, for a single",
    seasonLeague: "Season: the title",
    seasonCup: "Season: the cup", seasonPromotion: "Season: promotion"
};
// The scripts of a season's moments, by what the server calls each. They come with a ground of their own, which the
// chosen ground doesn't replace
const SEASON = { seasonLeague: "league", seasonCup: "cup", seasonPromotion: "promotion" };

// Made-up grounds, as the server would send them for a league fixture (MomentScript.MomentGround), and the kits of
// the sides playing there. A stand's rows and length give its capacity, at two seats to the metre
const GROUNDS = {
    tiny: {
        boundaryM: 58, floodlights: "NONE", sky: "CLEAR", light: "DAY",
        crowd: { home: "#2e7d4f", away: "#c9a227", homeShare: .85 },
        stands: [{ name: "The Bank", fromDeg: -9, toDeg: 9, rows: 6, state: "OPEN", fill: .7 }],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#2e7d4f" },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#c9a227" }
    },
    big: {
        boundaryM: 74, floodlights: "OFF", sky: "CLEAR", light: "DAY",
        crowd: { home: "#1b4d8f", away: "#b3202a", homeShare: .8 },
        stands: [
            { name: "Pavilion Stand", fromDeg: -38, toDeg: 38, rows: 36, state: "OPEN", fill: 1 },
            { name: "East Stand", fromDeg: 44, toDeg: 112, rows: 32, state: "OPEN", fill: 1 },
            { name: "Nursery End", fromDeg: 118, toDeg: 186, rows: 34, state: "OPEN", fill: 1 },
            { name: "Grand Stand", fromDeg: 192, toDeg: 262, rows: 36, state: "OPEN", fill: 1 },
            { name: "West Terrace", fromDeg: 268, toDeg: 316, rows: 24, state: "OPEN", fill: 1 }
        ],
        boards: [
            { name: "Quillgate Brewery", colour: "#1d1d1b", trim: "#e5b13a" },
            { name: "Heronfold Insurance", colour: "#0b3d91", trim: "#ffffff" },
            { name: "Wrenmere Motors", colour: "#c8102e", trim: "#ffffff" }
        ],
        batting: { shirt: "#1b4d8f", trousers: "#1b4d8f", cap: "#f2c200",
            sponsor: { name: "Heronfold Insurance", colour: "#0b3d91", trim: "#ffffff" } },
        fielding: { shirt: "#b3202a", trousers: "#b3202a", cap: "#f4f4f4",
            sponsor: { name: "Amberholt Cider", colour: "#f2c400", trim: "#1d1d1b" } }
    },
    night: {
        boundaryM: 68, floodlights: "ON", sky: "CLEAR", light: "NIGHT",
        crowd: { home: "#d4581a", away: "#5b2a86", homeShare: .7 },
        stands: [
            { name: "Members Stand", fromDeg: -30, toDeg: 30, rows: 28, state: "OPEN", fill: .95 },
            { name: "River End", fromDeg: 60, toDeg: 115, rows: 22, state: "OPEN", fill: .95 },
            { name: "Town End", fromDeg: 150, toDeg: 210, rows: 26, state: "OPEN", fill: .95 },
            { name: "Popular Side", fromDeg: 245, toDeg: 300, rows: 18, state: "OPEN", fill: .95 }
        ],
        boards: [{ name: "Plovershaw Energy", colour: "#00857c", trim: "#ffffff" }],
        batting: { shirt: "#d4581a", trousers: "#d4581a", cap: "#1a1a1a",
            sponsor: { name: "Plovershaw Energy", colour: "#00857c", trim: "#ffffff" } },
        fielding: { shirt: "#5b2a86", trousers: "#5b2a86", cap: "#f2c200" }
    },
    building: {
        boundaryM: 66, floodlights: "NONE", sky: "CLOUDY", light: "DAY",
        crowd: { home: "#7b1e3a", away: "#1f6f6b", homeShare: .85 },
        stands: [
            { name: "Members Stand", fromDeg: -25, toDeg: 25, rows: 16, state: "OPEN", fill: .6 },
            { name: "Church End", fromDeg: 150, toDeg: 195, rows: 22, state: "CLOSED", fill: 0 },
            { name: "New Stand", fromDeg: 205, toDeg: 255, rows: 20, state: "BUILDING", fill: 0 },
            { name: "Poplar Terrace", fromDeg: 285, toDeg: 320, rows: 9, state: "OPEN", fill: .6 }
        ],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#7b1e3a" },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#1f6f6b" }
    },
    overcast: {
        boundaryM: 70, floodlights: "OFF", sky: "OVERCAST", light: "DAY",
        crowd: { home: "#1b4d8f", away: "#7b1e3a", homeShare: .9 },
        stands: [
            { name: "Long Room Stand", fromDeg: -22, toDeg: 22, rows: 17, state: "OPEN", fill: .3 },
            { name: "Market End", fromDeg: 160, toDeg: 200, rows: 15, state: "OPEN", fill: .3 },
            { name: "Poplar Terrace", fromDeg: 250, toDeg: 290, rows: 14, state: "OPEN", fill: .3 }
        ],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#7b1e3a",
            sponsor: { name: "Larchbank Dairies", colour: "#7a1f2b", trim: "#f3e5c0" } },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#1b4d8f" }
    }
};

function round(x) {
    return Math.round(x * 1000) / 1000;
}

function keyframesOf(script, actor) {
    return script.tracks.find(function (track) {
        return track.actor === actor;
    }).keyframes;
}

function cueOf(script, kind) {
    return script.cues.find(function (cue) {
        return cue.kind === kind;
    });
}

// Has the catch taken that many metres across from the catcher, on the side it's taken now, which makes it a dive
function reachFor(script, metres) {
    const met = cueOf(script, "BAT");
    const taken = cueOf(script, "CATCH");
    if (!met || !taken) {
        return;
    }
    const catcher = keyframesOf(script, taken.actor).filter(function (keyframe) {
        return keyframe.t <= taken.t;
    }).pop();
    const ball = keyframesOf(script, "ball");
    const hands = ball.filter(function (keyframe) {
        return keyframe.t <= taken.t;
    }).pop();
    const side = hands.x < catcher.x ? -1 : 1;
    const moved = catcher.x + side * metres - hands.x;
    ball.forEach(function (keyframe) {
        // Straight off the bat to there, and it stays with the hands from then on
        const gone = Math.min(1, Math.max(0, (keyframe.t - met.t) / (taken.t - met.t)));
        keyframe.x = round(keyframe.x + moved * gone);
    });
}

// Has the striker raise the bat once a boundary is over, which the director's plain ones leave out
function saluteAfter(script) {
    if (cueOf(script, "CELEBRATE")) {
        return;
    }
    script.cues.push({ t: script.durationMs, kind: "CELEBRATE", actor: null, detail: null });
    script.durationMs += 2000;
    script.shots[script.shots.length - 1].toMs = script.durationMs;
}

// Three numbers from a parameter such as 1,2,3, or the ones given when it isn't that
function numbers(text, otherwise) {
    const read = (text || "").split(",").map(parseFloat);
    return read.length === 3 && read.every(isFinite) ? read : otherwise;
}

function number(text, otherwise) {
    const read = parseFloat(text);
    return isFinite(read) ? read : otherwise;
}

function start(stage, fetched) {
    const query = new URLSearchParams(location.search);
    const status = document.getElementById("status");
    const hand = document.getElementById("hand");
    const bowler = document.getElementById("bowler");
    const arm = document.getElementById("arm");
    const category = document.getElementById("category");
    const cameraChoice = document.getElementById("camera");
    hand.value = query.get("hand") === "left" ? "left" : "right";
    bowler.value = query.get("bowler") === "spin" ? "SPIN" : query.get("bowler") === "wrist" ? "WRIST"
            : query.get("bowler") === "medium" ? "MEDIUM" : "FAST";
    arm.value = query.get("arm") === "left" ? "left" : "right";
    category.value = query.get("category") === "women" ? "WOMEN" : "MEN";
    cameraChoice.value = query.get("camera") || "";
    const groundChoice = document.getElementById("ground");
    const endChoice = document.getElementById("end");
    groundChoice.value = GROUNDS.hasOwnProperty(query.get("ground")) ? query.get("ground") : "";
    endChoice.value = query.get("end") === "B" ? "B" : "A";
    // The chosen ground and its kits, as a match's setting has them, or null for the plain ground
    const setting = function () {
        const chosenGround = GROUNDS[groundChoice.value];
        if (!chosenGround) {
            return null;
        }
        const ground = Object.assign({}, chosenGround);
        delete ground.batting;
        delete ground.fielding;
        return { ground: ground, batting: chosenGround.batting, fielding: chosenGround.fielding };
    };
    let chosen = query.has("moment") ? query.get("moment") : "bowled";
    // The director's scripts, by what was asked for, so that each is fetched once
    const directed = {};

    const title = function () {
        return fetched ? "A fetched script" : TITLES[chosen] || chosen;
    };
    const asked = function () {
        if (SEASON[chosen]) {
            return "/dev/moments/season/" + SEASON[chosen] + "?seed=" + number(query.get("seed"), 1987);
        }
        return "/dev/moments/script/" + chosen + "?hand=" + hand.value + "&arm=" + arm.value + "&bowler="
                + bowler.value + "&category=" + category.value
                + (query.has("name") ? "&name=" + encodeURIComponent(query.get("name")) : "");
    };
    // Fetches the director's script of the chosen kind, if it hasn't been fetched yet
    const ready = function () {
        if (!fetched && !TITLES.hasOwnProperty(chosen)) {
            // Playing another kind instead would look like a fault in the drawing, when it's the query or an old jar
            return Promise.reject(new Error("there's no kind of moment called " + chosen));
        }
        const from = asked();
        if (fetched || directed[from]) {
            return Promise.resolve();
        }
        return fetch(from).then(function (response) {
            if (!response.ok) {
                throw new Error("the server has no script of " + chosen);
            }
            return response.json();
        }).then(function (script) {
            directed[from] = script;
        });
    };
    const script = function () {
        const dressed = setting();
        const made = JSON.parse(JSON.stringify(fetched || directed[asked()]));
        if (number(query.get("reach"), 0) > 0) {
            reachFor(made, number(query.get("reach"), 0));
        }
        if (query.has("salute")) {
            saluteAfter(made);
        }
        if (query.has("stroke")) {
            // Any stroke can be looked at, whether or not it suits the ball
            made.cues.forEach(function (cue) {
                cue.detail = cue.kind === "BAT" ? query.get("stroke") : cue.detail;
            });
        }
        if (query.has("sky")) {
            made.ground.sky = query.get("sky").toUpperCase();
        }
        if (!fetched && !SEASON[chosen]) {
            made.end = endChoice.value;
            // The ground goes in the script itself, unless it's to come as a match's does, beside the script
            if (dressed && !query.has("setting")) {
                // The rope stays where the script has it, as everything in the script is placed by it
                made.ground = Object.assign({}, dressed.ground, made.ground.sky ? { sky: made.ground.sky } : {},
                        { boundaryM: made.ground.boundaryM });
                made.cast.batting = dressed.batting;
                made.cast.fielding = dressed.fielding;
            }
        }
        return made;
    };
    const options = function () {
        // A fetched script is dressed by the chosen ground too, as a match's script is by its setting
        const dressing = fetched || query.has("setting") ? { setting: setting() } : {};
        if (query.get("ball") === "pink") {
            // As a day-night match's setting has it (Occasion.PINK)
            dressing.setting = Object.assign({}, dressing.setting, { ball: "#ff4f93" });
        }
        if (query.has("from")) {
            return Object.assign(dressing, { camera: { from: numbers(query.get("from"), [6, 2, 0]),
                at: numbers(query.get("at"), [0, 1, 9]), fov: number(query.get("fov"), 30) } });
        }
        return cameraChoice.value ? Object.assign(dressing, { camera: cameraChoice.value }) : dressing;
    };
    const play = function () {
        document.querySelectorAll("#moments button").forEach(function (button) {
            button.classList.toggle("active", button.dataset.moment === chosen);
        });
        status.textContent = title();
        let began;
        return ready().then(function () {
            began = performance.now();
            return stage.play(script(), options());
        }).then(function (outcome) {
            if (!outcome.skipped) {
                status.textContent = title() + ": finished after "
                        + ((performance.now() - began) / 1000).toFixed(1) + " seconds";
            }
        }, function (error) {
            status.textContent = "It can't be played, so the match page would keep its flourish: " + error.message;
        });
    };

    Object.keys(TITLES).forEach(function (kind) {
        const button = document.createElement("button");
        button.type = "button";
        button.dataset.moment = kind;
        button.textContent = TITLES[kind];
        button.addEventListener("click", function () {
            chosen = kind;
            play();
        });
        document.getElementById("moments").appendChild(button);
    });
    [hand, bowler, arm, category, cameraChoice, groundChoice, endChoice].forEach(function (choice) {
        choice.addEventListener("change", play);
    });
    document.getElementById("skip").addEventListener("click", function () {
        stage.skip();
        status.textContent = title() + ": skipped";
    });

    if (query.has("w") || query.has("t")) {
        // One frame, as a picture in the stage's place, because a headless browser's screenshot leaves a WebGL
        // canvas blank. It is copied in the same task as it's drawn, while the canvas still holds it
        const one = options();
        if (query.has("t")) {
            one.atMs = number(query.get("t"), 0);
        } else {
            one.watchedMs = number(query.get("w"), 0) * 1000;
        }
        // The page isn't finished, and so isn't photographed, until a script that has to be fetched has been drawn
        const loaded = holdLoading();
        ready().then(function () {
            const picture = new Image();
            const drawn = stage.frame(script(), one);
            picture.src = drawn.toDataURL();
            picture.alt = "";
            picture.style.cssText = "display:block;width:100%;height:100%";
            // The picture takes the canvas's place, under whatever the stage has put over it
            drawn.replaceWith(picture);
            // Nothing of the page's over the picture, which is what is being looked at
            document.getElementById("controls").remove();
            status.remove();
        }).catch(function (error) {
            failed(error.message);
        }).finally(loaded);
    } else if (query.has("played")) {
        // Played through before the page has finished loading, so that a headless browser's screenshot shows
        // whether playing a moment works: its last frame, and how it ended
        const loaded = holdLoading();
        play().then(function () {
            if (!fetched && !directed[asked()]) {
                // There's no such kind, or its script couldn't be fetched, which play has said
                loaded();
                return;
            }
            const picture = new Image();
            picture.src = stage.frame(script(), Object.assign(options(), { watchedMs: 1e9 })).toDataURL();
            picture.alt = "";
            picture.style.cssText = "display:block;width:100%;height:100%";
            document.getElementById("stage").replaceChildren(picture);
            loaded();
        });
    } else {
        play();
    }
}

// Keeps the page from finishing loading, which is when a headless browser takes its screenshot, until the function
// this gives back is called. A frame whose document is never finished does it
function holdLoading() {
    const hold = document.createElement("iframe");
    hold.hidden = true;
    document.body.appendChild(hold);
    hold.contentDocument.open();
    return function () {
        hold.contentDocument.close();
    };
}

function failed(message) {
    document.getElementById("status").textContent = "It can't be played, so the match page would keep its flourish: "
            + message;
}

window.addEventListener("error", function (event) {
    failed(event.message);
});
// The stage is loaded the way the match page will load it: only when there's a moment to play
import("/moments3d.js").then(function (moments) {
    const stage = moments.createStage(document.getElementById("stage"));
    if (!stage.supported) {
        failed("this browser has no WebGL");
        return null;
    }
    const from = new URLSearchParams(location.search).get("script");
    if (!from) {
        return start(stage, null);
    }
    const loaded = holdLoading();
    return fetch(from).then(function (response) {
        return response.json();
    }).then(function (script) {
        start(stage, script);
    }).finally(loaded);
}).catch(function (error) {
    failed(error.message);
});
