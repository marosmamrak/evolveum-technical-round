# Task 2 – Synchronizing data between two IGA systems

## In short

Neither IGA should call the other's API to synchronize. I would put a small, passive **exchange store**
between them and let each IGA reach it through its own connectors: IGA A *provisions* into it, and
IGA B *synchronizes* from it. Each side then runs a preconfigured, trusted process at its own pace,
with its own parallelism. No bulk traffic goes through an API that authorizes an untrusted caller
attribute by attribute and may start approvals for each request.

- **Direction:** A → B carries the identities. A narrow B → A back-channel carries the few attributes
  B owns (account name, assigned e-mail, provisioning status). Every attribute has exactly one owner.
- **Timing:** live synchronization polls the store every few minutes; a scheduled reconciliation is the
  safety net.
- **API:** only for interactive work, e.g. a manager requesting a role in B.

## Assumptions to confirm

- Both IGAs are really needed. One IGA doing both jobs is the cheapest integration.
- A owns the identity and the personal data; B owns the accounts in the target systems.
- Up to hundreds of thousands of identities, minutes of latency are fine, and registrations come in peaks.
- The two IGAs may come from different vendors; the examples use midPoint 4.11.
- A may sit in another network zone, so neither IGA should accept connections from the other.

## Options

| # | Option | Assessment |
|---|--------|------------|
| 1 | **API to API**: A calls B's REST or SCIM API on each change, or B polls A's API | Immediate, but every call pays for authorization per attribute and for policy evaluation, and may start approvals. Even SCIM `/Bulk` (optional) only saves round trips; each operation in it is still evaluated. |
| 2 | **Connector to API**: B's connector reads A's API | Fast on B's side, but A still pays for every read. Fine only if A offers a bulk export or a change feed. |
| 3 | **Connector – store – connector** (recommended) | Both sides use their connectors, decoupled in time, schema and network. The cost is one more component and one more copy of the data. |
| 4 | **Events** through a message broker | Lowest latency, but ordering, duplicates and lost messages still need reconciliation. Good as a later upgrade: the event carries only the `id`, and B re-reads the row ("notify, then pull"). |
| 5 | **B reads a view of A's repository** | No extra component, but A's internal schema is not a contract: a vendor upgrade can break it, and reading it bypasses A's logic, e.g. which registrations are already validated. |

## Recommended architecture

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

- **Exchange store:** a dedicated database schema. It belongs to the integration, never to either
  IGA's own repository (option 5); an LDAP directory with a changelog would work too. It has two tables:
  - `identity`: an immutable `id` that A generates and never reuses, A's attributes, a `status`
    (`active`, `disabled` or `deleted`), and a `last_modified` timestamp that the database sets;
  - `account_info`: B's attributes, keyed by the same `id`.
- **A → store:** for A, the store is an ordinary target system. Outbound mappings write the row. When
  the store is down, A's provisioning keeps the failed writes as pending operations and retries them.
- **Store → B:** for B, the store is an authoritative source, like an HR system:
  - live synchronization picks up rows with a newer `last_modified`, correlates them by `id`, and
    updates the identity through inbound mappings; B then provisions to the target systems as usual;
  - reconciliation compares the complete state and repairs what live synchronization missed.
    midPoint's documentation says live synchronization "cannot be made 100% reliable" and calls
    reconciliation the "safety net".
- **B → store → A:** the same pattern in reverse, limited to `account_info`.

**State, not messages.** B always reads the latest row, so duplicates and ordering do not matter, and
reconciliation has the complete state to compare. Polling by timestamp can still skip a row whose
transaction committed late. That is one concrete reason why reconciliation is not optional.

