// The stage that key moments are played on (docs/3d-moments.md). It draws a MomentScript, which the server works out:
// where everything is, in metres and milliseconds. Nothing here decides where anything goes. It interpolates the
// script's tracks, works out which way a figure faces and how its legs go from how its track is moving, and hangs
// poses, the stumps' flight and the celebrations off the script's cues.
//
// Everything shown is a pure function of the script and a time in it, so a replay from another angle, in slow motion,
// is the same moment played again, and one frame can be drawn on its own.
//
// The script's axes: the ball is bowled towards +z, a right-hander's off side is +x, and y is up. A figure is posed in
// its own space, in which it faces +z and its left is +x, and a left-hander is the same figure mirrored.
//
// This is the page's way into the stage's ES modules: it builds the stage and plays a script on it, and the parts it
// draws with are the modules beside it in moments3d/, which it imports by relative paths. It is imported with
// import() when the first moment is played, so a page that never plays one never downloads them or three.js.

import * as THREE from "three";
import { STUMPS_Z, CREASE_Z, BALL_RADIUS, smooth, lerp, lerp3, unit3, seedOf } from "./moments3d/sums.js";
import { PLAIN, along, groundOf, kitsOf, prepare, ballAt, cheering } from "./moments3d/script.js";
import { mesh, buildMiddle, colourOf, brandTexture, buildSurround, bounceCrowd, discard, buildStumps, poseWicket,
    shadow } from "./moments3d/ground.js";
import { buildFigure, castAs, fromFigure, ballInHand } from "./moments3d/figures.js";
import { poseBowler, poseStriker, poseNonStriker, poseFielder, poseUmpire } from "./moments3d/actions.js";
import { buildTrophy, CONFETTI, buildConfetti, flyConfetti, poseSquad } from "./moments3d/season.js";
import { CAMERAS, viewOf } from "./moments3d/cameras.js";
import { SKIES, LIGHTS, buildSky } from "./moments3d/sky.js";
import { TRACKED, JUDGED, judgedColour, buildTube, revealTube } from "./moments3d/tracking.js";

// How long the band takes to cross the picture, on either side of the cut to a replay that it covers
const WIPE_MS = 200;

// ---- The stage ----

const RED_BALL = 0xb3171d;
const UNSUPPORTED = "This browser can't draw the moment";

/**
 * Builds the stage in an element, which it fills. There is one for a page: it is built once, and each moment is
 * played on it.
 *
 * It gives back:
 * - supported: whether moments can be played. When they can't, play refuses, and the caller keeps its flourish.
 * - play(script, options): plays a MomentScript through its camera shots, and gives a promise of { skipped } that
 *   is kept when it has been watched or skipped, and broken when it can't be drawn.
 * - frame(script, options): draws one frame and gives back its canvas: the frame options.watchedMs into the shots,
 *   or the script's time options.atMs. The canvas only holds the picture until the browser next draws.
 * - skip(): ends the moment being played.
 * - dispose(): frees everything, for a page that is done with it.
 *
 * In both, options.camera films it all from one camera instead of the script's: a kind of shot, or
 * { from, at, fov }. In play, options.onCue(cue) is called the first time the picture gets to each of the script's
 * cues, which is how the page keeps a result back until it has been seen.
 */
