// How long the coin spins before it lands, in milliseconds
var TOSS_SPIN = 1200;

function toss(call) {
    var result = Math.random() < 0.5 ? "heads" : "tails";
    $("#call").addClass("hidden");
    $("#tossing").removeClass("hidden");
    // Skip the spin for anyone who has asked their system for less motion
    var reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    setTimeout(function () {
        showToss(call, result);
    }, reduceMotion ? 0 : TOSS_SPIN);
}

function showToss(call, result) {
    $("#tossing").addClass("hidden");
    $("#tossResult").removeClass("hidden");
    if (result === call) {
        $("#tossMessage").text("It's " + result + ". You won the toss! Do you want to bat or bowl first?");
        $("#chooseSide").removeClass("hidden");
    } else {
        $("#tossMessage").text("It's " + result + ". You lost the toss, and you're bowling first.");
        $("button#startInningsButton").removeClass("hidden");
    }
}

function startInnings(matchId, bowlingTeamId, battingTeamId) {
    postRedirect("/startInnings", { matchId: matchId, bowlingTeamId: bowlingTeamId, battingTeamId: battingTeamId });
}
