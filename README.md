# Java API + Database Validation Suite

Java 21 integration-test framework that checks the Restful Booker booking API response against a JSON Schema and verifies the API's actual persisted H2 row through JDBC. Test-created rows are deleted during teardown.

## What this framework tests

- Successful booking requests for multiple rooms return the expected status and response shape.
- Returned booking details match the row written to the application's H2 database.
- Invalid booking data is rejected without creating a row.
- Conflicting dates return HTTP 409 and do not persist the rejected request.

The database is the H2 in-memory database used by the local Restful Booker booking service. This is a genuine API-to-database check, not an independently seeded mirror database. The suite does **not** use PostgreSQL or Docker.

## Requirements

- JDK 21
- `JAVA_HOME` set to the JDK 21 installation
- Maven 3.9+
- Git
- Network access to clone the Restful Booker Platform source and download Maven dependencies

The setup script fetches the Restful Booker Platform `2.2` tag at pinned commit `60865403c827cb880187c71d7ad03c951e8d4f2c`, then builds only its booking API module. Its module targets Java 17 bytecode, so JDK 21 can compile and run it without Java 17 installed.

## Run on Windows

Open PowerShell in this project folder:

```powershell
.\scripts\start-rbp-booking.ps1
.\mvnw.cmd clean verify
.\scripts\stop-rbp-booking.ps1
```

If the Maven Wrapper is unavailable, install Maven 3.9+ and use:

```powershell
mvn -B clean verify
```

The start script builds and launches the local booking API with its H2 TCP server enabled. The API listens at `http://127.0.0.1:3000/booking`; H2 listens on `127.0.0.1:9090`. Third-party platform source and build output are stored under the ignored `.cache/` directory, not copied into the framework's tracked source.

The first run downloads the pinned application source and Maven dependencies. It can take several minutes. Port 3000 and 9090 must be free.

## Run tests against an already-running instance

Start the pinned Restful Booker booking API with the environment variable `dbServer=true`, its development profile, and the H2 TCP server on port 9090. Then run:

```powershell
$env:RBP_API_BASE_URL = 'http://127.0.0.1:3000/booking'
$env:RBP_H2_JDBC_URL = 'jdbc:h2:tcp://127.0.0.1:9090/mem:rbp-booking;MODE=MySQL'
mvn -B clean verify
```

Supported settings are `RBP_API_BASE_URL`, `RBP_H2_JDBC_URL`, `RBP_H2_USERNAME`, and `RBP_H2_PASSWORD`. Defaults target the local development service and its demo H2 credentials; do not use those credentials for any production environment.

## Reports

- JUnit XML: `target/failsafe-reports/`
- Allure results: `target/allure-results/`

Generate and view the interactive Allure report with Allure Commandline:

```powershell
allure generate target/allure-results --clean -o target/allure-report
allure open target/allure-report
```

## Jenkins

The root `Jenkinsfile` targets a Windows Jenkins agent. Configure Jenkins tools named `JDK21` and `Maven`, install the Allure Jenkins plugin and Allure Commandline, then create a Pipeline job using **Pipeline script from SCM**. The pipeline starts the pinned local booking API, runs `mvn clean verify`, publishes JUnit and Allure results, archives reports, and stops only the API process it started.
