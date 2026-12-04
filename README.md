# Evolveum – Java Integration Developer, technical round

Solutions to the take-home tasks of the Evolveum *Java Integration Developer* technical round.
The assignment is deliberately vague ("there is no single correct solution"); choices, assumptions
and alternatives are written down next to each solution so they can be discussed on the follow-up call.

| # | Task | Deliverable | Status |
|---|------|-------------|--------|
| 1 | Java CLI for administrators: search a midPoint user and update basic attributes (REST API) | [`task1-midpoint-cli/`](task1-midpoint-cli/) | Done: `search`, `get`, `update`; reads verified on the demo, writes on a local midPoint 4.11.0 |
| 2 | Architecture for synchronizing data between two IGA systems | [`task2-iga-sync/`](task2-iga-sync/README.md) | Done: recommended architecture, options, assumptions, diagram |
| 3 | Debugging a SCIM 2.0 integration (`meta.created` / `lastModified` far in the past) | [`task3-scim-debugging/`](task3-scim-debugging/README.md) | Answer done: checked against RFC 7643/7644, midPoint 4.11 docs and sources; reviewed by three independent reviewers |

## Quick start (task 1)

Requires Java 25+ (recommended for midPoint 4.11) and Maven 3.9+.

```bash
cd task1-midpoint-cli
mvn verify                       # compile, run tests, build target/mpuser.jar

export MIDPOINT_URL=https://demo.evolveum.com/midpoint
export MIDPOINT_USER=administrator
java -jar target/mpuser.jar search leo  # prompts for the password (or set MIDPOINT_PASSWORD)
```

## Ground rules used while working on this

- The midPoint live demo is shared with other people, so only read requests were sent to it. Changes
  were tested on a local midPoint 4.11.0 (Evolveum's official Docker image, same version as the demo).
- No wrong-password tests against `administrator` on the demo (3 failures lock the account for
  15 minutes for everyone); authentication errors are tested with a username that does not exist.
- Facts about midPoint and SCIM are checked against the documentation (midPoint docs 4.11,
  RFC 7643 / RFC 7644) or against the demo, and the source is noted.
