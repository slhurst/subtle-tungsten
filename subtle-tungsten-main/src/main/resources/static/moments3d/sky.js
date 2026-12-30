// The 3D stage's sky (moments3d.js), and what the light does under it: the dome with its clouds, the rain, and at night
// the pool of light the floodlights make and the shadows they throw.

import * as THREE from "three";
import { clamp, lerp, smooth, seeded } from "./sums.js";

// What the sky and the light do to the picture. The dome goes from `horizon` to `zenith`, with `sky` between them.
// `cover` is how much of it is cloud, and `cloud` the top and underside of one
export const SKIES = {
    CLEAR: { sky: 0x6fb2ee, horizon: 0xc9e3f7, zenith: 0x3f86d2, above: 0xdcecff, below: 0x4a6b3c, ambient: 1.5,
        sun: 2.1, cover: .12, cloud: [0xffffff, 0xdfe8f0] },
    CLOUDY: { sky: 0x9ccbf0, horizon: 0xdcebf6, zenith: 0x5b9ddc, above: 0xdcecff, below: 0x4a6b3c, ambient: 1.5,
        sun: 1.8, cover: .5, cloud: [0xffffff, 0xc3ced8] },
    OVERCAST: { sky: 0xb4bcc4, horizon: 0xd3d8dc, zenith: 0x98a1aa, above: 0xe6eaee, below: 0x556b4c, ambient: 1.9,
        sun: .55, cover: 1, cloud: [0xc6ccd2, 0xa0a8b0] },
    RAIN: { sky: 0x7c858e, horizon: 0xa1a9b0, zenith: 0x5f6871, above: 0xcfd6dd, below: 0x4a5d44, ambient: 1.55,
        sun: .3, cover: 1, cloud: [0x8a939c, 0x666f78] }
};

// The sun's place is where its light comes from. `dusk` is how far the hour's own colours have taken the sky over, from
// `duskHorizon` up to `duskZenith`
export const LIGHTS = {
    DAY: { dusk: 0, ambient: 1, sun: 1, sunColour: 0xfff2d8, sunFrom: [40, 80, -30], floods: 0 },
    EVENING: { dusk: .6, duskHorizon: 0xffb27a, duskZenith: 0x6f7fb0, ambient: .8, sun: .75, sunColour: 0xffb070,
        sunFrom: [-80, 22, 30], floods: .5 },
    NIGHT: { dusk: 1, duskHorizon: 0x1c2a48, duskZenith: 0x050914, ambient: .2, sun: 0, sunColour: 0xfff2d8,
        sunFrom: [40, 80, -30], floods: 1.15 }
};

const DOME_RADIUS = 600;
const CLOUDS = 26;
const PUFFS = 7;
// Rain is drawn in a box about the camera, which is as far off as a streak can be seen
const STREAKS = 900;
const RAIN_BOX = [36, 16, 36];
const RAIN_FALLS = 9;
// How high the lamps are, and a figure, which is what a shadow's length comes from
const LAMPS_HIGH = 46;
const FIGURE_HIGH = 1.8;
// More than are ever on the field, a season's side and all
const MOST_FIGURES = 32;
const PYLONS = [45, 135, 225, 315];

function wrap(x, size) {
    return ((x % size) + size) % size;
}

