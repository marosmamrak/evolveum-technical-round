# Evolveum – Java Integration Developer, technical round

Solutions to the take-home tasks of the Evolveum *Java Integration Developer* technical round.
The assignment is open-ended ("there is no single correct solution"); choices, assumptions
and alternatives are written down next to each solution so they can be discussed on the follow-up call.

| # | Task | Deliverable |
|---|------|-------------|
| 1 | Java CLI for administrators: search a midPoint user and update basic attributes (REST API) | [`task1-midpoint-cli/`](task1-midpoint-cli/) |
| 2 | Architecture for synchronizing data between two IGA systems | [`task2-iga-sync/`](task2-iga-sync/README.md) |
| 3 | Debugging a SCIM 2.0 integration (`meta.created` / `lastModified` far in the past) | [`task3-scim-debugging/`](task3-scim-debugging/README.md) |

## Quick start (task 1)

Requires Java 25+ (the current LTS) and Maven 3.9+.

```bash
mvn verify                       # tests + task1-midpoint-cli/target/mpuser.jar; works in either folder

cd task1-midpoint-cli
export MIDPOINT_URL=https://demo.evolveum.com/midpoint
export MIDPOINT_USER=administrator
java -jar target/mpuser.jar search leo  # prompts for the password (or set MIDPOINT_PASSWORD)
```

## Ground rules used while working on this

- The midPoint live demo is shared with other people, so only read requests were sent to it, apart
  from creating a throwaway test user, which the demo rejected (see task 1, Testing). Changes
  were tested on a local midPoint 4.11.0 (Evolveum's official Docker image, same version as the demo).
- No wrong-password tests against `administrator` on the demo (midPoint's default security policy
  locks the account for 15 minutes after 3 failures, for everyone); authentication errors are tested
  with a username that does not exist.
- Facts about midPoint and SCIM are checked against the documentation (midPoint docs 4.11,
  RFC 7643 / RFC 7644) or against the demo, and the source is noted.
