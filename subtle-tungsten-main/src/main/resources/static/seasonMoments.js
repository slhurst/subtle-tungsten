// Plays what the user's club has just won on the career's hub (docs/3d-moments.md, "Season moments"): the title,
// the cup or promotion, on the innings page's stage (moments.js). The page comes with each in words, which is all
// there is without this or without WebGL. Each is played by itself once, the first time the hub is opened after the
// news, and a button beside it plays it again. The server scripts it; this only decides whether to play it.

$(function () {
    var items = $("#seasonMoments .season-moment");
    if (!items.length || !webgl()) {
        return;
    }
    // Whether one is being played, or is about to be
    var running = false;
    var unable = false;

    // The stage needs WebGL 2, and asking here saves fetching it only to find that out
    function webgl() {
        try {
            return Boolean(document.createElement("canvas").getContext("webgl2"));
        } catch (e) {
            return false;
        }
    }

    // Storage can be unavailable, e.g. in a private window, when nothing is remembered and nothing plays by itself:
    // better never than every time the hub is opened
    function stored(key) {
        try {
            return localStorage.getItem(key);
        } catch (e) {
            return undefined;
        }
    }

    function remember(key) {
        try {
            localStorage.setItem(key, "seen");
        } catch (e) {
            // It's offered again by its button only
        }
    }

    var moments = createMoments({
        // The setting, reduced motion and having been seen are all asked about here, before one is played by itself
        explicit: true,
        host: function () {
            return document.getElementById("seasonMomentScreen");
        },
        changed: function () {
        },
        failed: function () {
            unable = true;
            update();
        }
    });

    function update() {
        items.each(function () {
            // One that hasn't been played, as under reduced motion, isn't there to be watched "again"
            var label = stored(this.dataset.key) ? "Watch again" : "Watch";
            $(this).find(".season-moment-watch").text(label).attr("aria-label", label + ": " + this.dataset.title);
        });
        $(".season-moment-watch").toggleClass("hidden", unable).prop("disabled", running);
        $("#seasonMomentScreen").toggleClass("hidden", !running);
    }

    // The script of an item, or null if it can't be had
    function script(item) {
        return fetch("/career/moment?" + $.param({ kind: item.dataset.kind }), { credentials: "same-origin" })
                .then(function (response) {
                    return response.ok ? response.json() : null;
                }).catch(function () {
                    return null;
                });
    }

    // Plays the items in turn. The promise is kept when the last is over
    function play(list) {
        if (running || unable || !list.length) {
            return Promise.resolve();
        }
        running = true;
        // Remembered as it starts, so one that is skipped, or left by going to another page, isn't played by itself
        // again
        list.forEach(function (item) {
            remember(item.dataset.key);
        });
        update();
        // The hub's main button comes first, which can leave the picture partly below the window
        document.getElementById("seasonMomentScreen").scrollIntoView({ block: "nearest" });
        return list.reduce(function (before, item) {
            return before.then(function () {
                return script(item);
            }).then(function (found) {
                if (!found || unable) {
                    return null;
                }
                var title = item.dataset.title;
                // Nothing is given away by the caption: the page has said it in words already
                return moments.show(found, { before: title, after: title }, null);
            });
        }, Promise.resolve()).then(function () {
            running = false;
            update();
        });
    }

    // Whether to play what hasn't been seen without being asked: not for a user who has turned moments off on the
    // innings page, nor one whose device asks for less motion
    function unasked() {
        return stored("moments") !== "OFF" && !window.matchMedia("(prefers-reduced-motion: reduce)").matches
                && !document.hidden;
    }

    moments.start();
    items.find(".season-moment-watch").on("click", function () {
        play([$(this).closest(".season-moment").get(0)]);
    });
    $(document).on("keydown", function (e) {
        if (e.key === "Escape") {
            moments.leaveFullWindow();
        } else if ((e.key === "s" || e.key === "S") && moments.playing()) {
            moments.skip();
        }
    });
    update();

    var unseen = items.get().filter(function (item) {
        return stored(item.dataset.key) === null;
    });
    if (unseen.length && unasked()) {
        play(unseen);
    }
});
