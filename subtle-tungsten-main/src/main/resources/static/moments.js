// Plays a ball's key moment in 3D on the innings page (docs/3d-moments.md). The server decides which balls are moments
// and scripts them; the stage (moments3d.js) draws a script; this decides whether the user wants one played, puts the
// stage on the page, and tells app.js when the picture has got to the result, so that the score, the flourish and the
// sound don't give it away first. The page plays on the same without any of it: whatever goes wrong, the ball is shown
// as it always was, and nothing waits.

// The cues that settle what happened, but for a review. The first of them a script has is when the result is shown.
// A wicket's or a boundary's own cue always comes before its celebration, so CELEBRATE tells only for runs that are a
// milestone or the win, when the batters begin to celebrate them
var TELLING_CUES = ["STUMPS", "CATCH", "DROP", "ROPE", "FINGER", "CELEBRATE"];
// How long to give the stage to arrive before going on without it, in ms
var MOMENT_LOAD_TIME = 8000;

// options.changed() is called when a moment starts or ends.
// A page that plays moments only when its user asks for them (the end page's reel, highlights.js) sets
// options.explicit, so neither the innings page's setting nor reduced motion stops one; gives options.host(), the
// element the picture covers; and may give options.failed(), called once if the picture can't be drawn
function createMoments(options) {
    // Whether the stage couldn't be loaded or couldn't draw. It isn't tried again on this page
    var failed = false;
    // The stage, once it has loaded, and the promise of it, once it has been asked for
    var stage = null;
    var loading = null;
    // The moment being played, or null
    var current = null;
    // The last ball shown that came with a script, for watching again
    var last = null;
    // Whether the user has made the picture fill the window. It stays so for the moments that follow
    var full = false;
    // Where the match's moments are played and what the sides wear, as the server last said (MatchState.setting).
    // A script leaves it out, as it is the same for every moment of a match
    var matchSetting = null;

    function setting() {
        return $("#momentsSetting");
    }

    function reducedMotion() {
        return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    }

    // The least a moment can weigh and be played, which the server puts on each choice (MomentThreshold)
    function threshold() {
        var weight = Number(setting().find(":selected").attr("data-weight"));
        return isNaN(weight) ? Infinity : weight;
    }

    function unable() {
        return failed || (!options.explicit && (reducedMotion() || setting().length === 0));
    }

    // Where the picture goes: over the ground's, or over the scoreboard when that is out of sight, as it starts on a
    // narrow screen. Filling the window, it belongs to the page itself, as the scoreboard moves when a wicket shakes it
    function host() {
        if (full) {
            return document.body;
        }
        if (options.host) {
            return options.host();
        }
        return $("#groundPicture").is(":visible") ? $(".ground-card").get(0) : $(".scoreboard").get(0);
    }

    function place() {
        var overlay = document.getElementById("momentOverlay");
        var into = host();
        if (overlay.parentNode !== into) {
            into.appendChild(overlay);
        }
        $(overlay).toggleClass("moment-full", full);
        $("#momentFull").text(full ? "Exit full window" : "Full window").attr("aria-pressed", String(full));
    }

    // The score goes with the caption: the score before the ball until the result is shown, and after it from then
    function caption(captions, told) {
        $("#momentCaption").text(told ? captions.after : captions.before);
        $("#momentScore").text((told ? captions.scoreAfter : captions.scoreBefore) || "");
    }

    function open(captions, told) {
        place();
        caption(captions, told);
        $("#momentOverlay").removeClass("hidden");
        if (!full) {
            // The user may have scrolled away from where it plays, and the replay waits for it either way
            host().scrollIntoView({ block: "nearest" });
        }
    }

    function fail(error) {
        if (!failed) {
            failed = true;
            console.warn("Key moments can't be played in 3D, so they keep the flourish.", error);
            setting().prop("disabled", true).attr("title", "This browser couldn't draw the 3D picture");
            $("#momentAgain").addClass("hidden");
            if (options.failed) {
                options.failed();
            }
        }
    }

    // The stage, fetched when the first moment is played, so a page that never plays one never downloads it
    function load() {
        if (!loading) {
            var late = new Promise(function (resolve, reject) {
                setTimeout(function () {
                    reject(new Error("The 3D stage took too long to load"));
                }, MOMENT_LOAD_TIME);
            });
            loading = Promise.race([import("/moments3d.js"), late]).then(function (module) {
                stage = module.createStage(document.getElementById("momentStage"));
                if (!stage.supported) {
                    throw new Error("This browser has no WebGL");
                }
                return stage;
            });
        }
        return loading;
    }

    // Shows the result, if it hasn't been yet
    function tell(playing) {
        if (!playing.told) {
            playing.told = true;
            caption(playing.captions, true);
            if (playing.reveal) {
                playing.reveal();
            }
        }
    }

    // Ends the moment being played. telling: whether its result is still to be shown, if it hasn't been; not when
    // the page has moved on to something else
    function end(telling) {
        var playing = current;
        if (!playing) {
            return;
        }
        current = null;
        clearTimeout(playing.timer);
        if (stage) {
            stage.skip();
        }
        $("#momentOverlay, #momentCard").addClass("hidden");
        try {
            if (telling) {
                tell(playing);
            }
        } finally {
            playing.done();
            options.changed();
        }
    }

    // The cue of a script that settles what happened, or undefined if it has none, when its end tells. A review is
    // settled by its verdict, whatever was given on the field first
    function tellingCue(script) {
        var cues = script.cues || [];
        return cues.find(function (cue) {
            return cue.kind === "VERDICT";
        }) || cues.find(function (cue) {
            return TELLING_CUES.indexOf(cue.kind) >= 0;
        });
    }

    // captions.before is shown until the result is, and captions.after from then, each with the score as it stood
    // (captions.scoreBefore and captions.scoreAfter), if there is one. reveal shows the result on the
    // page, or is null when it's there already. The promise is kept when the moment is over, however it ended
    function start(ball, captions, reveal) {
        end(true);
        return new Promise(function (resolve) {
            var playing = { captions: captions, reveal: reveal, told: !reveal, done: resolve };
            var script = ball.moment.script;
            var telling = tellingCue(script);
            current = playing;
            options.changed();
            load().then(function (loaded) {
                if (current !== playing) {
                    return null;
                }
                // Only now, so a browser that can't draw it never has the picture's place put up empty
                open(captions, playing.told);
                return loaded.play(script, {
                    setting: matchSetting,
                    onCue: function (cue) {
                        if (current !== playing) {
                            return;
                        }
                        // For what goes with the picture, e.g. atmosphere.js's sounds. It comes before the result is
                        // shown, so that a page which has heard the ball doesn't sound it again
                        $(document).trigger("momentCue", [ball, cue, cue === telling]);
                        if (cue === telling) {
                            tell(playing);
                        }
                    }
                });
            }).then(function () {
                if (current === playing) {
                    end(true);
                }
            }, function (error) {
                fail(error);
                if (current === playing) {
                    end(true);
                }
            });
        });
    }

    // Puts a card of words up where the picture goes, for a time in ms or until it's skipped. The promise is kept
    // when it comes down
    function card(title, detail, time) {
        end(true);
        return new Promise(function (resolve) {
            var playing = { captions: { after: "" }, reveal: null, told: true, done: resolve };
            current = playing;
            options.changed();
            $("#momentCardTitle").text(title);
            $("#momentCardDetail").text(detail);
            $("#momentCard").removeClass("hidden");
            open({ after: "" }, true);
            playing.timer = setTimeout(function () {
                if (current === playing) {
                    end(true);
                }
            }, time);
        });
    }

    // The scoreline is the server's, so the page does no sums of its own (MatchState.Scoreline)
    function describe(ball) {
        var scoreline = ball.moment && ball.moment.scoreline;
        var chance = ball.moment && ball.moment.chance;
        return { before: (ball.over - 1) + "." + ball.ball + " " + ball.bowler + " to " + ball.batter,
            after: describeBall(ball) + (chance ? ". " + chance : ""), scoreBefore: scoreline && scoreline.before,
            scoreAfter: scoreline && scoreline.after };
    }

    function remember(ball) {
        last = ball;
        $("#momentAgain").text("Watch " + (ball.over - 1) + "." + ball.ball + " again in 3D")
                .toggleClass("hidden", unable());
    }

    function setFull(on) {
        full = on;
        place();
    }

    return {
        // Whether to play this ball's moment: it has a script, and weighs enough for what the user has asked for.
        // Nobody is watching a hidden tab, where a moment would wait to be seen and hold up auto-play with it
        wants: function (ball) {
            return !unable() && !document.hidden && Boolean(ball.moment && ball.moment.script)
                    && ball.moment.weight >= threshold();
        },

        // Plays the ball's moment, calling reveal once the picture has got to the result, or straight away if it
        // can't be played. The promise is kept when the moment is over, and never broken
        play: function (ball, reveal) {
            return start(ball, describe(ball), reveal);
        },

        // Plays a script that didn't come on a ball of this page's, as play does a ball's
        show: function (script, captions, reveal) {
            return start({ moment: { script: script } }, captions, reveal);
        },

        card: card,

        playing: function () {
            return current !== null;
        },

        // Takes the setting from a reply, if it has one. A reply without one, such as the end of an innings, leaves
        // the last
        dress: function (setting) {
            matchSetting = setting || matchSetting;
        },

        // Ends the moment being played, showing its result
        skip: function () {
            end(true);
        },

        // Ends the moment being played without showing its result, as the page has something newer to show
        abandon: function () {
            end(false);
        },

        // What the server is told with each request (the `moments` header), so it sends only the scripts that will be
        // played: the name of the user's choice, or OFF when nothing can be
        header: function () {
            return unable() ? "OFF" : setting().val();
        },

        // Leaves the full window, if the picture is filling it. It says whether it was
        leaveFullWindow: function () {
            if (!full || !current) {
                return false;
            }
            setFull(false);
            return true;
        },

        start: function () {
            var select = setting();
            // Storage can be unavailable, e.g. in a private window, in which case the choice lasts for the page only
            var choice = null;
            try {
                choice = localStorage.getItem("moments");
            } catch (e) {
                // Use the default, which the server has selected, until the user chooses
            }
            if (choice !== null && select.children().filter(function () {
                return this.value === choice;
            }).length) {
                select.val(choice);
            }
            select.on("change", function () {
                try {
                    localStorage.setItem("moments", select.val());
                } catch (e) {
                    // The choice isn't remembered, but still applies to this page
                }
            });
            if (reducedMotion()) {
                select.prop("disabled", true).attr("title", "Not shown while your device asks for reduced motion");
            }
            $("#momentFull").on("click", function () {
                setFull(!full);
            });
            $("#momentSkip").on("click", function () {
                end(true);
            });
            $("#momentAgain").on("click", function () {
                if (last && !current && !unable()) {
                    start(last, describe(last), null);
                }
            });
            $(document).on("ballsShown", function (e, balls, from, to) {
                balls.slice(from, to).forEach(function (ball) {
                    if (ball.moment && ball.moment.script) {
                        remember(ball);
                    }
                });
            });
        }
    };
}
