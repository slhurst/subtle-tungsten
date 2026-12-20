//! Java's random number generators, bit for bit, so that a seed plays the innings here that it plays in the Java
//! engine. `L32X64MixRandom` is what `RandomGeneratorFactory.getDefault()` creates, which the ball calculator draws
//! from, and `SplittableRandom` draws the form and is split for the fielding and the umpiring.
//!
//! The bounded integers, doubles and Gaussians are the defaults of `java.util.random.RandomGenerator`, as neither
//! generator overrides them. The Gaussians' algorithm is in `ziggurat`.

/// The draws every Java generator derives from its 32 and 64 bit outputs.
pub trait JavaRandom {
    fn next_int(&mut self) -> i32;

    fn next_long(&mut self) -> i64;

    /// `RandomGenerator.nextDouble()`: the top 53 bits of a long.
    #[inline]
    fn next_double(&mut self) -> f64 {
        ((self.next_long() as u64) >> 11) as f64 * (1.0 / (1u64 << 53) as f64)
    }

    /// `RandomGenerator.nextBoolean()`.
    #[inline]
    fn next_boolean(&mut self) -> bool {
        self.next_int() < 0
    }

    /// `RandomSupport.boundedNextInt(rng, bound)`, which rejects the candidates that would be over-represented.
    #[inline]
    fn next_below(&mut self, bound: i32) -> i32 {
        debug_assert!(bound > 0);
        let m = bound - 1;
        let mut r = self.next_int();
        if bound & m == 0 {
            r &= m;
        } else {
            let mut u = ((r as u32) >> 1) as i32;
            loop {
                r = u % bound;
                if u.wrapping_add(m).wrapping_sub(r) >= 0 {
                    break;
                }
                u = ((self.next_int() as u32) >> 1) as i32;
            }
        }
        r
    }

    /// `nextGaussian`.
    fn next_gaussian(&mut self) -> f64 {
        crate::ziggurat::normal(self)
    }
}

/// `java.util.SplittableRandom`.
#[derive(Clone, Debug)]
pub struct SplittableRandom {
    seed: u64,
    gamma: u64,
}

const GOLDEN_GAMMA: u64 = 0x9e37_79b9_7f4a_7c15;

impl SplittableRandom {
    pub fn new(seed: i64) -> Self {
        SplittableRandom { seed: seed as u64, gamma: GOLDEN_GAMMA }
    }

    #[inline]
    fn next_seed(&mut self) -> u64 {
        self.seed = self.seed.wrapping_add(self.gamma);
        self.seed
    }

    /// `SplittableRandom.split()`.
    pub fn split(&mut self) -> SplittableRandom {
        let seed = mix64(self.next_seed());
        let gamma = mix_gamma(self.next_seed());
        SplittableRandom { seed, gamma }
    }
}

#[inline]
fn mix64(mut z: u64) -> u64 {
    z = (z ^ (z >> 30)).wrapping_mul(0xbf58_476d_1ce4_e5b9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94d0_49bb_1331_11eb);
    z ^ (z >> 31)
}

#[inline]
fn mix32(mut z: u64) -> i32 {
    z = (z ^ (z >> 33)).wrapping_mul(0x62a9_d9ed_7997_05f5);
    ((z ^ (z >> 28)).wrapping_mul(0xcb24_d0a5_c88c_35b3) >> 32) as i32
}

fn mix_gamma(mut z: u64) -> u64 {
    z = (z ^ (z >> 33)).wrapping_mul(0xff51_afd7_ed55_8ccd);
    z = (z ^ (z >> 33)).wrapping_mul(0xc4ce_b9fe_1a85_ec53);
    z = (z ^ (z >> 33)) | 1;
    if (z ^ (z >> 1)).count_ones() < 24 {
        z ^ 0xaaaa_aaaa_aaaa_aaaa
    } else {
        z
    }
}

impl JavaRandom for SplittableRandom {
    #[inline]
    fn next_int(&mut self) -> i32 {
        mix32(self.next_seed())
    }

    #[inline]
    fn next_long(&mut self) -> i64 {
        mix64(self.next_seed()) as i64
    }
}

/// `jdk.internal.random.L32X64MixRandom`, Java's default generator.
#[derive(Clone, Debug)]
pub struct L32X64MixRandom {
    a: u32,
    s: u32,
    x0: u32,
    x1: u32,
}

const SILVER_RATIO_64: u64 = 0x6A09_E667_F3BC_C909;
const GOLDEN_RATIO_32: u32 = 0x9e37_79b9;
const LCG_MULTIPLIER: u32 = 0xadb4_a92d;

#[inline]
fn mix_murmur32(mut z: u32) -> u32 {
    z = (z ^ (z >> 16)).wrapping_mul(0x85eb_ca6b);
    z = (z ^ (z >> 13)).wrapping_mul(0xc2b2_ae35);
    z ^ (z >> 16)
}

#[inline]
fn mix_lea32(mut z: u32) -> u32 {
    z = (z ^ (z >> 16)).wrapping_mul(0xd36d_884b);
    z = (z ^ (z >> 16)).wrapping_mul(0xd36d_884b);
    z ^ (z >> 16)
}

