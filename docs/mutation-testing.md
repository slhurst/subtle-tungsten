# Mutation testing

The coverage gates say which lines the tests run, not whether a test would notice one being wrong. PIT changes the
compiled code a little at a time (a `<` to `<=`, a `+` to `-`, a call removed) and runs the tests that cover it: a
mutation they still pass has *survived*. It covers the rule packages, where the answers are exact:
`model.scorekeeping`, `career.competition` and `career.finance`.

It's run on demand, and is no part of `verify` or CI:

```
./mvnw -Pmutation process-test-classes
```

This takes a couple of minutes. Each module's report is in its `target/pit-reports/index.html` (and `mutations.xml`).
Nothing fails on a low score.

## What runs

The `mutation` profile in the root `pom.xml` configures the plugin, and each module names its own classes and tests
(`mutation.classes`, `mutation.tests`):

- `subtle-tungsten-api`: `model.scorekeeping`, against the `model` tests.
- `career-core`: `career.competition` and `career.finance`, against those two packages' tests in `career-core`. Most of
  their tests play cricket's career and so are in `subtle-tungsten-main`, which PIT doesn't run against another
  module's classes, so these two packages are mutated against fewer tests than before phase 7.

Either can be narrowed on the command line, e.g.
`-Dmutation.classes=org.merrihurst.career.finance.StaffBudget`.

Only a package's own unit tests count. PIT works a module at a time, so the main module's tests of `Innings` don't
count towards `model.scorekeeping`, and the tests of `career`, which play finance and competition through
whole seasons, are left out too. So a survivor may well be caught elsewhere: it says that no test *of the rule
itself* would notice. `@Slow` tests are left out.

## First results

16 December 2026, PIT 1.31.0. A mutation counts as killed if it failed a test or timed out. *Strength* leaves out
the mutations no test reaches.

| Package | Mutations | Killed | Survived | Not reached | Score | Strength |
|---|---|---|---|---|---|---|
| `model.scorekeeping` | 283 | 251 | 20 | 12 | 89% | 93% |
| `career.competition` | 387 | 340 | 27 | 20 | 88% | 93% |
| `career.finance` | 716 | 596 | 112 | 8 | 83% | 84% |
| All | 1386 | 1187 | 159 | 40 | 86% | 88% |

Line coverage of the same classes was 97%, so most of what survives is run but not checked. The places most worth a
test:

- `FinanceEngine` (54 of 78 killed): the sum in `upkeep`, the demand that hospitality sales go by, and the weekly
  central money, grounds grant and parachute payment, each of which can be removed without a test failing.
- `ComputerClubPolicy` (81 of 100) and `SponsorshipMarket` (38 of 54): thresholds and the factors in an offer's fee
  can change unnoticed, as the tests check the direction of a choice more than its size.
- `ClubFinances` (16 of 25): the numbering of loans that arrive without an id.
- `Rivalries` (72 of 98): `all` can lose its sort, and 17 mutations are in code these tests don't reach.
- `Innings` (163 of 182): `hasBowledOutAllowance` can always answer yes, and `resting` can be altered, without a
  test in the `api` module noticing.

Some survivors can't be killed, or aren't worth it: several of `SponsorProfile`'s are in `mix`, a hash whose exact
values don't matter, and many changed boundaries differ only at a value that gives the same answer either way.