export function createStage(container) {
    const canvas = document.createElement("canvas");
    // The result is told to screen readers by the page, so the picture is hidden from them
    canvas.setAttribute("aria-hidden", "true");
    canvas.style.cssText = "display:block;width:100%;height:100%";
    let renderer;
    try {
        renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true });
    } catch (e) {
        return {
            supported: false,
            play: function () {
                return Promise.reject(new Error(UNSUPPORTED));
            },
            frame: function () {
                return null;
            },
            skip: function () {
            },
            dispose: function () {
            }
        };
    }
    const frameElement = document.createElement("div");
    frameElement.style.cssText = "position:relative;width:100%;height:100%;overflow:hidden";
    const tag = document.createElement("div");
    tag.textContent = "REPLAY";
    tag.setAttribute("aria-hidden", "true");
    tag.style.cssText = "position:absolute;right:12px;top:12px;padding:4px 10px;border-radius:4px;color:#fff;"
            + "background:#c22;font:700 .85rem system-ui,sans-serif;letter-spacing:.1em;display:none";
    // What ball-tracking found and what the review came to, over the picture. Like the canvas it is hidden from
    // screen readers, who are told the result by the page
    const overlay = document.createElement("div");
    overlay.setAttribute("aria-hidden", "true");
    overlay.style.cssText = "position:absolute;inset:0;pointer-events:none;font-family:system-ui,sans-serif;"
            + "color:#fff;container-type:size";
    const panel = document.createElement("div");
    panel.style.cssText = "position:absolute;left:3%;bottom:12%;display:none;min-width:15em;"
            + "font-size:clamp(.7rem,3.2cqh,1.15rem);border-radius:.4em;overflow:hidden;"
            + "box-shadow:0 2px 10px rgba(0,0,0,.45)";
    const rows = ["Pitching", "Impact", "Wickets"].map(function (name) {
        const row = document.createElement("div");
        row.style.cssText = "display:flex;margin-top:2px;transition:opacity .2s";
        const label = document.createElement("span");
        label.textContent = name.toUpperCase();
        label.style.cssText = "flex:0 0 7.6em;box-sizing:border-box;padding:.4em .7em;"
                + "background:rgba(8,16,32,.9);font-weight:600;letter-spacing:.06em";
        const judged = document.createElement("span");
        judged.style.cssText = "flex:1;padding:.4em .8em;font-weight:700;white-space:nowrap";
        row.appendChild(label);
        row.appendChild(judged);
        panel.appendChild(row);
        return { row: row, judged: judged };
    });
    const banner = document.createElement("div");
    banner.style.cssText = "position:absolute;right:3%;bottom:12%;display:none;"
            + "text-align:center;font-size:clamp(.8rem,3.6cqh,1.3rem);border-radius:.4em;overflow:hidden;"
            + "box-shadow:0 2px 10px rgba(0,0,0,.45);min-width:9em";
    const bannerVerdict = document.createElement("div");
    bannerVerdict.style.cssText = "padding:.25em 1em;font-weight:800;font-size:1.7em;letter-spacing:.08em";
    const bannerWhy = document.createElement("div");
    bannerWhy.style.cssText = "padding:.3em 1em;background:rgba(8,16,32,.9);font-weight:600;white-space:nowrap";
    banner.appendChild(bannerVerdict);
    banner.appendChild(bannerWhy);
    overlay.appendChild(panel);
    overlay.appendChild(banner);
    frameElement.appendChild(canvas);
    frameElement.appendChild(tag);
    frameElement.appendChild(overlay);
    // The band that crosses the picture as it cuts to a replay
    const wipe = document.createElement("div");
    wipe.setAttribute("aria-hidden", "true");
    wipe.style.cssText = "position:absolute;top:0;bottom:0;left:-30%;width:160%;display:none;pointer-events:none;"
            + "background:linear-gradient(90deg,#fff 0 1.5%,#c22 1.5% 3.5%,#0c1a30 3.5% 96.5%,#c22 96.5% 98.5%,#fff 98.5%)";
    frameElement.appendChild(wipe);
    container.appendChild(frameElement);
    // Sharp enough on a dense screen without drawing four times the pixels
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));

    const scene = new THREE.Scene();
    const ambient = new THREE.HemisphereLight(0xdcecff, 0x4a6b3c, 1.5);
    scene.add(ambient);
    const sun = new THREE.DirectionalLight(0xfff2d8, 1.8);
    sun.position.set(40, 80, -30);
    scene.add(sun);
    // The floodlights' light, from the pylons at two opposite corners, which is only there when they are on
    const floods = [[1, 1], [-1, -1]].map(function (corner) {
        const flood = new THREE.DirectionalLight(0xf2f6ff, 0);
        flood.position.set(corner[0] * 70, 50, corner[1] * 70);
        scene.add(flood);
        return flood;
    });
    const camera = new THREE.PerspectiveCamera(30, 1, .3, 700);
    const middle = buildMiddle();
    scene.add(middle);
    const wickets = [buildStumps(scene, STUMPS_Z), buildStumps(scene, -STUMPS_Z)];
    const overhead = buildSky(scene);
    let surround = null;
    let surroundOf = null;

    // The sides' colours, which each figure's parts share, so that a cast with colours of its own changes them all
    const colours = {
        skin: new THREE.MeshLambertMaterial({ color: 0xd9a47a }),
        hair: new THREE.MeshLambertMaterial({ color: 0x4b3323 }),
        whites: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        pads: new THREE.MeshLambertMaterial({ color: 0xfbfaf4 }),
        boots: new THREE.MeshLambertMaterial({ color: 0xe6e6e6 }),
        dark: new THREE.MeshLambertMaterial({ color: 0x22262e }),
        batting: new THREE.MeshLambertMaterial({ color: PLAIN.batting }),
        fielding: new THREE.MeshLambertMaterial({ color: PLAIN.fielding }),
        battingShirt: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        battingSponsor: new THREE.MeshLambertMaterial({ visible: false }),
        fieldingSponsor: new THREE.MeshLambertMaterial({ visible: false }),
        battingLegs: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        fieldingShirt: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        fieldingLegs: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        gloves: new THREE.MeshLambertMaterial({ color: 0xc9762f }),
        steel: new THREE.MeshLambertMaterial({ color: 0x7d848c }),
        coat: new THREE.MeshLambertMaterial({ color: 0xf6f6f2 }),
        hat: new THREE.MeshLambertMaterial({ color: 0xf1ead6 })
    };
    const fielderKit = {
        shirt: colours.fieldingShirt, legs: colours.fieldingLegs, skin: colours.skin, hair: colours.hair,
        boots: colours.boots, cap: colours.fielding, dark: colours.dark, sponsor: colours.fieldingSponsor
    };
    const batterKit = Object.assign({}, fielderKit, {
        shirt: colours.battingShirt, legs: colours.battingLegs, cap: colours.batting, sponsor: colours.battingSponsor, hat: "helmet", steel: colours.steel, pads: colours.pads, gloves: colours.pads, bat: true,
        sticker: PLAIN.batting, sleeves: true
    });
    const umpireKit = Object.assign({}, fielderKit, {
        shirt: colours.coat, legs: colours.dark, cap: colours.hat, hat: "wide", boots: colours.dark, sleeves: true,
        sponsor: null
    });
    const figures = {
        bowler: buildFigure(scene, fielderKit),
        striker: buildFigure(scene, batterKit),
        nonStriker: buildFigure(scene, batterKit),
        keeper: buildFigure(scene, Object.assign({}, fielderKit, { pads: colours.pads, gloves: colours.gloves })),
        umpire: buildFigure(scene, umpireKit),
        squareLegUmpire: buildFigure(scene, umpireKit)
    };
    const fielders = [];
    for (let i = 0; i < 9; i++) {
        fielders.push(buildFigure(scene, fielderKit));
    }

    const onField = Object.keys(figures).map(function (actor) {
        return figures[actor];
    }).concat(fielders);

    // The materials of the skins and hairs there have been so far, by colour, as many players share each
    const painted = {};
    function paint(part, colour) {
        if (!colour) {
            return colours[part];
        }
        if (!painted[colour]) {
            painted[colour] = new THREE.MeshLambertMaterial({ color: colour });
        }
        return painted[colour];
    }

    // Whether the script's players are women, and how big its ball is against the one built, which is a men's
    let women = false;
    let ballSize = 1;

    // What only a season's moment has, which is built when the first one is played: the club's side, in the kit the
    // script gives the batting side but capped as fielders are, the two trophies and the paper
    let season = null;
    function seasonal() {
        if (!season) {
            const squadKit = Object.assign({}, fielderKit, {
                shirt: colours.battingShirt, legs: colours.battingLegs, cap: colours.batting,
                sponsor: colours.battingSponsor
            });
            season = { squad: [], trophies: { LEAGUE: buildTrophy("LEAGUE"), CUP: buildTrophy("CUP") },
                confetti: buildConfetti(), dressed: null };
            for (let i = 0; i < 11; i++) {
                season.squad.push(buildFigure(scene, squadKit));
            }
            scene.add(season.trophies.LEAGUE);
            scene.add(season.trophies.CUP);
            scene.add(season.confetti);
        }
        return season;
    }

    // Puts a season's side where it is at a time, the trophy in its captain's hands and the paper in the air, or
    // puts them all away for a script that has no side, whose crowd cheers what happens in the match
    function celebrate(playing, t) {
        if (!playing.squad.length) {
            if (season) {
                season.squad.forEach(function (figure) {
                    figure.root.visible = false;
                });
                season.trophies.LEAGUE.visible = season.trophies.CUP.visible = season.confetti.visible = false;
            }
            const cheer = cheering(playing, t);
            bounceCrowd(surround, cheer.seconds, cheer.excited);
            return;
        }
        const made = seasonal();
        const lifted = playing.cues.TROPHY;
        const trophy = lifted ? made.trophies[lifted.detail] || made.trophies.CUP : null;
        playing.trophyGrip = trophy ? trophy.userData.grip : 0;
        made.squad.forEach(function (figure, i) {
            figure.root.visible = i < playing.squad.length;
            if (figure.root.visible) {
                poseSquad(figure, playing, playing.squad[i], i, t);
            }
        });
        Object.keys(made.trophies).forEach(function (kind) {
            made.trophies[kind].visible = made.trophies[kind] === trophy;
        });
        const holder = lifted ? made.squad[playing.squad.indexOf(lifted.actor)] : null;
        if (trophy && holder) {
            const hands = fromFigure(holder, lerp3(holder.handL, holder.handR, .5));
            trophy.position.set(hands.x, hands.y, hands.z);
            trophy.rotation.y = holder.heading;
        } else if (trophy) {
            trophy.visible = false;
        }
        const party = playing.cues.CELEBRATE;
        const since = party ? (t - party.t) / 1000 : -1;
        if (made.dressed !== playing.script) {
            // The paper is in the side's colours, with some white and gold
            const kit = kitsOf(playing.script, null).batting || {};
            const papers = [colourOf(kit.shirt, "#7b1e3a"), colourOf(kit.cap, "#f4c430"), "#ffffff", "#f4c430"];
            const colour = new THREE.Color();
            for (let i = 0; i < CONFETTI; i++) {
                made.confetti.setColorAt(i, colour.set(papers[(i * 7 + (i >> 3)) % 4]));
            }
            made.confetti.instanceColor.needsUpdate = true;
            made.dressed = playing.script;
        }
        const about = along(playing.tracks[playing.squad[0]], party ? party.t : 0);
        // The sun is behind the cameras, which are on the middle's side of the celebration, so that the side isn't
        // filmed in its own shade. It's as high as the hour has it
        const sunFrom = (LIGHTS[playing.ground.light] || LIGHTS.DAY).sunFrom;
        const away = unit3([about.x, 0, about.z], [1, 0, 0]);
        const far = Math.hypot(sunFrom[0], sunFrom[2]);
        sun.position.set(-away[0] * far + away[2] * far * .4, sunFrom[1], -away[2] * far - away[0] * far * .4);
        flyConfetti(made.confetti, playing, about, since);
        bounceCrowd(surround, since, 1);
    }

    const ball = mesh(new THREE.SphereGeometry(BALL_RADIUS, 12, 10), RED_BALL);
    scene.add(ball);
    const ballShadow = shadow(.09);
    scene.add(ballShadow);
    const TRAIL = 22;
    // How long a ball that is thrown takes to get from the hand to where the script has it
    const LEAVES_HAND_MS = 150;
    const trail = new THREE.Line(new THREE.BufferGeometry().setAttribute("position",
            new THREE.BufferAttribute(new Float32Array(TRAIL * 3), 3)),
            new THREE.LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: .55 }));
    trail.frustumCulled = false;
    scene.add(trail);
    // A ring round a six that has come down in a stand, where a small ball among the crowd is hard to find. It is
    // drawn over whatever is in front of it
    const lodgedMark = new THREE.Mesh(new THREE.RingGeometry(.82, 1, 40), new THREE.MeshBasicMaterial({
        color: 0xffffff, transparent: true, depthTest: false, depthWrite: false, side: THREE.DoubleSide
    }));
    lodgedMark.renderOrder = 2;
    lodgedMark.visible = false;
    scene.add(lodgedMark);

    // The ball-tracking picture's own ground: the pitch alone, with the strip between the two wickets picked out,
    // and marks for where the ball pitched, where it struck the pad and where it was when it got to the stumps
    const tracker = new THREE.Group();
    tracker.visible = false;
    scene.add(tracker);
    const trackerPitch = new THREE.Mesh(new THREE.PlaneGeometry(3.05, 2 * STUMPS_Z + 2.6),
            new THREE.MeshBasicMaterial({ color: 0x1b3352 }));
    trackerPitch.rotation.x = -Math.PI / 2;
    trackerPitch.position.y = .004;
    tracker.add(trackerPitch);
    const corridor = new THREE.Mesh(new THREE.PlaneGeometry(.2286, 2 * STUMPS_Z),
            new THREE.MeshBasicMaterial({ color: 0x3f74b5 }));
    corridor.rotation.x = -Math.PI / 2;
    corridor.position.y = .008;
    tracker.add(corridor);
    [-CREASE_Z, CREASE_Z, -STUMPS_Z, STUMPS_Z].forEach(function (z) {
        const crease = new THREE.Mesh(new THREE.PlaneGeometry(Math.abs(z) === STUMPS_Z ? 2.64 : 3.05, .05),
                new THREE.MeshBasicMaterial({ color: 0xdfe8f5 }));
        crease.rotation.x = -Math.PI / 2;
        crease.position.set(0, .012, z);
        tracker.add(crease);
    });
    const marker = function (geometry) {
        const made = new THREE.Mesh(geometry, new THREE.MeshBasicMaterial({ transparent: true, opacity: .85 }));
        tracker.add(made);
        return made;
    };
    const pitchedMark = marker(new THREE.CircleGeometry(.075, 24));
    pitchedMark.rotation.x = -Math.PI / 2;
    const impactMark = marker(new THREE.SphereGeometry(BALL_RADIUS * 1.5, 16, 12));
    const stumpsMark = marker(new THREE.SphereGeometry(BALL_RADIUS * 1.25, 16, 12));
    // How bright the ground's light is, which the tracking picture's replaces while it is shown
    const lit = { ambient: SKIES.CLOUDY.ambient, sun: SKIES.CLOUDY.sun };
    const trackerSky = new THREE.Color(0x0a1424);
    let tubes = [];
    let tubesOf = null;

    // Draws the ball-tracking picture of a script at a time, or puts the ground back as it was when there is none
    // to draw. It gives back where the tracked ball is, which once it has struck the pad is on the projected path
    function track(playing, tracking, t) {
        tracker.visible = !!tracking;
        middle.visible = !tracking;
        if (surround) {
            surround.visible = !tracking;
        }
        scene.background = tracking ? trackerSky : null;
        // The tracking picture is lit the same whatever the hour and the weather
        ambient.intensity = tracking ? SKIES.CLOUDY.ambient : lit.ambient;
        sun.intensity = tracking ? SKIES.CLOUDY.sun : lit.sun;
        panel.style.display = tracking ? "block" : "none";
        if (!tracking) {
            return null;
        }
        if (tubesOf !== playing.script) {
            tubes.forEach(function (tube) {
                tracker.remove(tube.mesh);
                discard(tube.mesh);
            });
            const struck = tracking.impactAt.t;
            const pitched = tracking.pitchedAt ? tracking.pitchedAt.t : struck;
            const real = playing.ball ? playing.ball.keys : [];
            // The real path has a corner where it pitched, so it's two tubes there
            tubes = [real.filter(function (key) {
                return key.t <= pitched;
            }), real.filter(function (key) {
                return key.t >= pitched && key.t <= struck;
            })].filter(function (keys) {
                return keys.length > 1;
            }).map(function (keys) {
                return buildTube(keys, TRACKED.real);
            });
            if (tracking.projected.length > 1) {
                tubes.push(buildTube(tracking.projected, TRACKED.projected));
            }
            tubes.forEach(function (tube) {
                tracker.add(tube.mesh);
            });
            tubesOf = playing.script;
        }
        tubes.forEach(function (tube) {
            revealTube(tube, t);
        });
        const projected = tracking.projected;
        const last = projected[projected.length - 1];
        // The one in the plane of the stumps, which a ball that misses goes on past
        const atStumps = projected.reduce(function (nearest, key) {
            return Math.abs(key.z - STUMPS_Z) < Math.abs(nearest.z - STUMPS_Z) ? key : nearest;
        }, last);
        const marks = [
            [pitchedMark, tracking.pitchedAt, tracking.pitching, rows[0]],
            [impactMark, tracking.impactAt, tracking.impact, rows[1]],
            [stumpsMark, atStumps, tracking.wickets, rows[2]]
        ];
        marks.forEach(function (mark, i) {
            const at = mark[1];
            const shown = at ? t >= at.t : t >= tracking.impactAt.t;
            mark[0].visible = !!at && shown;
            if (at) {
                mark[0].position.set(at.x, i ? Math.max(at.y, BALL_RADIUS) : .016, at.z);
                mark[0].material.color.set(judgedColour(mark[2], i === 1));
            }
            mark[3].row.style.opacity = shown ? "1" : ".35";
            mark[3].judged.textContent = shown ? at ? JUDGED[mark[2]] : "Full toss" : "";
            mark[3].judged.style.background = shown ? at ? judgedColour(mark[2], i === 1) : "#5b6676"
                    : "rgba(8,16,32,.75)";
        });
        if (t <= tracking.impactAt.t) {
            return ballAt(playing, t);
        }
        return along({ keys: projected, gone: projected.map(function () {
            return 0;
        }) }, t);
    }

    // Puts the verdict up, once a review has one: over the ball-tracking when the ball has got to the stumps, and
    // otherwise as the umpire gives it
    function announce(playing, tracking, t) {
        const cue = playing.cues.VERDICT;
        const reviewed = playing.script.tracking;
        const projected = tracking ? tracking.projected : [];
        const out = tracking ? tracking.verdict === "OUT" : cue && cue.detail === "OUT";
        const shown = tracking ? t >= projected[projected.length - 1].t + 60 : cue && t >= cue.t;
        banner.style.display = shown ? "block" : "none";
        if (!shown) {
            return;
        }
        const given = reviewed ? reviewed.decision === "OUT" : !!playing.cues.FINGER;
        bannerVerdict.textContent = out ? "OUT" : "NOT OUT";
        bannerVerdict.style.background = out ? TRACKED.out : TRACKED.notOut;
        bannerWhy.textContent = reviewed && reviewed.umpiresCall ? "Umpire\u2019s call" : given === out ? "Decision stands"
                : "Decision overturned";
    }

    // Builds the ground the script is played at, unless the last one was played there too, turns it for the end the
    // ball is bowled towards, lights it, and puts the sides in their colours. It gives back the ground
    function dress(script, options) {
        const setting = options && options.setting || null;
        const ground = groundOf(script, setting);
        // The sky, the light and the end change during a match, and none of them changes what is built
        const built = JSON.stringify([ground.boundaryM, ground.boundary, ground.stands, ground.floodlights,
            ground.crowd, ground.boards]);
        if (built !== surroundOf) {
            if (surround) {
                scene.remove(surround);
                discard(surround);
            }
            surround = buildSurround(ground);
            surroundOf = built;
            scene.add(surround);
        }
        surround.rotation.y = ground.turned ? Math.PI : 0;

        const weather = SKIES[ground.sky] || SKIES.CLOUDY;
        const light = LIGHTS[ground.light] || LIGHTS.DAY;
        // A match's clouds are where they were for its last moment, as they go by what doesn't change in it
        overhead.dress(Object.assign({ pylonsAt: surround.userData.pylonsAt }, ground), seedOf(built));
        ambient.color.set(weather.above);
        ambient.groundColor.set(weather.below);
        lit.ambient = ambient.intensity = weather.ambient * light.ambient;
        sun.color.set(light.sunColour);
        lit.sun = sun.intensity = weather.sun * light.sun;
        sun.position.fromArray(light.sunFrom);
        floods.forEach(function (flood) {
            flood.intensity = ground.floodlights === "ON" ? light.floods : 0;
        });

        // A day-night match's ball is pink
        ball.material.color.set(colourOf(setting && setting.ball, RED_BALL));

        const kits = kitsOf(script, setting);
        ["batting", "fielding"].forEach(function (side) {
            const kit = kits[side] || {};
            colours[side + "Shirt"].color.set(colourOf(kit.shirt, PLAIN.whites));
            colours[side + "Legs"].color.set(colourOf(kit.trousers, PLAIN.whites));
            colours[side].color.set(colourOf(kit.cap, PLAIN[side]));
            dressSponsor(colours[side + "Sponsor"], kit.sponsor);
        });
        // A script from before there were women's matches says nothing, and is a men's
        const cast = script.cast || {};
        women = cast.category === "WOMEN";
        ballSize = (cast.ballRadiusM || BALL_RADIUS) / BALL_RADIUS;
        return ground;
    }

    // Makes each figure whoever the script has it as. The umpires are always men
    function castFigures(playing) {
        const looks = playing.cast.looks || {};
        Object.keys(figures).forEach(function (actor) {
            const umpire = actor === "umpire" || actor === "squareLegUmpire";
            castAs(figures[actor], women && !umpire, looks[actor], paint);
        });
        fielders.forEach(function (fielder, i) {
            castAs(fielder, women, looks[playing.fielders[i]], paint);
        });
        if (playing.squad.length) {
            seasonal().squad.forEach(function (player, i) {
                castAs(player, women, looks[playing.squad[i]], paint);
            });
        }
    }

    // A script dressed, cast and ready to play
    function ready(script, options) {
        const playing = prepare(script, dress(script, options));
        castFigures(playing);
        return playing;
    }

    // Writes a side's sponsor on its shirts, or takes it off when it has none. The name is only drawn again when it
    // changes, which is once a match
    function dressSponsor(material, sponsor) {
        const said = sponsor && sponsor.name ? JSON.stringify(sponsor) : "";
        if (material.userData.said === said) {
            return;
        }
        material.userData.said = said;
        if (material.map) {
            material.map.dispose();
            material.map = null;
        }
        if (said) {
            material.map = brandTexture(sponsor, 288, 96);
        }
        material.visible = !!said;
        material.needsUpdate = true;
    }

    // Part of the way from one place to another
    function between(a, b, u) {
        return { x: lerp(a.x, b.x, u), y: lerp(a.y, b.y, u), z: lerp(a.z, b.z, u) };
    }

    // Puts everything where it is at a time in the script, and films it
    function show(playing, t, shot, options) {
        const trackBall = ballAt(playing, t);
        Object.keys(figures).forEach(function (actor) {
            figures[actor].root.visible = !!playing.tracks[actor];
        });
        if (playing.tracks.bowler) {
            poseBowler(figures.bowler, playing, t);
        }
        if (playing.tracks.striker) {
            poseStriker(figures.striker, playing, t);
        }
        if (playing.tracks.nonStriker) {
            poseNonStriker(figures.nonStriker, playing, t);
        }
        if (playing.tracks.keeper) {
            poseFielder(figures.keeper, playing, "keeper", t, trackBall);
        }
        ["umpire", "squareLegUmpire"].forEach(function (actor) {
            if (playing.tracks[actor]) {
                poseUmpire(figures[actor], playing, actor, t);
            }
        });
        fielders.forEach(function (figure, i) {
            figure.root.visible = i < playing.fielders.length;
            if (figure.root.visible) {
                poseFielder(figure, playing, playing.fielders[i], t, trackBall);
            }
        });
        wickets.forEach(function (wicket) {
            poseWicket(wicket, playing, t);
        });
        celebrate(playing, t);

        const filmed = options && options.camera;
        // Ball-tracking is a picture of its own, which the script's tracking shot or a camera asked for shows
        const tracking = playing.script.tracking && (filmed ? filmed === "TRACKING" : shot.kind === "TRACKING")
                ? playing.script.tracking : null;
        const tracked = track(playing, tracking, t);
        announce(playing, tracking, t);
        if (tracking) {
            // Only the ball, its path and the stumps
            Object.keys(figures).forEach(function (actor) {
                figures[actor].root.visible = false;
            });
            fielders.forEach(function (figure) {
                figure.root.visible = false;
            });
        }

        let where = tracking ? tracked : trackBall;
        const taken = playing.taken;
        const catcher = taken ? figures[taken.actor] || fielders[playing.fielders.indexOf(taken.actor)] : null;
        let inHand = !!(where && catcher && t > taken.t);
        if (inHand) {
            // Once it's caught the ball is in the catcher's hand, wherever that goes
            where = between(where, ballInHand(catcher), smooth(taken.t, taken.t + 120, t));
        }
        const held = playing.held;
        const holder = held && !tracking ? figures[held.actor] || fielders[playing.fielders.indexOf(held.actor)] : null;
        if (where && holder && t > held.from && t < held.to + LEAVES_HAND_MS) {
            // And one that is picked up is in the fielder's hand until they throw it, if they do, which it leaves for
            // where the script has it thrown from
            const left = held.to < Infinity ? smooth(held.to, held.to + LEAVES_HAND_MS, t) : 0;
            where = between(where, ballInHand(holder), smooth(held.from, held.from + 120, t) * (1 - left));
            inHand = true;
        }
        // What the cameras follow, which isn't the ball until it's let go
        const followed = where || (playing.ball ? playing.ball.keys[0] : { x: 0, y: 1, z: 0 });
        const carried = !where && !tracking && playing.ball && playing.tracks.bowler;
        if (carried) {
            // Until then it's in the bowler's hand, which comes to where the script lets it go from
            const first = playing.ball.keys[0];
            where = between(ballInHand(figures.bowler), first, smooth(first.t - 80, first.t, t));
        }
        ball.visible = ballShadow.visible = !!where;
        trail.visible = !!where && !carried;
        if (tracking) {
            ballShadow.visible = trail.visible = false;
        }
        if (where) {
            ball.position.set(where.x, Math.max(where.y, BALL_RADIUS * ballSize), where.z);
            ballShadow.position.set(where.x, .03, where.z);
            const positions = trail.geometry.attributes.position;
            let last = where;
            for (let i = 0; i < TRAIL; i++) {
                const earlier = i && !inHand ? ballAt(playing, t - i * 12) || last : last;
                positions.setXYZ(i, earlier.x, Math.max(earlier.y, BALL_RADIUS * ballSize), earlier.z);
                last = earlier;
            }
            positions.needsUpdate = true;
        }

        const chosen = options && options.camera;
        const view = chosen && chosen.from ? chosen
                : (CAMERAS[chosen] || CAMERAS[shot.kind] || CAMERAS.WIDE)(viewOf(playing, shot, t), followed);
        camera.position.fromArray(view.from);
        // A narrow picture keeps what a wide one shows from side to side, by seeing more above and below
        camera.fov = 2 * Math.atan(Math.tan(view.fov * Math.PI / 360) * Math.max(1, 1.6 / camera.aspect))
                * 180 / Math.PI;
        camera.lookAt(view.at[0], view.at[1], view.at[2]);
        camera.updateProjectionMatrix();
        // Drawn bigger the further off it is, or it would be lost against the crowd, as television picks it out
        ball.scale.setScalar(ballSize * (tracking ? 1 : Math.max(1, camera.position.distanceTo(ball.position)
                * Math.tan(camera.fov * Math.PI / 360) / 2.9)));
        const lodged = tracking ? null : playing.lodged;
        lodgedMark.visible = !!lodged && t >= lodged.t;
        if (lodgedMark.visible) {
            // It closes in on the ball over half a second and stays, the same size in the picture however far off
            const closing = 1 - smooth(lodged.t, lodged.t + 500, t);
            lodgedMark.position.set(lodged.x, lodged.y, lodged.z);
            lodgedMark.quaternion.copy(camera.quaternion);
            lodgedMark.scale.setScalar(camera.position.distanceTo(lodgedMark.position)
                    * Math.tan(camera.fov * Math.PI / 360) * (.045 + .13 * closing));
            lodgedMark.material.opacity = .95 - .45 * closing;
        }
        overhead.show(t, camera, season ? onField.concat(season.squad) : onField, !!tracking);
        tag.style.display = shot.replay && !chosen ? "block" : "none";
        renderer.render(scene, camera);
    }

    // The shot being shown so long into watching a script, the script's time within it, and whether there is more
    // to watch
    function after(playing, watched) {
        const shots = playing.shots;
        for (let i = 0; i < shots.length; i++) {
            const lasts = (shots[i].toMs - shots[i].fromMs) / shots[i].rate;
            if (watched < lasts) {
                // How long ago the cut to a replay was, or how far off it is
                const cut = i > 0 && shots[i].replay && !shots[i - 1].replay ? watched
                        : i + 1 < shots.length && shots[i + 1].replay && !shots[i].replay ? watched - lasts : null;
                return { shot: shots[i], t: shots[i].fromMs + watched * shots[i].rate, more: true, cut: cut };
            }
            watched -= lasts;
        }
        const last = shots[shots.length - 1] || { kind: "WIDE", fromMs: 0, toMs: playing.script.durationMs };
        return { shot: last, t: last.toMs, more: false, cut: null };
    }

    // Puts the band where it is so long after the cut to a replay, or before it, or takes it away. It covers the whole
    // picture as the picture changes
    function cross(sinceMs) {
        const crossing = sinceMs !== null && Math.abs(sinceMs) < WIPE_MS;
        wipe.style.display = crossing ? "block" : "none";
        if (crossing) {
            wipe.style.transform = "translateX(" + (sinceMs / WIPE_MS * 100).toFixed(2) + "%) skewX(-12deg)";
        }
    }

    // Shows the frame so long into watching a script, and gives back what after does
    function showAfter(playing, watched, options) {
        const now = after(playing, watched);
        show(playing, now.t, now.shot, options);
        cross(options && options.camera ? null : now.cut);
        return now;
    }

    // Tells whoever is playing the moment of each cue the first time the picture gets to it, so that the page can
    // hold a result back until it has been seen. A slow-motion replay goes over cues that have been told already
    function tell(playing, told, t, options) {
        if (!options || typeof options.onCue !== "function") {
            return;
        }
        (playing.script.cues || []).forEach(function (cue, i) {
            if (!told[i] && t >= cue.t) {
                told[i] = true;
                try {
                    options.onCue(cue);
                } catch (e) {
                    // The page's mistake mustn't stop the moment, whose end something may be waiting for
                    console.error(e);
                }
            }
        });
    }

    let lost = false;
    let disposed = false;
    let current = null;
    let request = 0;
    let shown = null;

    function resize() {
        const width = Math.max(1, frameElement.clientWidth);
        const height = Math.max(1, frameElement.clientHeight);
        renderer.setSize(width, height, false);
        camera.aspect = width / height;
        camera.updateProjectionMatrix();
    }

    function stop(outcome, error) {
        const was = current;
        current = null;
        cancelAnimationFrame(request);
        request = 0;
        tag.style.display = "none";
        panel.style.display = banner.style.display = wipe.style.display = "none";
        if (was) {
            if (error) {
                was.reject(error);
            } else {
                was.resolve(outcome);
            }
        }
    }

    function tick(now) {
        request = 0;
        if (!current) {
            return;
        }
        // The time is only counted while it's being watched, so a moment waits for a tab that was hidden
        current.watched += Math.min(100, now - (current.last === null ? now : current.last));
        current.last = now;
        shown = { playing: current.playing, watched: current.watched, options: current.options };
        const reached = showAfter(current.playing, current.watched, current.options);
        tell(current.playing, current.told, reached.t, current.options);
        // Being told of a cue may have ended the moment
        if (!current) {
            return;
        }
        if (reached.more) {
            request = requestAnimationFrame(tick);
        } else {
            stop({ skipped: false });
        }
    }

    function wake() {
        if (current && !request && !document.hidden) {
            current.last = null;
            request = requestAnimationFrame(tick);
        }
    }

    // Nothing is drawn for a tab nobody is looking at
    function onVisibility() {
        if (document.hidden) {
            cancelAnimationFrame(request);
            request = 0;
        } else {
            wake();
        }
    }

    function onLost(event) {
        // Asking for it back is what lets a later moment be played
        event.preventDefault();
        lost = true;
        stop(null, new Error("The 3D picture was lost"));
    }

    function onRestored() {
        lost = false;
    }

    document.addEventListener("visibilitychange", onVisibility);
    canvas.addEventListener("webglcontextlost", onLost);
    canvas.addEventListener("webglcontextrestored", onRestored);
    // The stage is as big as the element it's in, which can change without the window changing
    const observer = new ResizeObserver(function () {
        resize();
        if (shown && !request && !lost) {
            showAfter(shown.playing, shown.watched, shown.options);
        }
    });
    observer.observe(frameElement);
    resize();

    return {
        get supported() {
            return !lost && !disposed;
        },
        play: function (script, options) {
            stop({ skipped: true });
            if (lost || disposed) {
                return Promise.reject(new Error(UNSUPPORTED));
            }
            return new Promise(function (resolve, reject) {
                try {
                    current = {
                        playing: ready(script, options), watched: 0, last: null,
                        options: options || null, told: [],
                        resolve: resolve, reject: reject
                    };
                    shown = { playing: current.playing, watched: 0, options: current.options };
                    showAfter(current.playing, 0, current.options);
                } catch (e) {
                    current = null;
                    reject(e);
                    return;
                }
                wake();
            });
        },
        frame: function (script, options) {
            stop({ skipped: true });
            if (lost || disposed) {
                return null;
            }
            const playing = ready(script, options);
            resize();
            if (options && options.atMs !== undefined) {
                const kind = CAMERAS[options.camera] ? options.camera : "WIDE";
                show(playing, options.atMs, { kind: kind, fromMs: 0, toMs: script.durationMs, replay: false },
                        options);
            } else {
                showAfter(playing, options && options.watchedMs || 0, options);
            }
            shown = null;
            return canvas;
        },
        skip: function () {
            stop({ skipped: true });
        },
        dispose: function () {
            if (disposed) {
                return;
            }
            stop({ skipped: true });
            disposed = true;
            observer.disconnect();
            document.removeEventListener("visibilitychange", onVisibility);
            canvas.removeEventListener("webglcontextlost", onLost);
            canvas.removeEventListener("webglcontextrestored", onRestored);
            discard(scene);
            Object.keys(colours).forEach(function (name) {
                colours[name].dispose();
            });
            Object.keys(painted).forEach(function (colour) {
                painted[colour].dispose();
            });
            renderer.dispose();
            frameElement.remove();
        }
    };
}
