// Says what the club chosen on the career's start page is like (its option's data-about), so a first-time player
// isn't choosing from names alone. Without scripts the list is all there is, as it was.
(function () {
    var select = document.getElementById("club");
    var about = document.getElementById("clubAbout");
    if (!select || !about) {
        return;
    }
    function show() {
        var option = select.options[select.selectedIndex];
        about.textContent = option && option.dataset.about ? option.dataset.about
                : "You start without a reputation, at a National League club that will have you.";
    }
    select.addEventListener("change", show);
    show();
})();
