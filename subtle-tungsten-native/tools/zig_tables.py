#!/usr/bin/env python3
"""Writes src/zig_tables.rs: the tables of McFarland's modified ziggurat, for the exponential and the normal.

The method is that of create_layers.py in Christopher D McFarland's fast_prng (https://github.com/cd-mcfarland/fast_prng,
MIT licence, see ../LICENSE-fast_prng), worked here in decimal arithmetic to 80 digits rather than in long doubles, so
that each value is the nearest double or integer to the exact one, but for the few in JAVAS_ROUNDING. Nothing is read but
the mathematics: run it again with no arguments and it writes the same file.

    python3 tools/zig_tables.py
"""
import math
from decimal import Decimal as D, getcontext, ROUND_CEILING, ROUND_FLOOR
from pathlib import Path

getcontext().prec = 80
LAYERS = 256
MAX_INT = D(2**63 - 1)
MAX_UINT = D(2**64 - 1)
TOLERANCE = D(10) ** -70
PI = D("3.14159265358979323846264338327950288419716939937510582097494459230781640628620899862803482534211706798")

# Java's tables were worked out less exactly than these, and four of their doubles are the next one down (-1) or up (1)
# from the nearest. Only a normal's far tail comes to them, about one draw in twenty million, but it then draws a number
# that is out in its last place. Its thresholds differ too, by so little (one part in 10^13) that no draw will tell.
JAVAS_ROUNDING = {"EXP_X": {184: -1, 250: -1, 251: -1}, "EXP_Y": {239: 1}}


def erf(x):
    """The error function, by its Maclaurin series, which is good for the small arguments it gets here."""
    term = x
    total = x
    n = 0
    while abs(term) > D(10) ** -78:
        n += 1
        term = -term * x * x / n
        total += term / (2 * n + 1)
    return 2 * total / PI.sqrt()


def root(g, low, high):
    """Where g crosses zero between low and high, by bisection."""
    sign_low = g(low) > 0
    while high - low > TOLERANCE:
        middle = (low + high) / 2
        if (g(middle) > 0) == sign_low:
            low = middle
        else:
            high = middle
    return (low + high) / 2


def layer_lengths(f, volume, upper):
    """Each layer's length: the long, flat box of the given volume that fits on top of the one before."""
    lengths = []
    last_y = D(0)
    lower = D(1)
    while lower > volume:
        g = lambda x: x * (f(x) - last_y) - volume
        if g(lower) > 0:
            x = root(g, lower, upper)
            lengths.append(x)
            last_y = f(x)
            lower = x * D("0.9")
            upper = x
        else:
            # Lowered a little at a time, so as not to find the tall, thin box instead
            lower *= D("0.9")
    return lengths + [D(0)]


def realign(pmf):
    """The alias table of a probability mass function (Walker's method, in the order fast_prng builds it, since the
    order decides which of the many valid tables comes out)."""
    size = len(pmf)
    mean = sum(pmf) / size
    x = [p / mean for p in pmf] + [D(2)]
    alias = list(range(size))
    b = list(range(size + 1))
    i, j = 0, size
    while True:
        while x[b[i]] < 1:
            i += 1
        while x[b[j]] >= 1:
            j -= 1
        if i >= j:
            break
        b[i], b[j] = b[j], b[i]
    i = j
    j += 1
    while i >= 0:
        while x[b[j]] <= 1:
            j += 1
        if j > size - 1:
            break
        x[b[j]] -= 1 - x[b[i]]
        alias[b[i]] = b[j]
        if x[b[j]] < 1:
            b[i], b[j] = b[j], b[i]
            j += 1
        else:
            i -= 1
    return x[:-1], alias


def thresholds(pmf):
    return [2**63 - 1 if p >= 1 else int((p * MAX_UINT - MAX_INT).to_integral_value(ROUND_FLOOR)) for p in pmf]


def overhangs(xs, ys, area):
    """The share of the distribution left over each layer, and in the tail, padded out to the alias table's size."""
    volumes = [area(None, xs[0])]
    for i in range(1, len(xs)):
        volumes.append(area(xs[i - 1], xs[i]) - ys[i - 1] * (xs[i - 1] - xs[i]))
    return volumes + [D(0)] * (LAYERS - len(volumes))


