// How long the coin spins before it lands, in milliseconds
var TOSS_SPIN = 1200;

// The server tosses the coin, so the toss can't be replayed until it comes out the way the user wants
function toss(matchId, call) {
    $("#call").addClass("hidden");
    $("#tossing").removeClass("hidden");
    $("#coin").text("").addClass("spinning");
    // Skip the spin for anyone who has asked their system for less motion
    var reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    var spin = reduceMotion ? 0 : TOSS_SPIN;
    var started = Date.now();
    $.post("/toss", { matchId: matchId, call: call })
        .done(function (result) {
            // The coin keeps spinning for the full time however quickly the answer comes back
            setTimeout(function () {
                showToss(matchId, result);
            }, Math.max(0, spin - (Date.now() - started)));
        })
        .fail(function () {
            $("#coin").text("?").removeClass("spinning");
            $("#tossing").addClass("hidden");
            $("#call").removeClass("hidden");
            $("#tossError").removeClass("hidden");
        });
}

function showToss(matchId, result) {
    showSaveWarning(result.saveWarning);
    $("#coin").text(result.landed).removeClass("spinning");
    $("#tossing").addClass("hidden");
    $("#tossError").addClass("hidden");
    $("#tossResult").removeClass("hidden");
    $("#tossMessage").text(result.message);
    if (result.won) {
        $("#chooseSide").removeClass("hidden");
    } else {
        $("button#startInningsButton").removeClass("hidden").off("click").on("click", function () {
            startInnings(matchId, result.bowlingTeamId, result.battingTeamId);
        });
    }
    // The call buttons have gone, so a keyboard user carries on from the next choice
    $("#tossResult button:visible").first().trigger("focus");
}

function startInnings(matchId, bowlingTeamId, battingTeamId) {
    var form = { matchId: matchId, bowlingTeamId: bowlingTeamId, battingTeamId: battingTeamId };
    // Only asked between the innings of a match with days, when the user's side may bat next
    var roller = $("input[name=roller]:checked").val();
    if (roller) {
        form.roller = roller;
    }
    postRedirect("/startInnings", form);
}
