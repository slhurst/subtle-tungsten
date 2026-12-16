# The weekly balance report

The determinism tests show that the engine plays as it did, not that it plays well, and the calibration tests hold only
loose bounds. `.github/workflows/balance-report.yml` sets the engine against its real targets each Monday, so that a
change which passes the tests but shifts totals is seen.

## What it plays

`simulate.BalanceReportRunner` writes a `BalanceReport`, in Markdown:

- **`cricket`**: for men and women, each `MatchType`, 1,000 innings with odds alone, 1,000 with every ball landed
  (`CalibrationReport.measures`), and 1,000 whole matches (`MatchCalibration.measures`). A few minutes.
- **`economy [seasons [careers]]`**: `EconomyReport.checks`, by default over 20 seasons of 4 careers
  (`league.md`, "The economy report"). About an hour of CPU time.

Both are seeded, so a figure moves only when the code does. The tolerances are the reports' own target ranges: change a
target there, not in the workflow.

## Where it goes

Each part's job summary has every figure, with each report in full folded beneath. The parts are also kept as
artifacts.

A last job keeps one issue, labelled `balance-drift`, listing what's off target. It is the only job that can write to
issues, and it builds nothing.

- With something off and no issue open, it opens one.
- With one open, it updates the description and comments only when what's off has changed.
- With nothing off, it closes it.
- Closing it as "not planned" accepts what it lists: no new issue is opened until what's off differs
  from that list, even if it was all on target in between.

A failed run leaves the issue alone.

## Running it by hand

Run the workflow from the Actions tab, or `gh workflow run balance-report.yml`. A run with other than the default
seasons and careers, or from a branch other than `master`, reports but leaves the issue alone, as a short economy run
fails checks for want of seasons.

Locally, after `./mvnw package`:

```
java -Dloader.main=org.merrihurst.subtletungsten.simulate.BalanceReportRunner \
    -cp subtle-tungsten-main/target/subtle-tungsten-main.jar \
    org.springframework.boot.loader.launch.PropertiesLauncher cricket out
```

GitHub runs a schedule only from the default branch, and turns it off in a public repository after 60 days without
activity.
