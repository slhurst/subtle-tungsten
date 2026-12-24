// The user's choice to forfeit their side's next innings, which they're asked to confirm (betweenInnings.mustache)
$(function () {
    var dialog = document.getElementById("forfeitDialog");
    $("#forfeit").on("click", function () {
        dialog.showModal();
    });
    $("#forfeitCancel").on("click", function () {
        dialog.close();
    });
});
