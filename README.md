# Evolveum – Java Integration Developer, technical round

Solutions to the three take-home tasks of the Evolveum *Java Integration Developer* technical round,
one folder each. Read them in order: 1. [a Java CLI](task1-midpoint-cli/), 2. [a synchronization
architecture](task2-iga-sync/README.md), 3. [a debugging plan](task3-scim-debugging/README.md).
Short summaries follow, and the Quick start runs task 1.

The assignment is open-ended ("there is no single correct solution"). So each solution notes its
choices, assumptions and alternatives, to discuss on the follow-up call.

## The three tasks

midPoint is Evolveum's open-source system for identity governance and administration (IGA): who has
which accounts and access, and why.

1. [`task1-midpoint-cli/`](task1-midpoint-cli/): a Java CLI for administrators that searches a
   midPoint user and updates basic attributes through the REST API (midPoint's HTTP interface under
   `/ws/rest/`).

   **Answer:** `mpuser`, with `search`, `get` and `update`. `update` reads the user back, because a
   strong mapping (an always enforced rule that computes a value) may override the requested value.
2. [`task2-iga-sync/`](task2-iga-sync/README.md): how to synchronize data between two IGA systems
   with slow APIs and fast connectors (plug-ins that talk to connected systems)?

   **Answer:** neither IGA should call the other's API to synchronize. A small, passive exchange
   store sits in between: IGA A *provisions* (writes) into it and IGA B *synchronizes* (reads) from
   it, each through its own connectors.
3. [`task3-scim-debugging/`](task3-scim-debugging/README.md): a customer rejects our SCIM 2.0
   requests because `meta.created` / `lastModified` are far in the past. How to proceed?

   **Answer:** our create request carries `id` and `meta`, which only the server may set, and their
   values match the SCIM specification's examples to the millisecond. So it is most likely built
   from a sample: confirm that, find and remove the sample, and add a test.

## Quick start (task 1)

Four steps take you to a first search on the midPoint live demo.

1. **You need** Java 25+ (the current LTS) and Maven 3.9+.
2. **Build** in the repository root. Its `pom.xml` includes task 1, so `mvn verify` works in either
   folder. It runs the tests and writes `task1-midpoint-cli/target/mpuser.jar`.

   ```bash
   mvn verify
   ```

3. **Set the URL and the user.**

   ```bash
   cd task1-midpoint-cli
   export MIDPOINT_URL=https://demo.evolveum.com/midpoint
   export MIDPOINT_USER=administrator
   ```

4. **Run a first command.** It prompts for the password (or set `MIDPOINT_PASSWORD`).

   ```bash
   java -jar target/mpuser.jar search leo
   ```

`search` only reads, so it is safe on the shared demo. The
[task 1 README](task1-midpoint-cli/README.md) covers the rest.

## Ground rules used while working on this

Two rules protect the demo, which other people share; a third keeps the facts checked.

- **Only read requests to the demo,** with one exception: a temporary test user, created for one
  `update` and deleted right after it ([task 1, Testing](task1-midpoint-cli/README.md#testing)). All
  other changes were tested on a local midPoint 4.11.0 (Evolveum's official Docker image, same version
  as the demo).
- **No wrong-password tests against `administrator` on the demo.** midPoint's default security
  policy locks the account for 15 minutes after 3 failures, for everyone. Wrong passwords were
  tested on the local midPoint only.
- **Facts about midPoint and SCIM are checked** against the documentation (midPoint docs 4.11,
  RFC 7643 / RFC 7644), the midPoint source code or the demo, and the source is noted.
