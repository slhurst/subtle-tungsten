// The sounds of play, made up on the spot with the Web Audio API, so there are no recordings to license or download.
// Sound is off until the user turns it on, and the browser remembers the choice.

function createSound() {
    var AudioContext = window.AudioContext || window.webkitAudioContext;
    // Storage can be unavailable, e.g. in a private window, in which case the choice lasts for the page only
    var on = false;
    try {
        on = localStorage.getItem("sound") === "on";
    } catch (e) {
        // Stay quiet until the user chooses
    }
    var context = null;
    var output = null;
    var noise = null;

    // Browsers only let a page make sounds once the user has done something on it, so this is called from their actions
    function wake() {
        if (!on || !AudioContext) {
            return;
        }
        if (!context) {
            context = new AudioContext();
            output = context.createGain();
            output.gain.value = .5;
            output.connect(context.destination);
            noise = context.createBuffer(1, context.sampleRate * 2, context.sampleRate);
            var samples = noise.getChannelData(0);
            for (var i = 0; i < samples.length; i++) {
                samples[i] = Math.random() * 2 - 1;
            }
        }
        if (context.state === "suspended") {
            // If the browser still won't allow it, the next thing the user does tries again
            context.resume().catch(function () {});
        }
    }

    // A volume that rises to its peak over `attack` seconds and has died away `length` seconds after it began
    function envelope(at, peak, attack, length) {
        var gain = context.createGain();
        gain.gain.setValueAtTime(.0001, at);
        gain.gain.exponentialRampToValueAtTime(peak, at + attack);
        gain.gain.exponentialRampToValueAtTime(.0001, at + length);
        gain.connect(output);
        return gain;
    }

    // Noise with only the pitches around `frequency` let through
    function hiss(at, frequency, sharpness, peak, attack, length) {
        var source = context.createBufferSource();
        source.buffer = noise;
        var filter = context.createBiquadFilter();
        filter.type = "bandpass";
        filter.frequency.value = frequency;
        filter.Q.value = sharpness;
        source.connect(filter);
        filter.connect(envelope(at, peak, attack, length));
        source.start(at);
        source.stop(at + length);
    }

    // A tone sliding from one pitch to another
    function tone(at, from, to, peak, length) {
        var oscillator = context.createOscillator();
        oscillator.type = "triangle";
        oscillator.frequency.setValueAtTime(from, at);
        oscillator.frequency.exponentialRampToValueAtTime(to, at + length);
        oscillator.connect(envelope(at, peak, .005, length));
        oscillator.start(at);
        oscillator.stop(at + length);
    }

    // Leather on willow
    function knock(at, strength) {
        hiss(at, 1700, 3, strength, .002, .06);
        tone(at, 240, 110, strength * .8, .09);
    }

    function crowd(at, peak, length) {
        hiss(at, 700, .7, peak, length * .3, length);
        hiss(at, 1500, 1.2, peak * .6, length * .4, length);
    }

    // The ball or a hand breaking the wicket
    function clatter(at) {
        [0, .06, .13].forEach(function (delay, i) {
            hiss(at + delay, 2600 - i * 500, 6, .9, .002, .08);
            tone(at + delay, 520 - i * 90, 300 - i * 60, .3, .1);
        });
    }

    // What the crowd makes of a four, a six and a wicket
    function cheer(at) {
        crowd(at, .35, 1.2);
    }

    function roar(at) {
        crowd(at, .55, 1.9);
        tone(at + .15, 500, 900, .08, .5);
    }

    function groan(at) {
        crowd(at, .4, 1.4);
        tone(at + .05, 330, 150, .12, .8);
    }

    // Each sound of its own, and for a ball that isn't watched in 3D, where they come one at a time, those of a
    // boundary and a wicket together
    var SOUNDS = {
        stumps: clatter,
        cheer: cheer,
        roar: roar,
        groan: groan,
        // The fielders all asking at once, up and then down
        appeal: function (at) {
            [0, .03, .07].forEach(function (delay, i) {
                tone(at + delay, 250 + i * 45, 430 + i * 60, .16, .3);
                tone(at + delay + .28, 430 + i * 60, 300 + i * 40, .16, .4);
            });
            hiss(at, 1100, 2, .3, .08, .7);
        },
        // Hands clapping out of time with one another, dying away
        applause: function (at) {
            for (var i = 0; i < 70; i++) {
                var when = i * .03 + Math.random() * .03;
                hiss(at + when, 1100 + Math.random() * 900, 1.5, .28 * (1 - when / 2.4), .002, .05);
            }
            crowd(at, .2, 2);
        },
        bat: function (at) {
            knock(at, .5);
        },
        // The ball on a helmet, the ribs or a glove, duller than on a bat, and the crowd wincing at it
        blow: function (at) {
            tone(at, 150, 70, .5, .12);
            hiss(at, 600, 2, .3, .002, .07);
            crowd(at + .12, .28, 1.1);
            tone(at + .15, 300, 180, .08, .6);
        },
        four: function (at) {
            knock(at, .9);
            cheer(at + .1);
        },
        six: function (at) {
            knock(at, 1);
            roar(at + .1);
        },
        // The stumps clattering, then a groan
        wicket: function (at) {
            clatter(at);
            groan(at + .15);
        }
    };

    return {
        supported: function () {
            return !!AudioContext;
        },

        on: function () {
            return on;
        },

        // To be called from the user's own action, so that the browser lets sounds start
        set: function (choice) {
            on = choice;
            try {
                localStorage.setItem("sound", on ? "on" : "off");
            } catch (e) {
                // The choice isn't remembered, but still applies to this page
            }
            wake();
        },

        wake: wake,

        // name: one of SOUNDS. Nothing is saved up while the browser won't play
        play: function (name) {
            if (on && context && context.state === "running") {
                SOUNDS[name](context.currentTime + .01);
            }
        }
    };
}