// Builds the sky over a scene. It gives back:
// - dress(ground, seed): the sky, clouds, rain and lights of a ground, the clouds placed by the seed
// - show(t, camera, figures, hidden): puts it all where it is at a script's time, for the figures on the field
export function buildSky(scene) {
    const above = new THREE.Group();
    scene.add(above);

    const domeShape = new THREE.SphereGeometry(DOME_RADIUS, 24, 24);
    domeShape.setAttribute("color", new THREE.BufferAttribute(new Float32Array(domeShape.attributes.position.count * 3),
            3));
    const dome = new THREE.Mesh(domeShape, new THREE.MeshBasicMaterial({
        vertexColors: true, side: THREE.BackSide, depthWrite: false
    }));
    // Before everything else, which is all in front of it
    dome.renderOrder = -2;
    dome.frustumCulled = false;
    above.add(dome);

    // A puff is lit from above by its own colours, not the scene's light, which has the grass's green from below. Its
    // colours are shares of the way from a cloud's underside to its top
    const puff = new THREE.IcosahedronGeometry(1, 1);
    const shares = new THREE.BufferAttribute(new Float32Array(puff.attributes.position.count * 3), 3);
    puff.setAttribute("color", shares);
    const clouds = new THREE.InstancedMesh(puff, new THREE.MeshBasicMaterial({ vertexColors: true }), CLOUDS * PUFFS);
    clouds.frustumCulled = false;
    above.add(clouds);

    const streaks = new THREE.LineSegments(new THREE.BufferGeometry().setAttribute("position",
            new THREE.BufferAttribute(new Float32Array(STREAKS * 6), 3)),
            new THREE.LineBasicMaterial({ color: 0xdfe6ec, transparent: true, opacity: .32, depthWrite: false }));
    streaks.frustumCulled = false;
    scene.add(streaks);
    const drops = [];
    const random = seeded(11);
    for (let i = 0; i < STREAKS; i++) {
        drops.push([random() * RAIN_BOX[0], random() * RAIN_BOX[1], random() * RAIN_BOX[2], .85 + .3 * random()]);
    }

    // Everything beyond the middle, darker the further off it is. It's laid over the grass as shadows are
    let pool = null;
    const shadows = new THREE.InstancedMesh(new THREE.CircleGeometry(.5, 12), new THREE.MeshBasicMaterial({
        color: 0x000000, transparent: true, depthWrite: false
    }), MOST_FIGURES * PYLONS.length);
    shadows.frustumCulled = false;
    scene.add(shadows);

    let raining = false;
    let lamps = 0;
    let glare = 0;
    const colour = new THREE.Color();
    const other = new THREE.Color();
    const at = new THREE.Object3D();

    // A colour of the sky as the hour has it
    function atHour(day, light, dusk) {
        colour.set(day);
        return light.dusk ? colour.lerp(other.set(dusk), light.dusk) : colour;
    }

    function paintDome(weather, light) {
        const horizon = atHour(weather.horizon, light, light.duskHorizon).clone();
        const zenith = atHour(weather.zenith, light, light.duskZenith).clone();
        const middle = atHour(weather.sky, light, light.duskZenith).clone().lerp(horizon, light.dusk * .5);
        const places = domeShape.attributes.position;
        const colours = domeShape.attributes.color;
        for (let i = 0; i < places.count; i++) {
            const high = clamp(places.getY(i) / DOME_RADIUS);
            // Most of the change is in the lowest part of the sky, which is most of what a camera sees
            if (high < .3) {
                colour.copy(horizon).lerp(middle, smooth(0, .3, high));
            } else {
                colour.copy(middle).lerp(zenith, smooth(.3, .9, high));
            }
            colours.setXYZ(i, colour.r, colour.g, colour.b);
        }
        colours.needsUpdate = true;
    }

    function placeClouds(weather, light, seed) {
        const top = atHour(weather.cloud[0], light, light.duskHorizon).clone();
        const under = atHour(weather.cloud[1], light, light.duskZenith).clone();
        const places = puff.attributes.position;
        for (let i = 0; i < places.count; i++) {
            colour.copy(under).lerp(top, smooth(-.5, .6, places.getY(i)));
            shares.setXYZ(i, colour.r, colour.g, colour.b);
        }
        shares.needsUpdate = true;

        const vary = seeded(seed);
        const many = Math.round(CLOUDS * weather.cover);
        // A sky that is all cloud has wide, flat ones that run together
        const wide = weather.cover === 1 ? 2 : 1;
        for (let i = 0; i < many; i++) {
            const angle = (i + vary() * .8) / many * Math.PI * 2;
            const high = lerp(55, 220, vary());
            const far = lerp(400, 480, vary());
            const size = lerp(13, 26, vary()) * wide;
            for (let j = 0; j < PUFFS; j++) {
                const along = (j / (PUFFS - 1) - .5) * 2;
                // Fatter in the middle, on a flat base
                const fat = size * (1 - .6 * along * along) * lerp(.75, 1.1, vary());
                const across = along * size * 1.9;
                at.position.set(far * Math.sin(angle) + across * Math.cos(angle), high + fat * .3,
                        far * Math.cos(angle) - across * Math.sin(angle));
                at.rotation.set(0, angle, 0);
                at.scale.set(fat * 1.25, fat * .6, fat);
                at.updateMatrix();
                clouds.setMatrixAt(i * PUFFS + j, at.matrix);
            }
        }
        clouds.count = many * PUFFS;
        clouds.instanceMatrix.needsUpdate = true;
    }

    // The middle under the lights is as bright as it was, and the grass goes darker towards the rope and beyond it
    function lightPool(ground, strength) {
        if (pool) {
            scene.remove(pool);
            pool.geometry.dispose();
            pool.material.dispose();
            pool = null;
        }
        if (!strength) {
            return;
        }
        const rope = ground.boundaryM;
        const shape = new THREE.RingGeometry(rope * .35, rope + 6, 64, 10);
        const places = shape.attributes.position;
        const colours = new Float32Array(places.count * 4);
        for (let i = 0; i < places.count; i++) {
            const r = Math.hypot(places.getX(i), places.getY(i));
            colours[i * 4 + 3] = .42 * strength * smooth(rope * .35, rope + 6, r);
        }
        shape.setAttribute("color", new THREE.BufferAttribute(colours, 4));
        pool = new THREE.Mesh(shape, new THREE.MeshBasicMaterial({
            vertexColors: true, transparent: true, depthWrite: false
        }));
        pool.rotation.x = -Math.PI / 2;
        pool.position.y = .012;
        scene.add(pool);
    }

    // Each figure's shadows, one away from each pylon, as long as the lamps' height makes them
    function throwShadows(figures) {
        let made = 0;
        if (lamps) {
            figures.slice(0, MOST_FIGURES).forEach(function (figure) {
                if (!figure.root.visible) {
                    return;
                }
                const x = figure.root.position.x;
                const z = figure.root.position.z;
                PYLONS.forEach(function (bearing) {
                    const angle = bearing * Math.PI / 180;
                    const dx = x - lamps * Math.sin(angle);
                    const dz = z - lamps * Math.cos(angle);
                    const far = Math.hypot(dx, dz);
                    const long = FIGURE_HIGH * far / (LAMPS_HIGH - FIGURE_HIGH);
                    // It starts at the feet, and the disc is a metre across before it's stretched
                    at.position.set(x + dx / far * long / 2, .022, z + dz / far * long / 2);
                    at.rotation.set(-Math.PI / 2, 0, Math.atan2(dx, dz));
                    at.scale.set(.5, long, 1);
                    at.updateMatrix();
                    shadows.setMatrixAt(made++, at.matrix);
                });
            });
        }
        shadows.count = made;
        shadows.visible = made > 0;
        shadows.instanceMatrix.needsUpdate = true;
        shadows.material.opacity = .13 * glare;
    }

    function pour(t, camera) {
        const places = streaks.geometry.attributes.position;
        const fallen = t / 1000 * RAIN_FALLS;
        drops.forEach(function (drop, i) {
            // The drops keep their places on the field as the camera moves among them
            const x = camera.position.x + wrap(drop[0] - camera.position.x, RAIN_BOX[0]) - RAIN_BOX[0] / 2;
            const z = camera.position.z + wrap(drop[2] - camera.position.z, RAIN_BOX[2]) - RAIN_BOX[2] / 2;
            const y = camera.position.y + wrap(drop[1] - fallen * drop[3] - camera.position.y, RAIN_BOX[1])
                    - RAIN_BOX[1] / 2;
            // The top of the streak leans a little
            places.setXYZ(i * 2, x, y, z);
            places.setXYZ(i * 2 + 1, x + .03, y + .4, z);
        });
        places.needsUpdate = true;
    }

    return {
        dress: function (ground, seed) {
            const weather = SKIES[ground.sky] || SKIES.CLOUDY;
            const light = LIGHTS[ground.light] || LIGHTS.DAY;
            paintDome(weather, light);
            placeClouds(weather, light, seed);
            raining = ground.sky === "RAIN";
            glare = ground.floodlights === "ON" ? Math.min(1, light.floods) : 0;
            lamps = glare ? ground.pylonsAt : 0;
            lightPool(ground, light === LIGHTS.NIGHT ? glare : 0);
        },
        show: function (t, camera, figures, hidden) {
            above.visible = !hidden;
            // Its horizon is always the camera's
            above.position.set(camera.position.x, 0, camera.position.z);
            streaks.visible = raining && !hidden;
            if (streaks.visible) {
                pour(t, camera);
            }
            if (pool) {
                pool.visible = !hidden;
            }
            throwShadows(hidden ? [] : figures);
        }
    };
}
