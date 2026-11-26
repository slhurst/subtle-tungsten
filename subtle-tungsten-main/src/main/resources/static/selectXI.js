// Keeps the XI selection's status line and confirm button in step with the ticked players
function updateXiStatus() {
    var picked = $("input.pick:checked");
    var hasKeeper = picked.filter("[data-keeper=true]").length > 0;
    var status = picked.length + " of 11 picked";
    if (picked.length === 11 && !hasKeeper) {
        status += " · pick a wicketkeeper";
    }
    $("#xiStatus").text(status).toggleClass("text-danger", picked.length > 11 || (picked.length === 11 && !hasKeeper));
    $("#confirmXi").prop("disabled", picked.length !== 11 || !hasKeeper);
}

$(function () {
    $("input.pick").on("change", updateXiStatus);
    updateXiStatus();
});
