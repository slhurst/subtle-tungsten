// Plays a finished match's moments again on its end page, in order, as a reel (docs/3d-moments.md, "Highlights").
// The page comes with the reel in words, which is all there is without this or without WebGL. This offers the
// picture: a button for the whole reel and one on each moment, played on the innings page's stage (moments.js), with
// a card of words before each. A moment's script is fetched as the reel gets to it, so the page starts small.
// Nothing here plays by itself, so it plays whatever the innings page's setting, and under reduced motion too.
// The user chooses which moments the reel has (how big, what kind, which innings, whose and how many), and the
// server picks them.

// How long a moment's title is up before it, and how long one that has no picture is told in words, in ms
var HIGHLIGHT_TITLE_TIME = 2200;
var HIGHLIGHT_WORDS_TIME = 4000;
var HIGHLIGHT_END_TIME = 3000;

$(function () {
    var panel = $("#highlights");
    if (!panel.length) {
        return;
    }
    var matchId = panel.attr("data-match-id");
    // The reel, in order: the moments the page came with, until the user chooses others. A highlight from the server
    // has its scoreline on its moment, and one from the page on the list item, so both are put where the page's are
    var items = $("#highlightsList li").map(function () {
        var data = this.dataset;
        return {
            innings: data.innings, over: data.over, delivery: data.delivery, scripted: data.scripted === "true",
            title: data.title, inningsName: data.inningsName, battingTeam: data.battingTeam, ball: data.ball,
            bowler: data.bowler, batter: data.batter, outcome: data.outcome, score: data.score,
            scoreBefore: data.scoreBefore, scoreAfter: data.scoreAfter, chance: data.chance
        };
    }).get();

    function fromServer(highlight) {
        var scoreline = highlight.moment && highlight.moment.scoreline;
        return $.extend({}, highlight, { scoreBefore: scoreline ? scoreline.before : "",
            scoreAfter: scoreline ? scoreline.after : "",
            chance: highlight.moment && highlight.moment.chance });
    }
    // Whether the picture can't be drawn, when the words are all there is
    var unable = !webgl();
    // Whether a reel, or one moment of it, is being played, and whether the user has stopped it
    var running = false;
    var stopped = false;
    // Whether the user asked for the next moment while a title was up, so the moment it announces is passed over
    var passing = false;
    // Whether the user asked to go back, and whether the moment's picture had begun when they did: back from the
    // picture is the same moment again, and back from its title is the moment before
    var back = false;
    var pictured = false;

    // The stage needs WebGL 2, and asking here saves fetching it only to find that out
    function webgl() {
        try {
            return Boolean(document.createElement("canvas").getContext("webgl2"));
        } catch (e) {
            return false;
        }
    }

    var moments = createMoments({
        explicit: true,
        host: function () {
            return document.getElementById("highlightsScreen");
        },
        changed: function () {
        },
        failed: function () {
            unable = true;
            stopped = true;
            update();
        }
    });

    function matchup(item) {
        return item.ball + " " + item.bowler + " to " + item.batter;
    }

    function caption(item) {
        return matchup(item) + ": " + item.outcome + (item.chance ? ". " + item.chance : "");
    }

    // The innings is the batting side's own (their 2nd may be the match's 3rd), and has no name in a match of one
    // innings a side, where the side says which it was
    function where(item) {
        return item.battingTeam + " " + item.score + (item.inningsName ? ", " + item.inningsName : "");
    }

    // Where the match stood as the ball was bowled, for the title before it, which gives nothing of the ball away.
    // The score as it stood names the side already
    function situation(item) {
        return item.scoreBefore ? (item.inningsName ? item.inningsName + " · " : "") + item.scoreBefore
                : [item.battingTeam, item.inningsName, item.ball].filter(Boolean).join(" · ");
    }

    function playable() {
        return !unable && items.some(function (item) {
            return item.scripted;
        });
    }

    function update() {
        $("#watchHighlights").toggleClass("hidden", !playable()).prop("disabled", running);
        // A reel being watched isn't changed under the user
        $("#highlightsChoices select").prop("disabled", running);
        $("#highlightsNone").toggleClass("hidden", items.length > 0);
        $(".highlight-play").toggleClass("hidden", unable).prop("disabled", running);
        $("#highlightsScreen").toggleClass("hidden", !running);
    }

    // Draws the list again, as the page came with it, but with a button on each moment that has a picture
    function render() {
        $("#highlightsList").empty().append(items.map(function (item, index) {
            var row = $("<li>").addClass("list-group-item highlight").append(
                $("<span>").addClass("highlight-text").append(
                    $("<span>").addClass("badge text-bg-secondary me-1").text(item.title), " " + caption(item)),
                $("<span>").addClass("small text-body-secondary").text(where(item)));
            if (item.scripted) {
                row.append($("<button>").attr("type", "button").addClass("btn btn-sm btn-outline-primary highlight-play")
                        .text("Play").attr("aria-label", "Play " + matchup(item)).on("click", function () {
                            begin(index, true);
                        }));
            }
            return row;
        }));
        update();
    }

    function mark(index) {
        $("#highlightsList li").each(function (i) {
            if (i === index) {
                this.setAttribute("aria-current", "true");
            } else {
                this.removeAttribute("aria-current");
            }
        });
    }

    // The script of a moment, or null if it can't be had, when the moment is told in words instead
    function script(item) {
        if (!item.scripted || unable) {
            return Promise.resolve(null);
        }
        var query = $.param({ matchId: matchId, innings: item.innings, over: item.over, delivery: item.delivery });
        return fetch("/match/highlight?" + query, { credentials: "same-origin" }).then(function (response) {
            return response.ok ? response.json() : null;
        }).then(function (highlight) {
            return highlight && highlight.moment ? highlight.moment.script : null;
        }).catch(function () {
            return null;
        });
    }

    function finish() {
        running = false;
        mark(-1);
        update();
    }

    // Plays the moment at the index and, unless it's the only one asked for, the rest after it
    function run(index, only) {
        if (stopped || index >= items.length) {
            if (stopped || only) {
                finish();
            } else {
                moments.card("End of the highlights", $("#resultHeadline").text(), HIGHLIGHT_END_TIME).then(finish);
            }
            return;
        }
        var item = items[index];
        // Fetched while its title is up, so the picture is ready when the title comes down
        var fetched = script(item);
        passing = false;
        back = false;
        pictured = false;
        mark(index);
        $("#momentSkip").text(only || index === items.length - 1 ? "Skip" : "Next");
        moments.card(item.title, (only ? "" : (index + 1) + " of " + items.length + " · ") + situation(item),
                HIGHLIGHT_TITLE_TIME).then(function () {
            return stopped || passing ? null : fetched.then(function (found) {
                if (stopped || passing) {
                    return null;
                }
                if (found && !unable) {
                    pictured = true;
                    dress(item);
                    // The caption says who bowled to whom until the picture has shown what came of it, and the score
                    // is as it stood before the ball until then
                    return moments.show(found, { before: matchup(item), after: caption(item),
                        scoreBefore: item.scoreBefore, scoreAfter: item.scoreAfter },
                            function () {
                            });
                }
                return moments.card(item.title, caption(item) + " (" + where(item) + ")", HIGHLIGHT_WORDS_TIME);
            });
        }).then(function () {
            if (back && !stopped) {
                run(only || pictured ? index : Math.max(0, index - 1), only);
            } else {
                run(only ? items.length : index + 1, only);
            }
        });
    }

    function begin(index, only) {
        if (running || unable) {
            return;
        }
        running = true;
        stopped = false;
        update();
        // The stage is dressed before the first moment is played
        ask().then(function () {
            run(index, only);
        });
    }

    // The user's own setting on the innings page, if the browser has remembered one the reel can be chosen at.
    // Storage can be unavailable, e.g. in a private window, when the page's default stands
    function ownSetting() {
        var choice = null;
        try {
            choice = localStorage.getItem("moments");
        } catch (e) {
            // The page's default stands
        }
        return choice && $("#highlightsThreshold option").filter(function () {
            return this.value === choice;
        }).length ? choice : null;
    }

    // Which moments the user has chosen, as the server is asked for them
    function choice() {
        return { matchId: matchId, moments: $("#highlightsThreshold").val() || panel.attr("data-setting"),
            kinds: $("#highlightsKinds").val() || "ALL", innings: $("#highlightsInnings").val() || "",
            player: $("#highlightsPlayer").val() || "", length: $("#highlightsLength").val() || "STANDARD" };
    }

    // The choice the reel shown is for, which at first is the page's own
    var shown = $.param({ matchId: matchId, moments: panel.attr("data-setting"), kinds: "ALL", innings: "",
        player: "", length: "STANDARD" });
    // Where the reel is played, once the server has said: the setting, and who bats in the kit it calls the batting one
    var stage = null;

    // Dresses the stage for a moment. The server's setting is for the match's last innings, so in an innings the
    // other side batted in, the kits change places
    function dress(item) {
        if (!stage || !stage.setting) {
            return;
        }
        var setting = stage.setting;
        moments.dress(item.battingTeam === stage.battingTeam ? setting
                : { ground: setting.ground, batting: setting.fielding, fielding: setting.batting });
    }

    // Asks the server for the reel the user has chosen, and for where it's played and what the sides wear, which the
    // stage is told (as the innings page is with each reply). The promise is kept whatever comes of it, as the reel
    // can be played at a plain ground
    function load() {
        var query = $.param(choice());
        return fetch("/match/highlights?" + query, { credentials: "same-origin" }).then(function (response) {
            return response.ok ? response.json() : null;
        }).then(function (reel) {
            if (!reel) {
                return;
            }
            stage = reel.stage;
            // The user may have chosen again while this was asked for, when the later answer is the one shown
            if (query !== shown && query === $.param(choice()) && !running) {
                shown = query;
                items = reel.highlights.map(fromServer);
                render();
            }
        }).catch(function () {
            // The reel shown stands, at a plain ground
        });
    }

    // The stage's dress is asked for once, before the first moment is played, unless a choice has asked already
    var asked = null;

    function ask() {
        if (!asked) {
            asked = load();
        }
        return asked;
    }

    // Before moments.js's own, which ends what's up: by then this has to have said that the moment is passed over
    $("#momentSkip").on("click", function () {
        passing = true;
    });
    $("#momentStop").removeClass("hidden").on("click", function () {
        stopped = true;
        moments.skip();
    });
    $("#momentBack").removeClass("hidden").on("click", function () {
        back = true;
        passing = true;
        moments.skip();
    });
    moments.start();
    $("#watchHighlights").on("click", function () {
        begin(0, false);
    });
    $(document).on("keydown", function (e) {
        if (e.key === "Escape") {
            moments.leaveFullWindow();
        } else if (running && !$(e.target).is("select, input, textarea") && !e.ctrlKey && !e.metaKey && !e.altKey
                && !(e.originalEvent && e.originalEvent.repeat)) {
            // The arrows step through a reel as they do through anything else that plays, once for each press: a key
            // held down doesn't run through the reel
            if (e.key === "ArrowRight") {
                $("#momentSkip").trigger("click");
                e.preventDefault();
            } else if (e.key === "ArrowLeft") {
                $("#momentBack").trigger("click");
                e.preventDefault();
            }
        }
    });
    var own = ownSetting();
    if (own) {
        $("#highlightsThreshold").val(own);
    }
    $("#highlightsChoices select").on("change", function () {
        if (!running) {
            asked = load();
        }
    });
    render();
    if (own && own !== panel.attr("data-setting")) {
        ask();
    }
});
