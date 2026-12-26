//! Normal variates by McFarland's modified ziggurat, which is how Java draws `nextGaussian`, so that form here is
//! drawn as the Java engine draws it.
//!
//! This follows `normal.h` and `exponential.h` of Christopher D McFarland's fast_prng
//! (https://github.com/cd-mcfarland/fast_prng, MIT, see `LICENSE-fast_prng`), with tables worked out by
//! `tools/zig_tables.py`. Where a generator's bits go and how the sums are rounded is arranged to give the values
//! Java gives for the same generator, which the tests check against numbers a JVM drew.

use crate::java_random::JavaRandom;
use crate::zig_tables::*;

const TWO_63: f64 = 9_223_372_036_854_775_808.0;
const MAX_INT64: i64 = i64::MAX;

/// A uniform integer of 63 bits, the top ones of the generator's 64.
#[inline]
fn random_int63<R: JavaRandom + ?Sized>(random: &mut R) -> i64 {
    ((random.next_long() as u64) >> 1) as i64
}

/// The tables of one distribution.
struct Layers {
    x: &'static [f64],
    y: &'static [f64],
    alias_threshold: &'static [i64; 256],
    alias_map: &'static [u8; 256],
}

static NORMAL: Layers =
    Layers { x: &NORMAL_X, y: &NORMAL_Y, alias_threshold: &NORMAL_ALIAS_THRESHOLD, alias_map: &NORMAL_ALIAS_MAP };
static EXPONENTIAL: Layers =
    Layers { x: &EXP_X, y: &EXP_Y, alias_threshold: &EXP_ALIAS_THRESHOLD, alias_map: &EXP_ALIAS_MAP };

impl Layers {
    /// Which overhang (or the tail, 0) a variate that missed the layers falls in, by alias sampling: the low
    /// byte picks a column, and the whole number whether to take its alias instead.
    #[inline]
    fn sample_overhang<R: JavaRandom + ?Sized>(&self, random: &mut R) -> usize {
        let u = random.next_long();
        let j = (u & 0xff) as usize;
        if u >= self.alias_threshold[j] {
            self.alias_map[j] as usize
        } else {
            j
        }
    }

    /// A point `u` of the way across overhang `j`, from its inner edge.
    #[inline]
    fn sample_x(&self, j: usize, u: i64) -> f64 {
        self.x[j] * TWO_63 + (self.x[j - 1] - self.x[j]) * u as f64
    }

    /// A point `u` of the way down overhang `j`, from its top.
    #[inline]
    fn sample_y(&self, j: usize, u: i64) -> f64 {
        self.y[j] * TWO_63 + (self.y[j - 1] - self.y[j]) * u as f64
    }

    /// A point of the unit triangle under an overhang's diagonal: the smaller of two uniforms across, the larger
    /// down, and how far apart they are. `across` is the first uniform, already drawn.
    #[inline]
    fn sample_triangle<R: JavaRandom + ?Sized>(random: &mut R, across: i64) -> (i64, i64, i64) {
        let down = random_int63(random);
        let distance = down.wrapping_sub(across);
        if distance < 0 {
            (across + distance, across, -distance)
        } else {
            (across, down, distance)
        }
    }
}

