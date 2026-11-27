function toss(call) {
    var result = Math.random() < 0.5 ? "heads" : "tails";
    $("#call").addClass("hidden");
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