impl L32X64MixRandom {
    /// `new L32X64MixRandom(long seed)`, as `RandomGeneratorFactory.getDefault().create(seed)` makes one.
    pub fn new(seed: i64) -> Self {
        let seed = seed as u64 ^ SILVER_RATIO_64;
        let low = seed as u32;
        let a = mix_murmur32((seed >> 32) as u32) | 1;
        let s = 1u32;
        let mut x0 = mix_lea32(low);
        let mut x1 = mix_lea32(low.wrapping_add(GOLDEN_RATIO_32));
        if x0 | x1 == 0 {
            let v = s.wrapping_add(GOLDEN_RATIO_32);
            x0 = mix_murmur32(v);
            x1 = mix_murmur32(v.wrapping_add(GOLDEN_RATIO_32));
        }
        L32X64MixRandom { a, s, x0, x1 }
    }
}

impl JavaRandom for L32X64MixRandom {
    #[inline]
    fn next_int(&mut self) -> i32 {
        let result = mix_lea32(self.s.wrapping_add(self.x0));
        self.s = LCG_MULTIPLIER.wrapping_mul(self.s).wrapping_add(self.a);
        let mut q0 = self.x0;
        let mut q1 = self.x1;
        q1 ^= q0;
        q0 = q0.rotate_left(26);
        q0 = q0 ^ q1 ^ (q1 << 9);
        q1 = q1.rotate_left(13);
        self.x0 = q0;
        self.x1 = q1;
        result as i32
    }

    #[inline]
    fn next_long(&mut self) -> i64 {
        // The second int is sign-extended before the two are joined, as Java's cast does
        let high = (self.next_int() as i64) << 32;
        high ^ self.next_int() as i64
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// What OpenJDK 25 draws from `RandomGeneratorFactory.getDefault().create(seed)`: an int, a long, the bits of a
    /// double, three bounded ints, then a hash of 100,000 more bounded ints.
    #[test]
    fn default_generator_draws_as_javas() {
        let expected: [(i64, i32, i64, u64, [i32; 3], i64); 3] = [
            (1, -588267974, -5023532089432552704, 4599009155457099472, [61, 1, 23], -582258931409223049),
            (-7, -1713207023, 947661452423450923, 4600553031888237560, [29, 1, 57], 2142001175754653249),
            (
                123456789012345,
                -1849991343,
                -2656864128289794247,
                4590310250788972448,
                [38, 0, 27],
                8503105123262633186,
            ),
        ];
        for (seed, int, long, double, bounded, hash) in expected {
            let mut random = L32X64MixRandom::new(seed);
            assert_eq!(random.next_int(), int);
            assert_eq!(random.next_long(), long);
            assert_eq!(random.next_double().to_bits(), double);
            assert_eq!([random.next_below(100), random.next_below(3), random.next_below(64)], bounded);
            let mut sum = 0i64;
            for _ in 0..100_000 {
                sum = sum.wrapping_mul(31).wrapping_add(random.next_below(101) as i64);
            }
            assert_eq!(sum, hash);
        }
    }

    /// What OpenJDK 25 draws from `new SplittableRandom(seed)`: an int, a long, a double, a bounded int and a
    /// boolean; a long from each of two splits and one from itself; then a hash of five million Gaussians, which
    /// reach every branch of the ziggurat, and the long that follows them.
    #[test]
    fn splittable_random_draws_as_javas() {
        #[allow(clippy::type_complexity)]
        let expected: [(i64, i32, i64, u64, i32, bool, [i64; 3], i64, i64); 3] = [
            (
                1,
                246745853,
                -4689498862643123097,
                4606921234823734858,
                12,
                false,
                [-3731994702163568696, -2830463018462245860, -3800091893662914666],
                6513019882180297613,
                2293187389363268465,
            ),
            (
                42,
                -491277234,
                2949826092126892291,
                4598690451703514086,
                42,
                true,
                [3683887314927460773, 9077102315639462169, -7037763681458882642],
                -8240506902944227354,
                -1315233433210696795,
            ),
            (
                -99,
                -335910919,
                5936861104811689640,
                4600253228907958574,
                10,
                true,
                [-6349859111770890082, -7466507543984341250, -6493722764925939788],
                -8350526944709220534,
                -7419756271669307344,
            ),
        ];
        for (seed, int, long, double, bounded, boolean, splits, gaussians, after) in expected {
            let mut random = SplittableRandom::new(seed);
            assert_eq!(random.next_int(), int);
            assert_eq!(random.next_long(), long);
            assert_eq!(random.next_double().to_bits(), double);
            assert_eq!(random.next_below(101), bounded);
            assert_eq!(random.next_boolean(), boolean);
            let mut first = random.split();
            let mut second = random.split();
            assert_eq!([first.next_long(), second.next_long(), random.next_long()], splits);
            let mut sum = 0i64;
            for _ in 0..5_000_000 {
                sum = sum.wrapping_mul(31).wrapping_add(random.next_gaussian().to_bits() as i64);
            }
            assert_eq!(sum, gaussians);
            assert_eq!(random.next_long(), after);
        }
    }
}