def exponential():
    f = lambda x: (-x).exp()
    xs = layer_lengths(f, 1 / D(LAYERS), D(10))
    ys = [f(x) for x in xs]
    pmf, alias = realign(overhangs(xs, ys, lambda above, below: f(below) - (f(above) if above is not None else 0)))
    # How far the curve dips below each overhang's diagonal, as a share of the layer's height
    deflection = D(0)
    for i in range(1, len(xs)):
        dy = ys[i] - ys[i - 1]
        m = dy / (xs[i - 1] - xs[i])
        deflection = max(deflection, (ys[i] - m * (1 - xs[i] - m.ln())) / dy)
    margin = int((deflection * MAX_INT).to_integral_value(ROUND_FLOOR))
    return xs, ys, pmf, alias, margin


def normal():
    half = D("0.5")
    f = lambda x: (-half * x * x).exp()
    alpha = (half * PI).sqrt()
    cdf = lambda x: alpha * erf(half.sqrt() * x)
    xs = layer_lengths(f, (2 * PI).sqrt() / (2 * LAYERS), D(4))
    ys = [f(x) for x in xs]
    pmf, alias = realign(overhangs(xs, ys, lambda above, below: (alpha if above is None else cdf(above)) - cdf(below)))
    inflection = sum(1 for x in xs if x > 1)
    assert xs[inflection] < 1
    deflections = [0]
    for i in range(1, len(xs)):
        dy = ys[i] - ys[i - 1]
        m = dy / (xs[i - 1] - xs[i])
        # Where the curve is as steep as the diagonal, which is where the two are furthest apart. In the layer
        # with the inflection it's the one on the concave side that's wanted.
        furthest = root(lambda x: x * f(x) - m, xs[i], D(1) if i == inflection else xs[i - 1])
        on_diagonal = ys[i] - m * (furthest - xs[i])
        deflections.append(int((abs(on_diagonal - f(furthest)) / dy * MAX_INT).to_integral_value(ROUND_CEILING)))
    return xs, ys, pmf, alias, inflection, max(deflections[inflection:]), max(deflections[:inflection])


def floats(name, values):
    scaled = [float(v / MAX_INT) for v in values]
    for place, step in JAVAS_ROUNDING.get(name, {}).items():
        scaled[place] = math.nextafter(scaled[place], math.inf * step)
    rows = [", ".join(f"{v!r}" for v in scaled[i:i + 4]) for i in range(0, len(scaled), 4)]
    return f"pub static {name}: [f64; {len(scaled)}] = [\n    " + ",\n    ".join(rows) + ",\n];\n"


def integers(name, kind, values, per_row):
    rows = [", ".join(str(v) for v in values[i:i + per_row]) for i in range(0, len(values), per_row)]
    return f"pub static {name}: [{kind}; {len(values)}] = [\n    " + ",\n    ".join(rows) + ",\n];\n"


def main():
    ex, ey, epmf, ealias, emargin = exponential()
    nx, ny, npmf, nalias, inflection, concave, convex = normal()
    out = [
        "//! The tables of McFarland's modified ziggurat for the exponential and the normal, which Java's",
        "//! `nextGaussian` draws with too, so form here is drawn as the Java engine draws it.",
        "//!",
        "//! Written by `tools/zig_tables.py`, which works them out from the mathematics by the method of",
        "//! Christopher D McFarland's fast_prng (MIT, see `LICENSE-fast_prng`). Don't edit them by hand.",
        "#![allow(clippy::excessive_precision, clippy::unreadable_literal)]",
        "",
        f"pub const EXP_LAYERS: i64 = {len(ex) - 1};",
        f"pub const EXP_X0: f64 = {float(ex[0])!r};",
        f"pub const EXP_CONVEX_MARGIN: i64 = {emargin};",
        f"pub const NORMAL_LAYERS: i64 = {len(nx) - 1};",
        f"pub const NORMAL_X0: f64 = {float(nx[0])!r};",
        f"pub const NORMAL_INFLECTION: usize = {inflection};",
        f"pub const NORMAL_CONVEX_MARGIN: i64 = {convex};",
        f"pub const NORMAL_CONCAVE_MARGIN: i64 = {concave};",
        "",
        floats("EXP_X", ex),
        floats("EXP_Y", ey),
        integers("EXP_ALIAS_THRESHOLD", "i64", thresholds(epmf), 4),
        integers("EXP_ALIAS_MAP", "u8", ealias, 16),
        floats("NORMAL_X", nx),
        floats("NORMAL_Y", ny),
        integers("NORMAL_ALIAS_THRESHOLD", "i64", thresholds(npmf), 4),
        integers("NORMAL_ALIAS_MAP", "u8", nalias, 16),
    ]
    Path(__file__).resolve().parent.parent.joinpath("src", "zig_tables.rs").write_text("\n".join(out))


if __name__ == "__main__":
    main()
