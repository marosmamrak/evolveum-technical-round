# Task 2 – Synchronizing data between two IGA systems

- **Question:** how should IGA A (registration) and IGA B (provisioning) synchronize data, when their APIs are
  slow and their connectors fast?
- **Answer:** connector to connector, through a small, passive **exchange store**.
- **Reading path:** 1. In short, 2. Assumptions, 3. Options (why a store), 4. Architecture (how a change travels),
  5. Cross-cutting concerns (what can go wrong), 6. midPoint 4.11 (what to configure).

## In short

Neither IGA (identity governance and administration: who has which accounts and access, and why) should call
the other's API to synchronize. That API authorizes an untrusted caller attribute by attribute and may start
approvals for each request: too slow for bulk traffic. A connector is the plug-in through which an IGA talks
to a system in that system's protocol. Through connectors, each IGA runs a preconfigured, trusted process at
its own pace, with its own parallelism. But connectors reach systems, not each other, so the IGAs meet in the
exchange store: A *provisions* into it, and B *synchronizes* from it.

- **Direction:** A → B carries the identities. A narrow B → A back-channel carries the few attributes
  B owns (account name, assigned e-mail, provisioning status). Every attribute has exactly one owner.
- **Timing:** live synchronization (a task that fetches changes since its last run) polls the store
  every few minutes; a scheduled reconciliation (a full comparison that repairs differences) is the
  safety net.
- **API:** only for interactive work, e.g. a manager requesting a role in B.

## Assumptions to confirm

I would confirm five assumptions first.

- Both IGAs are really needed. One IGA doing both jobs is the cheapest integration.
- A owns the identity and the personal data; B owns the accounts in the target systems.
- Up to hundreds of thousands of identities, minutes of latency are fine, and registrations come in peaks.
- The two IGAs may come from different vendors; the examples use midPoint 4.11 (Evolveum's open-source IGA
  system).
- A may sit in another network zone, so neither IGA should accept connections from the other.

*Which integration style fits them best?*

## Options

Look at the Cost column: only option 3 has no slow API, no lost messages and no fragile schema.

| # | Option | Gain | Cost |
|---|--------|------|------|
| 1 | **API to API** | Immediate | Every call pays for attribute-level authorization and policy evaluation |
| 2 | **Connector to API** | Fast on B's side | A still pays for every read |
| 3 | **Connector – store – connector** (recommended) | Both sides use their connectors, decoupled in time, schema and network | One more component and one more copy of the data |
| 4 | **Events** through a message broker | Lowest latency | Ordering, duplicates and lost messages still need reconciliation |
| 5 | **B reads a view of A's repository** | No extra component | A's internal schema is not a contract |

In option 1, A calls B's REST or SCIM API on each change, or B polls A's API; each call may start approvals.
Even SCIM `/Bulk` (optional; many operations in one request) only saves round trips; each operation in it is
still evaluated. In option 2, B's connector reads A's API; that is fine only if A offers a bulk export or a
change feed.