/// A standard normal variate.
pub fn normal<R: JavaRandom + ?Sized>(random: &mut R) -> f64 {
    let first = random.next_long();
    // Multiplying by a double squashes the low byte, so it can pick the layer, and the sign comes with the number
    let i = first & 0xff;
    if i < NORMAL_LAYERS {
        return NORMAL_X[i as usize] * first as f64;
    }
    let sign = if first < 0 { -1.0 } else { 1.0 };
    let mut u1 = first & MAX_INT64;
    let j = NORMAL.sample_overhang(random);

    // Four kinds of overhang: the tail, the concave ones above the inflection, the convex ones below it, and the
    // one it lies in.
    let x = if j > NORMAL_INFLECTION {
        // The curve is above the diagonal, so a point under the diagonal is under the curve
        loop {
            let x = NORMAL.sample_x(j, u1);
            let u2 = random_int63(random);
            let distance = u2.wrapping_sub(u1);
            if distance >= 0 {
                break x;
            }
            // Further above the diagonal than the curve ever gets needs no look at the curve
            if distance > -NORMAL_CONCAVE_MARGIN && NORMAL.sample_y(j, u2) <= (-0.5 * x * x).exp() {
                break x;
            }
            u1 = random_int63(random);
        }
    } else if j == 0 {
        // The tail, by Marsaglia's method with exponentials
        loop {
            let x = (1.0 / NORMAL_X0) * exponential_capped(random, TWO_63 * EXP_X0);
            let limit = 0.5 * x * x;
            if exponential_capped(random, limit) >= limit {
                break x + NORMAL_X0;
            }
        }
    } else if j < NORMAL_INFLECTION {
        // The curve is below the diagonal, so only points under the diagonal are tried
        loop {
            let (across, down, distance) = Layers::sample_triangle(random, u1);
            let x = NORMAL.sample_x(j, across);
            // Further below the diagonal than the curve ever dips needs no look at the curve
            if distance >= NORMAL_CONVEX_MARGIN || NORMAL.sample_y(j, down) <= (-0.5 * x * x).exp() {
                break x;
            }
            u1 = random_int63(random);
        }
    } else {
        // The curve crosses the diagonal, so the whole rectangle is tried. Java fuses these multiplications and
        // additions, and so must this.
        let (xs, ys) = (NORMAL.x, NORMAL.y);
        loop {
            let x = (xs[j - 1] - xs[j]).mul_add(u1 as f64, xs[j] * TWO_63);
            let u2 = random_int63(random);
            let distance = u2.wrapping_sub(u1);
            if distance >= NORMAL_CONVEX_MARGIN {
                break x;
            }
            if distance > -NORMAL_CONCAVE_MARGIN
                && (ys[j - 1] - ys[j]).mul_add(u2 as f64, ys[j] * TWO_63) <= (-0.5 * x * x).exp()
            {
                break x;
            }
            u1 = random_int63(random);
        }
    };
    sign * x
}

/// An exponential variate of mean 1, which is `cap` if it would have been much more: Java stops looking beyond
/// the cap, as the normal's tail only asks whether the variate reaches it.
fn exponential_capped<R: JavaRandom + ?Sized>(random: &mut R, cap: f64) -> f64 {
    let mut first = random.next_long();
    let i = first & 0xff;
    if i < EXP_LAYERS {
        return EXP_X[i as usize] * ((first as u64) >> 1) as f64;
    }
    if cap <= 0.0 {
        return 0.0;
    }
    // The exponential has no memory, so its tail is the whole distribution again, moved along by where the tail
    // starts. This counts the moves rather than recursing.
    let most_tails = if cap >= TWO_63 * EXP_X0 { MAX_INT64 } else { (cap / EXP_X0) as i64 };
    let mut tails: i64 = 0;
    loop {
        let j = EXPONENTIAL.sample_overhang(random);
        if j > 0 {
            let mut u1 = ((first as u64) >> 1) as i64;
            let x = loop {
                let (across, down, distance) = Layers::sample_triangle(random, u1);
                let x = EXPONENTIAL.sample_x(j, across);
                if distance >= EXP_CONVEX_MARGIN || EXPONENTIAL.sample_y(j, down) <= (-x).exp() {
                    break x;
                }
                u1 = random_int63(random);
            };
            return (tails as f64).mul_add(EXP_X0, x);
        }
        if tails == most_tails {
            return cap;
        }
        tails += 1;
        first = random.next_long();
        let i = first & 0xff;
        if i < EXP_LAYERS {
            return (tails as f64).mul_add(EXP_X0, EXP_X[i as usize] * ((first as u64) >> 1) as f64);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Five million draws needn't come to these, which are a last place away from the nearest double to the exact value
    /// (`tools/zig_tables.py`), and a table worked out again without that would draw a rare number wrongly.
    #[test]
    fn the_tables_are_rounded_as_javas_are() {
        assert_eq!(EXP_X[184].to_bits(), 0x3c0060f528554a1f);
        assert_eq!(EXP_X[250].to_bits(), 0x3bd4610cca40634b);
        assert_eq!(EXP_X[251].to_bits(), 0x3bcf5c68d05f2d95);
        assert_eq!(EXP_Y[239].to_bits(), 0x3bf5e4cd570186a8);
    }
}
