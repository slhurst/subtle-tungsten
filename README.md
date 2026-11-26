# subtle-tungsten

A cricket simulator.

## Requirements

- JDK 21+
- Maven is provided via the wrapper (`./mvnw`)

## Building

```sh
./mvnw verify
```

The build creates the SQLite database `subtle-tungsten-main/src/main/resources/db/static-data.db` from
`schema.sql` and `teams.sql`, then generates the jOOQ classes from it into `target/generated-sources/jooq`.
Neither is checked in, so run a build before opening the project in an IDE.

`MatchFlowIntegrationTest` starts the app on a random port and plays an innings end to end over HTTP and STOMP,
so `./mvnw verify` doubles as a smoke test. It also writes a JaCoCo coverage report to
`target/site/jacoco/index.html` in each module, and fails if a module's coverage drops below 90% of lines or 85% of
branches. The DTOs, the generated jOOQ code and the `main` entry points aren't counted. Run `./mvnw clean verify` when
you care about the numbers: JaCoCo adds to the data from earlier runs.

## Running

```sh
./mvnw -pl subtle-tungsten-main -am spring-boot:run
```

Then open http://localhost:8080.

To run the batch innings simulator instead, run `org.merrihurst.subtletungsten.simulate.InningsSimulatorRunner`.

## Plans

- expose API such that a front-end could be a cricket game