Option 4 is good as a later upgrade: the event carries only the `id`, and B re-reads the row ("notify, then
pull"). Option 5 can break with a vendor upgrade, and it bypasses A's logic, e.g. which registrations are
already validated.

*What does the store hold, and how does a change travel?*

## Recommended architecture

Each IGA reaches the store only through its own connectors.

```mermaid
flowchart LR
    subgraph A["IGA A: registration"]
        AU[Identities]
    end
    subgraph S["Exchange store: dedicated database schema"]
        ID[("identity<br/>written by A")]
        AI[("account_info<br/>written by B")]
    end
    subgraph B["IGA B: integration and provisioning"]
        BU[Identities]
    end
    AU -- "provisioning" --> ID
    ID -- "live synchronization + reconciliation" --> BU
    BU -- "provisioning" --> AI
    AI -- "live synchronization + reconciliation" --> AU
    BU -- "provisioning" --> T[Target systems]
```

### The exchange store

The store is a dedicated database schema. It belongs to the integration, never to either IGA's own repository
(option 5); an LDAP directory with a changelog would work too. It has two tables:

- `identity`: an immutable `id` that A generates and never reuses, A's attributes, a `status`
  (`active`, `disabled` or `deleted`), and a `last_modified` timestamp that the database sets;
- `account_info`: B's attributes, keyed by the same `id`.

### How a change travels

1. For A, the store is an ordinary target system: **outbound mappings** (rules that compute the row from A's
   identity) write the row. When the store is down, A's provisioning keeps the failed writes as pending
   operations and retries them.
2. For B, the store is an authoritative source, like an HR system: **live synchronization** picks up rows with
   a newer `last_modified`.
3. B **correlates** each row by `id`, i.e. finds the identity it belongs to.
4. B **updates** the identity through inbound mappings (rules that compute the identity from the row), then
   provisions to the target systems as usual.
5. **Reconciliation** compares the complete state and repairs what live synchronization missed. midPoint's
   documentation says live synchronization "cannot be made 100% reliable" and calls reconciliation the
   "safety net".

The way back, B → store → A, is the same pattern in reverse, limited to `account_info`.

### State, not messages

The store holds state: B always reads the latest row, so duplicates and ordering do not matter, and
reconciliation has the complete state to compare. Polling by timestamp can still skip a row whose transaction
committed late. That is one concrete reason why reconciliation is not optional.

**Deletes are tombstones.** Polling cannot see a row that no longer exists. A deletion therefore only sets
`status = deleted` (emptied columns would empty B's identity through its inbound mappings), and the row is
purged after a retention period.

*What else can go wrong around this flow?*

## Cross-cutting concerns

Seven measures keep the flow correct and safe.

**Ownership and loops: every column has one writer.** Database grants let each side write only its own
table. Inside B, A's attributes are read-only (in midPoint: strong inbound mappings, which are always
enforced, plus authorizations). Otherwise an edit in B is overwritten at the next synchronization.

**Correlation: only on the immutable `id`,** because the username and the e-mail change. An unknown `id` is a
new registration. Only the initial load matches on other attributes, and an uncertain match goes to an
operator, never to an automatic merge.

**Policies: evaluated once, where they belong.** Registration approval happens in A, before the row is
written. A sends facts (registrant type, organization, status), not roles. B derives birthright access from
them, so the role model and separation of duties stay in B. In midPoint, that is an object template (mappings
inside the user itself) and role autoassignment. Birthright access needs no approval, because the policy
itself grants it. B's approvals are for interactive requests, such as a manager asking for a role.

**No passwords in the store:** use SSO, or B sends an activation link.

**Security:** a least-privilege technical account per side, TLS, only the attributes B needs (GDPR), and an
audit trail.

**Initial load and peaks:** start live synchronization before the bulk import, or reconcile once after it.
The store absorbs registration peaks while B pulls at its own pace.

**Monitoring:** synchronization lag, errors per run, and differences repaired per reconciliation (a rising
count means live synchronization is losing changes).

### Why it holds up

A and B depend on the store's schema, an agreed and versioned contract, not on each other's API. So either
IGA can be replaced, even by another vendor's product (dependency inversion). Each part has one job: A
registers, B provisions, the store carries the data, and the connectors translate. A new consumer is one more
connector to the store, and A and B do not change (single responsibility, open/closed).

*What exactly does B configure if it is midPoint 4.11?*

## If B (or both) is midPoint 4.11

In B, the store is one more resource (a system connected to midPoint).

### Why the connector path is cheaper

The connector path skips the cost of the API, not midPoint's rules.

- midPoint "is using the same interfaces and business logic to handle the changes, no matter what mechanism
  discovered the change". So a synchronized row still passes the inbound mappings, the object template and
  the policy rules.
- The synchronization task runs under its owner's trusted authorizations, not those of an untrusted caller
  checked request by request.
- Approvals start only from the explicit (primary) changes of a request. Values computed from a synchronized
  row are not primary changes, so they start no assignment approvals.
- The task processes changes in parallel worker threads.

### The store as a resource in B

The resource needs three settings.

1. **Connector:** the bundled DatabaseTable connector supports live synchronization "using last modification
   timestamps" (`changeLogColumn` = `last_modified`).
2. **Correlator:** on `id`, which an inbound mapping stores in the user (e.g. an extension property).
   midPoint evaluates that mapping before correlation and the other inbound mappings after it.
3. **Reactions:** each situation (what midPoint finds about a row) gets a reaction (what midPoint does then):
   - `unmatched` → `addFocus`;
   - `unlinked` → `link`;
   - `linked` → `synchronize`;
   - `disputed` (an uncertain match) → `createCorrelationCase`.

### The live synchronization task

The task stores the token (a bookmark) of the last processed change. By default it stops at the first error,
so one bad row would hold back everybody's changes. I would set its error handling to `retryLater` for the
failing row, with `stopAfter` as a limit, and alert on it. A single worker thread preserves the order of
changes; because the rows are state, more worker threads are safe here.

### Lifecycle and `status`

The `status` column follows each identity's lifecycle.

1. **In A** (if A is midPoint too): a self-registered user stays `proposed` until validated; only then does A write a row (`active`).
   A disabled user becomes `disabled`. A leaver becomes `archived` in A (a minimal record, no recycled
   identifiers) and a `deleted` tombstone in the store.
2. **In B:** an inbound mapping turns `disabled` and `deleted` into a disabled user. A tombstone is still a
   row, so B sees it as `linked`, not `deleted`.
3. **After the purge:** reconciliation no longer finds the row. Only now comes the `deleted` situation
   (reaction `inactivateFocus`).
4. **In the target systems:** B disables the accounts first and deletes them later (delayed delete).

### The alternatives in midPoint

In midPoint 4.11, the other paths have these limits.

- **LDAP instead of a database:** the bundled LDAP connector needs a Sun-style changelog, because
  `modifyTimestamp` is "inherently inefficient and unreliable".
- **Events (option 4):** asynchronous (messaging) inbound resources are "not intended for production use" yet.
- **midPoint on both sides:** no bundled connector talks to another midPoint (the bundled ones are LDAP,
  Active Directory, CSV and DatabaseTable). midPoint 4.11 has REST but no SCIM server. Option 2 would therefore
  mean building a connector, e.g. on the SCIMREST framework, which is "still under development".

## Sources

- Synchronization flavors (live synchronization, reconciliation):
  https://docs.evolveum.com/midpoint/reference/support-4.11/synchronization/flavors/
- Correlation: https://docs.evolveum.com/midpoint/reference/support-4.11/correlation/
- Synchronization situations and reactions:
  https://docs.evolveum.com/midpoint/reference/support-4.11/synchronization/situations/ and
  https://docs.evolveum.com/midpoint/reference/support-4.11/resources/resource-configuration/schema-handling/synchronization/
- Live synchronization task and its error handling:
  https://docs.evolveum.com/midpoint/reference/support-4.11/tasks/synchronization-tasks/live-synchronization/ and
  https://docs.evolveum.com/midpoint/reference/support-4.11/tasks/activities/error-handling/
- Object lifecycle: https://docs.evolveum.com/midpoint/reference/support-4.11/concepts/object-lifecycle/
- Delayed delete:
  https://docs.evolveum.com/midpoint/reference/support-4.11/resources/resource-configuration/schema-handling/activation/
- Pending operations: https://docs.evolveum.com/midpoint/reference/support-4.11/synchronization/consistency/
- Approvals from primary changes only (source):
  https://github.com/Evolveum/midpoint/blob/support-4.11/model/workflow-impl/src/main/java/com/evolveum/midpoint/wf/impl/processors/primary/PrimaryChangeProcessor.java
- Asynchronous (messaging) inbound resources:
  https://docs.evolveum.com/midpoint/reference/support-4.11/resources/asynchronous/inbound/
- DatabaseTable connector:
  https://docs.evolveum.com/connectors/connectors/org.identityconnectors.databasetable.DatabaseTableConnector/
- LDAP connector: https://docs.evolveum.com/connectors/connectors/com.evolveum.polygon.connector.ldap.LdapConnector/
- Bundled connectors: https://docs.evolveum.com/support/bundled-support/
- midPoint interfaces: https://docs.evolveum.com/midpoint/reference/support-4.11/interfaces/
- SCIMREST connector framework: https://docs.evolveum.com/connectors/scimrest-framework/
- SCIM bulk operations: RFC 7644, section 3.7, https://www.rfc-editor.org/rfc/rfc7644#section-3.7
