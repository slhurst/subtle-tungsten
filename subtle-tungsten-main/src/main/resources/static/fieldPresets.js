// The user's side's field: the preset buttons, the editor (see fieldEditor.js) and keeping a bowler's field. The server
// says which presets suit a seamer and which a spinner, and what field each bowler would bowl to (see FieldControls);
// between overs it's the bowler chosen in the list who counts. On a page where the user's side is batting there are no
// buttons, and all of this does nothing.
function createFieldPresets(bowlerPicker, send) {
    var controls = null;
    var editor = createFieldEditor(function (positions, preset, bowlerName) {
        send("/match/field", { positions: positions, preset: preset, bowlerName: bowlerName });
    });

    function bowler() {
        return controls.bowler || bowlerPicker.chosen();
    }

    // Returns the field of the bowler in mind
    function draw() {
        if (!controls) {
            return null;
        }
        var name = bowler();
        var choice = controls.bowlers[name];
        var presets = controls.spinners.indexOf(name) >= 0 ? controls.spin : controls.pace;
        $("#fieldName").text(choice ? choice.field.label : "");
        // New buttons start disabled, and app.js enables them along with the other controls
        var disabled = !$("#fieldPresets input:enabled").length;
        $("#fieldPresets").empty().append(presets.map(function (preset, i) {
            var id = "field" + preset.preset;
            var key = String(i + 1);
            var input = $("<input>").addClass("btn-check")
                    .attr({ type: "radio", name: "fieldPreset", id: id, value: preset.preset, autocomplete: "off",
                        "aria-keyshortcuts": key })
                    .prop({ checked: Boolean(choice) && preset.preset === choice.current, disabled: disabled });
            var label = $("<label>").addClass("btn btn-sm btn-outline-secondary")
                    .attr({ "for": id, title: preset.description + " (" + key + ")" }).text(preset.label);
            return $("<span>").append(input, label);
        }));
        $("#keepField").prop("checked", Boolean(choice) && choice.kept);
        $("#keepFieldLabel").text("Keep for " + (name || "this bowler"));
        $("#field").removeClass("hidden");
        return choice ? choice.field : null;
    }

    return {
        start: function () {
            $("#fieldPresets").on("change", "input", function () {
                send("/match/field", { preset: this.value, bowlerName: bowler() });
            });
            $("#keepField").on("change", function () {
                send("/match/keepField", { keep: this.checked, bowlerName: bowler() });
            });
            $("#editField").on("click", function () {
                if (controls && controls.bowlers[bowler()]) {
                    editor.open(controls, bowler());
                }
            });
            // The field on offer follows the choice of bowler
            $("#bowlers").on("change", "input", function () {
                var field = draw();
                showField(field);
                showReading(field);
            });
        },

        // Returns the field the bowler in mind would bowl to, or null if the user has none to set
        render: function (fieldControls) {
            if (!fieldControls || !$("#field").length) {
                return null;
            }
            controls = fieldControls;
            return draw();
        },

        closeEditor: editor.close
    };
}
