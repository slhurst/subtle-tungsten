var XI_SIZE = 11;

// Keeps the line under the XI and the submitted players in step with the row order
function updateXi() {
    var rows = $("table.squad tbody tr");
    var hasKeeper = false;
    rows.each(function (i) {
        var inXi = i < XI_SIZE;
        var pick = $(this).find("input.pick");
        pick.prop("disabled", !inXi);
        if (inXi && pick.attr("data-keeper") === "true") {
            hasKeeper = true;
        }
        $(this).toggleClass("xi-last", i === XI_SIZE - 1);
        // The top player can't go up, nor the bottom one down
        $(this).find("button.move-up").prop("disabled", i === 0);
        $(this).find("button.move-down").prop("disabled", i === rows.length - 1);
    });
    $("#xiStatus").text(hasKeeper ? "" : "Your XI needs a wicketkeeper").toggleClass("text-danger", !hasKeeper);
    $("#confirmXi").prop("disabled", !hasKeeper);
}

$(function () {
    $("button.move-up").on("click", function () {
        var row = $(this).closest("tr");
        row.prev().before(row);
        updateXi();
    });
    $("button.move-down").on("click", function () {
        var row = $(this).closest("tr");
        row.next().after(row);
        updateXi();
    });
    // Drag a row to reorder it; the arrow buttons stay for keyboard use
    var dragged = null;
    var rows = $("table.squad tbody tr").attr("draggable", "true");
    rows.on("dragstart", function (e) {
        dragged = this;
        e.originalEvent.dataTransfer.effectAllowed = "move";
        e.originalEvent.dataTransfer.setData("text/plain", "");
        $(this).addClass("dragging");
    });
    rows.on("dragover", function (e) {
        if (dragged === null) {
            return;
        }
        e.preventDefault();
        if (this === dragged) {
            return;
        }
        var box = this.getBoundingClientRect();
        if (e.originalEvent.clientY > box.top + box.height / 2) {
            $(this).after(dragged);
        } else {
            $(this).before(dragged);
        }
        updateXi();
    });
    rows.on("dragend drop", function (e) {
        e.preventDefault();
        $(dragged).removeClass("dragging");
        dragged = null;
        updateXi();
    });
    updateXi();
});
