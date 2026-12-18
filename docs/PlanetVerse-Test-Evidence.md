# PlanetVerse Z1 test evidence

Run [TestZ1](../src/main/TestZ1.java) against a fresh local test database using the [README instructions](../README.md#integration-tests).

| Check | Observed result |
|---|---|
| Clean build with all compiler lint checks | Passed |
| Three CLI roles on the same test data | Original and refactored builds produced identical output for the scripted read-only menu sequence |
| Existing profiles and password hashes | Accounts created with the original CLI signed in after the refactor |
| Invalid main organizer | Event creation rolled back, including its department rows |
| Account management | Duplicate student emails and organizer IDs rejected. Student directory restricted to admin |
| Direct JDBC race for one seat | 20 of 20 rounds confirmed exactly one student |
| Queued race for one seat | 20 of 20 rounds confirmed exactly one student |
| Event workers at creation and restart | Workers for events 10 and 20 ran concurrently in both checks |
| Team formation while the worker was busy | Creation and early membership succeeded before the worker was released |
| Competing teams for the last seats | One complete team registered |
| Roles, eligibility, duplicate prevention and attendance correction | Passed |
| CLI cancellation followed by re-registration | Seat released and registration confirmed |

The CLI check was run separately using synthetic accounts. These are functional checks, not load benchmarks.
