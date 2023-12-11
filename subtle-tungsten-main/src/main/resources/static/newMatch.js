function toss() {
    alert("You lost! You're bowling") //TODO: Change to sometimes win
    document.getElementById('toss').remove()
    $("button#bob").removeClass("hidden");
}

function bob(matchId, playerTeamId, oppositionTeamId, autoBowler) {
    $.redirect("/startInnings",
                { matchId: matchId, bowlingTeamId: playerTeamId, battingTeamId: oppositionTeamId, autoBowler: autoBowler },
                "POST"
        );
}
