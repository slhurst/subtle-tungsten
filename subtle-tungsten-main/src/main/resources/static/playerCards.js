// Shows a player's card, how good they are at what, when their name is chosen anywhere on the innings page. The cards
// are written into the page hidden (partials/playerCards.mustache), as abilities don't change during an innings.
var playerCards = (function () {
    function find(name) {
        return $("#playerCards .player-card").filter(function () {
            return this.dataset.player === name;
        }).first();
    }

    function show(name) {
        var card = find(name);
        if (!card.length) {
            return;
        }
        var copy = card.clone();
        // The copy's heading names the dialog; the hidden original has no id, so the id isn't used twice
        copy.find(".player-card-title").attr("id", "playerDialogTitle");
        $("#playerCardBody").empty().append(copy);
        document.getElementById("playerDialog").showModal();
    }

    function start() {
        // A name the page rewrites as play goes on, such as the striker's, is read when it's chosen. "New batter" and
        // the like have no card, so do nothing
        $(document).on("click", ".player-link", function () {
            show(this.dataset.player || $(this).text().trim());
        });
        $("#playerDialogClose").on("click", function () {
            document.getElementById("playerDialog").close();
        });
    }

    return {start: start};
})();
