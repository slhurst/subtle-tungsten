// Shows the details of just the match chosen in the list. Without JavaScript every match's details stay listed
(function () {
    var select = document.getElementById("matchId");
    if (!select) {
        return;
    }
    var details = document.querySelectorAll(".match-details li");
    var show = function () {
        details.forEach(function (item) {
            item.classList.toggle("hidden", item.dataset.match !== select.value);
        });
    };
    select.addEventListener("change", show);
    // The browser may restore an earlier choice when coming back to this page, without a change event
    window.addEventListener("pageshow", show);
    document.querySelector(".match-details").setAttribute("aria-live", "polite");
    show();
})();
