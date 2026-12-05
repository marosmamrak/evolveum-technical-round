# Task 3 – Debugging a SCIM 2.0 integration: `meta` dates far in the past

## In short

Our create request carries `id` and `meta`, which only the server may set (`id` "MUST NOT be
specified by the client"): that is our defect whatever the dates are. The values point to the cause:
they match the examples in the SCIM specification to the millisecond, so the request is most likely
built from a sample instead of from the user's data. I assume that our solution is midPoint with a
ConnId SCIM connector. My plan:

1. Confirm it with a capture of a real request.
2. Find the layer that inserts the sample and remove it.
3. Add a test that would have caught it.

By the specification the customer's server should ignore `meta`. I would say so politely, but fix
our side either way.

## 1. First response

- Confirm the ticket and agree on its severity. Most likely every account creation fails, so
  onboarding on the customer's side is blocked.
- Ask since when it fails and what changed: a new connector version or configuration on our side,
  or a new check on theirs. If the check is new, the bug may be old, and existing accounts may hold
  sample data.

## 2. What the payload already tells us

| In the payload | Where it comes from |
|----------------|---------------------|
| `id`, `created` = `lastModified` = `2011-08-01T18:29:49.793Z`, `version` `W\/\"f250dd84f0671c3\"` (even the JSON escaping), phone `555-555-8377` | RFC 7644 §3.4.1, the example **response** to `GET /Users/{id}` |
| `name` with `middleName`, the honorifics and the comma in "…, III"; `"primary": true` on the e-mail | RFC 7643 §8.2, the full User representation |

Only the person is different: Barbara Jensen became Dwight Schrute. Also, `meta.location` ends with
a literal "...".

- If the payload is a real capture, the dates match the RFC to the millisecond, so this is not a
  clock, time-zone or format problem, and the phone number would be the same for every user too.
- The literal "..." means someone edited the payload by hand, or pasted it from documentation. Until
  a real capture confirms it, I keep these hypotheses, most likely first:
  1. a template or sample in the connector or its configuration (the payload points here);
  2. an outbound mapping that fills `meta` from the user's own data, e.g. when the midPoint user was
     created, or the hire date: long-standing employees would get old dates. It needs `meta` to be
     creatable (section 4);
  3. the connector sends back the `meta` it read from the server (read, modify, write back). That
     fits updates rather than creates, so I would ask whether updates fail too;
  4. a conversion bug: seconds read as milliseconds, a default epoch, a time zone.

  The layer table in section 4 tells them apart.

What the specification says:

- `id`: "MUST NOT be specified by the client" (RFC 7643 §3.1). The server assigns it on create.
- `meta`: server-owned (`readOnly`), and "SHALL be ignored when provided by clients"
  (RFC 7643 §3.1; for create also RFC 7644 §3.3). A client does not have to strip `readOnly`
  attributes (RFC 7644 §3.1, §3.5.1), so sending `meta` is pointless rather than forbidden.
- `externalId`: the client's own identifier, so sending it is correct.

So our defect is the sample data, above all the `id` the client assigns. The customer's server, for
its part, should ignore `meta` rather than reject it, and RFC 7644 §3.1 advises against "document
validation" of requests. They may point to the example in RFC 7644 §3.12, where a PUT is rejected
with `mutability` because `id` is `readOnly`. But the normative rule in §3.5.1 is to ignore such
values, and `mutability` errors are defined for PUT and PATCH, not for create.

## 3. Collect evidence

- From the customer:
  - the HTTP method and URL (an `id` in the body may mean we create users with `PUT /Users/{id}`,
    which RFC 7644 §3.5.1 forbids);
  - the status and the SCIM error body (`scimType`, `detail`);
  - the time stamp and the request ID.
- On our side:
  - the audit record and operation result of the failed provisioning, with the delta and the
    server's error;
  - the user's shadows: pending operations, and several shadows sharing one identifier if the
    connector ever took the sample `id` as the account's UID;
  - the connector version and the resource configuration.
- Captured traffic and TRACE logs contain personal data and credentials. Share them redacted and
  turn TRACE off afterwards.

## 4. Find the layer that inserts the sample

midPoint itself narrows the search:

- midPoint refuses to send an attribute that the resource schema marks as not creatable ("Attempt to
  add shadow with non-creatable attribute"). The flags come from the connector and can be refined by
  `limitations` in the resource's `schemaHandling`.
- ConnId refuses a UID on create ("Parameter 'createAttributes' contains a uid."). The SCIM `id` is the
  UID: the SCIMREST framework maps "UID ← SCIM id".

So `id` cannot come from a midPoint mapping. `meta` can come from one only if the connector schema, or
a `limitations` override in the resource, wrongly makes it creatable. That makes the connector the
prime suspect. To confirm, create one test user in a test environment and check each layer:

| Layer | How to look | If the sample values are there |
|-------|-------------|--------------------------------|
| midPoint | Preview changes or a simulation: the account attributes midPoint computes | An outbound mapping with constants, e.g. left over from testing |
| midPoint → connector | Loggers `org.identityconnectors.framework.api.operations` and `...spi.operations` at `TRACE` (midPoint docs: *Troubleshooting connectors*) log `CreateApiOp` with every attribute | The connector schema exposes `meta` as creatable |
| Connector → HTTP | The connector's HTTP logging, or a proxy in front of a mock SCIM server (WireMock) | The connector writes them itself: a request template, or a serializer of the whole object. In a connector built on midPoint's SCIMREST framework (since 4.11, still under development): hand-written request bodies (`request { body { … } }`), serialization customizations, and scripts from the 4.11 connector generator, which may have copied the RFC example |
| Network | Compare our request with what the customer received | A gateway or proxy rewrites the body |

## 5. Fix

- Remove the sample: the template, fixture, constant or hand-written body. Build the request only
  from the attributes midPoint provides, and never with an `id` on create. The example request in
  RFC 7644 §3.3 (no `id`, no `meta`) has the right shape.
- Check update and delete too. If PUT or PATCH use the same template, a sample `id` in the URL would
  hit the wrong account, and a sample `version` in `If-Match` would fail with 412.
- Hardening beyond what the spec requires: leave out `readOnly` attributes based on the server's
  schema (`/Schemas`, `mutability`). The SCIMREST framework does the same when it maps `readOnly` to
  "readable only".
- Add tests:
  - one that serializes a create request and asserts there is no `id` and no `meta`;
  - a contract test against a strict mock server that rejects them;
  - before release, one request against the customer's test endpoint.

  A mock that quietly ignores `meta`, as the spec says it should, may be why our tests passed.
- If the cause is configuration, ship a configuration fix before a connector release. Asking the
  customer to relax their check is the last resort.

## 6. Clean up and communicate

- Whether midPoint retries depends on how the connector reports the customer's HTTP 400:
  - reported as `InvalidAttributeValueException`, it becomes a fatal schema error, with no pending
    operation and no retry;
  - reported as `ConnectorIOException`, `RetryableException` or `OperationTimeoutException`, midPoint
    treats it as a communication error. It keeps the operation pending and resends the bad payload
    when the shadow is refreshed (a shadow refresh task or reconciliation), by default up to 3 times,
    30 minutes apart.
- After the fix:
  - recompute the affected users, found through the failed operations on this resource in the audit
    log: that evaluates their accounts again and creates the missing ones;
  - then reconcile the SCIM resource. Reconciliation finishes unfinished operations, lists the
    customer's accounts and removes shadows that have no account behind them. It corrects only
    values that strong outbound mappings enforce, so accounts created earlier with sample data are
    found by a search on the customer's side, e.g. for the sample phone number.
- Check other customers and resources that use the same connector version or template.
- Tell the customer the root cause and the fix plan, with a neutral note on the specification. Then
  run a short post-mortem on why the tests did not catch it.

## Sources

- RFC 7643 §2.2, §3.1, §7, §8.2 and RFC 7644 §3.1, §3.3, §3.4.1, §3.5.1, §3.12 (rfc-editor.org text).
- midPoint 4.11 docs:
  - troubleshooting connectors: https://docs.evolveum.com/midpoint/reference/support-4.11/diag/troubleshooting/connectors/
  - simulations: https://docs.evolveum.com/midpoint/reference/support-4.11/simulation/
  - consistency and pending operations: https://docs.evolveum.com/midpoint/reference/support-4.11/synchronization/consistency/
  - recompute and reconciliation: https://docs.evolveum.com/midpoint/reference/support-4.11/tasks/recompute-task/
  - the 4.11 connector generator: https://docs.evolveum.com/midpoint/release/4.11.0/
- midPoint source (branch `support-4.11`): `AccessChecker`, and `ConnIdUtil` (how ConnId exceptions map
  to midPoint errors); ConnId `CreateImpl`.
- SCIMREST framework, schema discovery: https://docs.evolveum.com/connectors/scimrest-framework/develop/scim/schema-discovery/