**Deletes are tombstones.** Polling cannot see a row that no longer exists. A deletion therefore only
sets `status = deleted` (emptied columns would empty B's user through its inbound mappings), and the
row is purged after a retention period.

**Why it holds up.** A and B depend on the store's schema, an agreed and versioned contract, not on
each other's API, so either IGA can be replaced, even by another vendor's product (dependency
inversion). Each part has one job: A registers, B provisions, the store carries the data, and the
connectors translate. A new consumer is one more connector to the store, and A and B do not change
(single responsibility, open/closed).

## Cross-cutting concerns

- **Ownership and loops:**
  - database grants let each side write only its own table, so every column has one writer;
  - inside B, A's attributes are read-only (in midPoint: strong inbound mappings plus authorizations).
    Otherwise an edit in B is overwritten at the next synchronization.
- **Correlation:**
  - only on the immutable `id`; the username and the e-mail change;
  - an unknown `id` is a new registration;
  - only the initial load matches on other attributes, and an uncertain match goes to an operator,
    never to an automatic merge.
- **Policies are evaluated once, where they belong:**
  - registration approval happens in A, before the row is written;
  - A sends facts (registrant type, organization, status), not roles. B derives birthright access from
    them (in midPoint: object template, role autoassignment), so the role model and separation of
    duties stay in B. Birthright access needs no approval, because the policy itself grants it; B's
    approvals are for interactive requests, such as a manager asking for a role.
- **No passwords in the store:** use SSO, or B sends an activation link.
- **Security:** a least-privilege technical account per side, TLS, only the attributes B needs (GDPR),
  and an audit trail.
- **Initial load and peaks:** start live synchronization before the bulk import, or reconcile once after
  it. The store absorbs registration peaks while B pulls at its own pace.
- **Monitoring:** synchronization lag, errors per run, and differences repaired per reconciliation (a
  rising count means live synchronization is losing changes).

## If B (or both) is midPoint 4.11

- **Why the connector path is cheaper:**
  - the same rules still apply. midPoint "is using the same interfaces and business logic to handle the
    changes, no matter what mechanism discovered the change", so a synchronized row still passes the
    inbound mappings, the object template and the policy rules;
  - the synchronization task runs under its owner's trusted authorizations, not those of an untrusted
    caller checked request by request;
  - approvals start only from the explicit (primary) changes of a request. Values computed from a
    synchronized row are not primary changes, so they start no assignment approvals;
  - the task processes changes in parallel worker threads.
- **The store as a resource in B:**
  - the bundled DatabaseTable connector supports live synchronization "using last modification
    timestamps" (`changeLogColumn` = `last_modified`);
  - a correlator on `id`, which an inbound mapping stores in the user (e.g. an extension property);
    midPoint evaluates that mapping before correlation and the other inbound mappings after it;
  - the reactions:
    - `unmatched` → `addFocus`;
    - `unlinked` → `link`;
    - `linked` → `synchronize`;
    - `disputed` (an uncertain match) → `createCorrelationCase`.
- **The live synchronization task** stores the token of the last processed change. By default it
  stops at the first error, so one bad row would hold back everybody's changes. I would set its error
  handling to `retryLater` for the failing row, with `stopAfter` as a limit, and alert on it. A single
  worker thread preserves the order of changes; because the rows are state, more worker threads are
  safe here.
- **Lifecycle and `status`:**
  - in A, a self-registered user stays `proposed` until validated; only then does A write a row
    (`active`). A disabled user becomes `disabled`. A leaver becomes `archived` in A (a minimal record,
    no recycled identifiers) and a `deleted` tombstone in the store;
  - in B, an inbound mapping turns `disabled` and `deleted` into a disabled user. A tombstone is still
    a row, so B sees it as `linked`, not `deleted`. The `deleted` situation (reaction
    `inactivateFocus`) comes only after the purge, when reconciliation no longer finds the row;
  - B disables the accounts first and deletes them later (delayed delete).
- **LDAP instead of a database:** the bundled LDAP connector needs a Sun-style changelog, because
  `modifyTimestamp` is "inherently inefficient and unreliable".
- **Events:** asynchronous (messaging) inbound resources are "not intended for production use" yet.
- **midPoint on both sides:**
  - no bundled connector talks to another midPoint (the bundled ones are LDAP, Active Directory, CSV
    and DatabaseTable);
  - midPoint 4.11 has REST but no SCIM server;
  - option 2 would therefore mean building a connector, e.g. on the SCIMREST framework, which is "still
    under development".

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
