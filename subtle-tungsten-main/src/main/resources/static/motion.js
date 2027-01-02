// What moves on a page, in every look but the classic one (motion.css has the rest, and says how each thing moves).
// This only watches the page and marks what has just changed: the scripts that change it know nothing of it, so a page
// works the same without it. It never changes what the page says, as app.js and the browser tests read figures back
// from the page.
(function () {
    var root = document.documentElement;
    var lessMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

    // Whether anything may move: the look allows it, and the user hasn't asked their system for less
    function moving() {
        return root.hasAttribute("data-st-motion") && !lessMotion.matches;
    }

    // Plays a CSS animation that a class starts, again if it's already playing, and takes the class off when it ends
    function play(element, cls) {
        element.classList.remove(cls);
        // Reading the width restarts the animation
        void element.offsetWidth;
        element.classList.add(cls);
        var ended = function (event) {
            if (event.target === element) {
                element.classList.remove(cls);
                element.removeEventListener("animationend", ended);
            }
        };
        element.addEventListener("animationend", ended);
    }

    // Calls back with an element's text whenever it changes, and what it was
    function watchText(element, changed) {
        var was = element.textContent;
        new MutationObserver(function () {
            var now = element.textContent;
            if (now !== was) {
                var before = was;
                was = now;
                changed(now, before);
            }
        }).observe(element, { childList: true, characterData: true, subtree: true });
    }

    function shown(element) {
        return element.getClientRects().length > 0;
    }

    // A change of theme or look opens out in a circle from where it was asked for

    // Where the last click was, and no more of it: the click itself would keep what was clicked from being let go
    var lastClick = null;
    document.addEventListener("click", function (event) {
        lastClick = { x: event.clientX, y: event.clientY };
    }, true);

    function origin() {
        if (lastClick && (lastClick.x || lastClick.y)) {
            return lastClick;
        }
        // A click from the keyboard has no place of its own, so it's the middle of whatever was pressed
        var pressed = document.activeElement && document.activeElement.getBoundingClientRect();
        return pressed && pressed.width ? { x: pressed.left + pressed.width / 2, y: pressed.top + pressed.height / 2 }
                : { x: window.innerWidth / 2, y: 0 };
    }

    function reveal(change) {
        if (!moving() || !document.startViewTransition) {
            change();
            return;
        }
        var from = origin();
        var radius = Math.hypot(Math.max(from.x, window.innerWidth - from.x), Math.max(from.y, window.innerHeight - from.y));
        root.classList.add("st-switching");
        var transition = document.startViewTransition(change);
        transition.ready.then(function () {
            var at = " at " + from.x + "px " + from.y + "px)";
            root.animate({ clipPath: ["circle(0" + at, "circle(" + radius + "px" + at] },
                    { duration: 560, easing: "cubic-bezier(.22, 1, .36, 1)", pseudoElement: "::view-transition-new(root)" });
        }).catch(function () {
            // The change has still been made, only without the picture of it
        });
        var done = function () {
            root.classList.remove("st-switching");
        };
        transition.finished.then(done, done);
    }

    // Both are the head's own (partials/head.mustache), written there as the page is read, which is before this runs
    // (it's deferred), so they're always here to wrap. A button's onclick looks its name up when it's pressed, and so
    // finds the wrapped one
    ["toggleTheme", "setLook"].forEach(function (name) {
        var plain = window[name];
        if (plain) {
            window[name] = function () {
                var args = arguments;
                reveal(function () {
                    plain.apply(null, args);
                });
            };
        }
    });

    // While a slow form is on its way (busy.js), a bar runs along the header

    document.addEventListener("submit", function (event) {
        var button = event.submitter;
        if (button && button.hasAttribute("data-busy")) {
            // Once every listener has run, so that a submit one of them cancelled (confirm.js) isn't taken for sent
            setTimeout(function () {
                root.classList.toggle("st-busy", !event.defaultPrevented);
            }, 0);
        }
    });

    window.addEventListener("pageshow", function () {
        root.classList.remove("st-busy");
    });

    // Confetti, cut from the look's colours (--st-confetti) and thrown from a point of the window.
    // from: { x, y } in the window; angle: the way it's thrown, in radians (up is -PI / 2); spread: how wide, in
    // radians; power: how hard; count: how many pieces

    var falling = 0;

    function confetti(options) {
        if (!moving()) {
            return;
        }
        var colours = getComputedStyle(root).getPropertyValue("--st-confetti").split(",").map(function (colour) {
            return colour.trim();
        }).filter(Boolean);
        if (!colours.length) {
            return;
        }
        var canvas = document.createElement("canvas");
        canvas.className = "st-confetti";
        canvas.setAttribute("aria-hidden", "true");
        var scale = Math.min(window.devicePixelRatio || 1, 2);
        var width = window.innerWidth;
        var height = window.innerHeight;
        canvas.width = width * scale;
        canvas.height = height * scale;
        document.body.appendChild(canvas);
        var context = canvas.getContext("2d");
        context.scale(scale, scale);
        var pieces = [];
        for (var i = 0; i < options.count; i++) {
            var angle = options.angle + (Math.random() - .5) * options.spread;
            var speed = options.power * (.4 + Math.random() * .6);
            pieces.push({
                x: options.from.x, y: options.from.y, vx: Math.cos(angle) * speed, vy: Math.sin(angle) * speed,
                w: 5 + Math.random() * 5, h: 8 + Math.random() * 8, spin: Math.random() * Math.PI,
                turn: (Math.random() - .5) * .35, flutter: Math.random() * Math.PI, age: 0,
                lasts: 1300 + Math.random() * 1100, colour: colours[i % colours.length]
            });
        }
        falling++;
        var last = performance.now();
        var frame = function (now) {
            // In sixtieths of a second, and never so many that a tab left in the background jumps when it's back
            var step = Math.min(34, now - last) / 16.67;
            last = now;
            context.clearRect(0, 0, width, height);
            var left = false;
            pieces.forEach(function (piece) {
                piece.age += step * 16.67;
                if (piece.age > piece.lasts || piece.y > height + 40) {
                    return;
                }
                left = true;
                var drag = Math.pow(.982, step);
                piece.vx *= drag;
                piece.vy = piece.vy * drag + .34 * step;
                piece.x += piece.vx * step;
                piece.y += piece.vy * step;
                piece.spin += piece.turn * step;
                context.save();
                context.globalAlpha = Math.min(1, (piece.lasts - piece.age) / 350);
                context.translate(piece.x, piece.y);
                context.rotate(piece.spin);
                // Turning over as it falls, so each piece narrows and widens
                context.scale(1, Math.cos(piece.age / 110 + piece.flutter));
                context.fillStyle = piece.colour;
                context.fillRect(-piece.w / 2, -piece.h / 2, piece.w, piece.h);
                context.restore();
            });
            if (left) {
                requestAnimationFrame(frame);
            } else {
                canvas.remove();
                falling--;
            }
        };
        requestAnimationFrame(frame);
    }

    // From both bottom corners of the window, for a win
    function cannons(count) {
        var height = window.innerHeight;
        confetti({ from: { x: 0, y: height }, angle: -Math.PI / 3, spread: .7, power: 24, count: count });
        confetti({ from: { x: window.innerWidth, y: height }, angle: -2 * Math.PI / 3, spread: .7, power: 24, count: count });
    }

    // Up from the top of an element
    function burst(element, count, power) {
        var box = element.getBoundingClientRect();
        confetti({ from: { x: box.left + box.width / 2, y: box.top + box.height * .35 }, angle: -Math.PI / 2, spread: 1.9,
            power: power, count: count });
    }

    // The scoreboard's flourishes (atmosphere.js): a six and a milestone throw confetti, and a result fires the cannons

    function watchFlourishes(scoreboard) {
        var had = "";
        new MutationObserver(function () {
            var match = /flourish-(six|milestone|result)/.exec(scoreboard.className);
            var has = match ? match[1] : "";
            if (has && has !== had) {
                if (has === "result") {
                    cannons(90);
                } else if (falling < 2) {
                    // Played through fast, one six's confetti is still falling at the next
                    burst(scoreboard, has === "six" ? 60 : 110, has === "six" ? 13 : 16);
                }
            }
            had = has;
        }).observe(scoreboard, { attributes: true, attributeFilter: ["class"] });
    }

    // The scoreboard's figures roll over: the ghost of the old value leaves as the new one arrives. A figure has one
    // ghost at a time, so that overs played through fast don't leave one for every value it passed

    var ghosts = new WeakMap();

    function roll(element, before) {
        if (!moving() || !shown(element) || !before.trim()) {
            return;
        }
        var earlier = ghosts.get(element);
        if (earlier) {
            earlier.remove();
        }
        var box = element.getBoundingClientRect();
        var style = getComputedStyle(element);
        var ghost = document.createElement("span");
        ghost.className = "st-ghost";
        ghost.setAttribute("aria-hidden", "true");
        ghost.textContent = before;
        ghost.style.left = box.left + "px";
        ghost.style.top = box.top + "px";
        // One by one, as the shorthand for a font is empty when it can't say all of them (tabular figures, say)
        ["fontFamily", "fontSize", "fontWeight", "fontStyle", "fontStretch", "fontVariantNumeric", "fontFeatureSettings",
            "letterSpacing", "color", "textShadow"].forEach(function (property) {
            ghost.style[property] = style[property];
        });
        ghost.style.lineHeight = box.height + "px";
        document.body.appendChild(ghost);
        ghosts.set(element, ghost);
        ghost.addEventListener("animationend", function () {
            ghost.remove();
        });
        // In case the animation never runs, such as when the look is changed under it
        setTimeout(function () {
            ghost.remove();
        }, 1000);
        // A figure on a plate of its own keeps the plate still, and only its ink comes in
        var plate = style.backgroundColor !== "rgba(0, 0, 0, 0)" || style.backgroundImage !== "none";
        play(element, plate ? "st-figure-ink" : "st-figure-in");
    }

    function bump(element) {
        if (moving() && shown(element)) {
            play(element, "st-bump");
        }
    }

    // The over's balls are drawn again from the first each time (app.js), so only one more than before is new

    function watchOver(row) {
        var count = row.children.length;
        new MutationObserver(function () {
            var now = row.children.length;
            if (now > count && moving()) {
                play(row.lastElementChild, "st-new");
            }
            count = now;
        }).observe(row, { childList: true });
    }

    // A chart's line is drawn from its start the first time its chart is. A dashed line keeps its dashes, so it's only
    // faded in

    var drawn = new WeakSet();

    function drawLine(line) {
        if (!moving() || !line.getTotalLength || !shown(line)) {
            return;
        }
        var length = line.getTotalLength();
        if (!length) {
            return;
        }
        if (getComputedStyle(line).strokeDasharray !== "none") {
            line.animate({ opacity: [0, 1] }, { duration: 900, easing: "ease-out" });
            return;
        }
        var dashes = length + " " + length;
        line.animate({ strokeDasharray: [dashes, dashes], strokeDashoffset: [length, 0] },
                { duration: 1200, easing: "cubic-bezier(.22, 1, .36, 1)" });
    }

    function drawChart(chart) {
        if (drawn.has(chart) || !shown(chart)) {
            return;
        }
        drawn.add(chart);
        chart.querySelectorAll(".line, .chart-line").forEach(drawLine);
        chart.querySelectorAll(".area").forEach(function (area) {
            if (moving()) {
                area.animate({ opacity: [0, 1] }, { duration: 900, delay: 350, fill: "backwards", easing: "ease-out" });
            }
        });
    }

    // The charts a script draws (winChance.js, insight.js) are each drawn again whenever they change, into a holder
    // that's on the page from the start. So only the holders are watched, rather than everything the page changes,
    // and the holder is what's remembered as drawn
    function watchCharts() {
        document.querySelectorAll(".chart-plot").forEach(function (holder) {
            new MutationObserver(function () {
                if (holder.querySelector(".chart-line")) {
                    drawChart(holder);
                }
            }).observe(holder, { childList: true });
        });
    }

    // The fielders are drawn afresh for each field (ground.js), so where they were is remembered here, and each new
    // one walks in from the nearest place one stood before

    function watchField(group) {
        var places = function () {
            return Array.prototype.map.call(group.querySelectorAll("circle"), function (dot) {
                return { dot: dot, x: Number(dot.getAttribute("cx")), y: Number(dot.getAttribute("cy")) };
            });
        };
        var before = places();
        new MutationObserver(function () {
            var now = places();
            var from = before.slice();
            before = now;
            if (!moving() || !from.length || !shown(group)) {
                return;
            }
            now.forEach(function (to) {
                if (!from.length) {
                    return;
                }
                var nearest = from.reduce(function (best, place) {
                    return Math.hypot(place.x - to.x, place.y - to.y) < Math.hypot(best.x - to.x, best.y - to.y) ? place : best;
                });
                from.splice(from.indexOf(nearest), 1);
                var dx = nearest.x - to.x;
                var dy = nearest.y - to.y;
                if (Math.hypot(dx, dy) > .5) {
                    to.dot.animate({ transform: ["translate(" + dx + "px, " + dy + "px)", "translate(0, 0)"] },
                            { duration: 650, easing: "cubic-bezier(.22, 1, .36, 1)" });
                }
            });
        }).observe(group, { childList: true });
    }

    // A button that play was waiting on (the next over's, the next batter's) shows that it's ready again

    function watchReady(button) {
        var was = button.disabled;
        new MutationObserver(function () {
            if (was && !button.disabled && moving() && shown(button)) {
                play(button, "st-ready");
            }
            was = button.disabled;
        }).observe(button, { attributes: true, attributeFilter: ["disabled"] });
    }

    // What the club is celebrating on the hub (seasonMoments.js) is greeted once, however often the hub is opened.
    // It's remembered as greeted only when it has been, so one seen where nothing moves is still greeted in a look
    // that does

    function cheer(celebrations) {
        if (!moving()) {
            return;
        }
        var keys = Array.prototype.map.call(celebrations, function (item) {
            return item.getAttribute("data-key");
        });
        var cheered = [];
        try {
            cheered = JSON.parse(localStorage.getItem("st-cheered") || "[]");
        } catch (e) {
            // Greeted again, then
        }
        if (keys.every(function (key) {
            return cheered.indexOf(key) >= 0;
        })) {
            return;
        }
        setTimeout(function () {
            // The look may have been changed for the classic one while the page came up
            if (!moving()) {
                return;
            }
            cannons(110);
            try {
                // Only the latest few, so the list never grows long
                localStorage.setItem("st-cheered", JSON.stringify(cheered.concat(keys).slice(-20)));
            } catch (e) {
                // Greeted again next time
            }
        }, 600);
    }

    // The toss's coin settles when it stops turning (newMatch.js)

    function watchCoin(coin) {
        var spinning = coin.classList.contains("spinning");
        new MutationObserver(function () {
            var now = coin.classList.contains("spinning");
            if (spinning && !now && moving()) {
                play(coin, "st-landed");
            }
            spinning = now;
        }).observe(coin, { attributes: true, attributeFilter: ["class"] });
    }

    function start() {
        ["runs", "wickets", "overs"].forEach(function (id) {
            var figure = document.getElementById(id);
            if (figure) {
                watchText(figure, function (now, before) {
                    roll(figure, before);
                });
            }
        });
        ["strikerScore", "nonStrikerScore", "runsPerOver", "requiredRunRate", "partnershipTotal"].forEach(function (id) {
            var figure = document.getElementById(id);
            if (figure) {
                watchText(figure, function (now, before) {
                    if (before.trim() && now.trim()) {
                        bump(figure);
                    }
                });
            }
        });
        // Words that change in place (who's on strike, what the last ball did, a moment's caption) come in afresh
        ["striker", "nonStriker", "nextBowler", "lastBall", "summary", "momentCaption", "momentScore", "tossMessage",
            "intervalSummary"].forEach(function (id) {
            var words = document.getElementById(id);
            if (words) {
                watchText(words, function (now) {
                    if (now.trim() && moving() && shown(words)) {
                        play(words, "st-swap");
                    }
                });
            }
        });
        ["bowlNextOver", "sendBowler", "sendBatter", "resumePlay"].forEach(function (id) {
            var button = document.getElementById(id);
            if (button) {
                watchReady(button);
            }
        });
        var field = document.getElementById("groundField");
        if (field) {
            watchField(field);
        }
        var celebrations = document.querySelectorAll(".season-moment[data-key]");
        if (celebrations.length) {
            cheer(celebrations);
        }
        var over = document.getElementById("thisOver");
        if (over) {
            watchOver(over);
        }
        var scoreboard = document.querySelector(".scoreboard");
        if (scoreboard) {
            watchFlourishes(scoreboard);
        }
        var coin = document.getElementById("coin");
        if (coin) {
            watchCoin(coin);
        }
        document.querySelectorAll(".st-chart").forEach(drawChart);
        watchCharts();
        // A page that opens on a win of the user's (the end of a match) fires the cannons once it has come up
        if (document.querySelector("[data-st-won]")) {
            setTimeout(function () {
                cannons(110);
            }, 450);
        }
    }

    // For a look's own script, or the console
    window.stMotion = { confetti: confetti, cannons: cannons, moving: moving };

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", start);
    } else {
        start();
    }
})();
