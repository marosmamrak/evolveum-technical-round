# Task 3 – Debugging a SCIM 2.0 integration: `meta` dates far in the past

## In short

**Question:** the customer rejects our SCIM create requests because the `meta` dates are far in the
past. How would I proceed?

**Answer:** our create request carries `id` and `meta`, which only the server may set (`id` "MUST
NOT be specified by the client"). That is our defect whatever the dates are. The dates match the
examples in the SCIM specification to the millisecond, so the request is most likely built from a
sample instead of from the user's data. By the specification the customer's server should ignore
`meta`. I would say so politely, but fix our side either way.

I assume that our solution is midPoint (Evolveum's identity governance and administration system)
with a ConnId SCIM connector (the plug-in through which midPoint talks to a resource, here the
customer's SCIM service).

**Reading path:** 1. first response; 2. what the payload tells us; 3. evidence from a real request;
4. the layer that inserts the sample; 5. the fix and its tests; 6. clean-up and the customer.

## 1. First response

The first reply has two goals: agree on how urgent the problem is, and learn what changed.

1. Confirm the ticket and agree on its severity. Most likely every account creation fails, so
   onboarding on the customer's side is blocked.
2. Ask since when it fails and what changed: a new connector version or configuration on our side,
   or a new check on theirs. If the check is new, the bug may be old, and existing accounts may hold
   sample data.

*Meanwhile, the payload itself already tells us a lot.*

## 2. What the payload already tells us

The payload alone shows where its values come from, how sure we can be, and whose defect it is.

### Where the values come from

Each part of the payload matches an example in the SCIM specification (RFC 7643: the schema;
RFC 7644: the protocol):

| In the payload | Where it comes from |
|----------------|---------------------|
| `id`, `created` = `lastModified` = `2011-08-01T18:29:49.793Z`, `version` `W\/\"f250dd84f0671c3\"` (even the JSON escaping), phone `555-555-8377` | RFC 7644 §3.4.1, the example **response** to `GET /Users/{id}` |
| `name` with `middleName`, the honorifics and the comma in "…, III"; `"primary": true` on the e-mail | RFC 7643 §8.2, the full User representation |

Only the person is different: Barbara Jensen became Dwight Schrute. Also, `meta.location` ends with
a literal "...".

If the payload is a real capture, the dates match the RFC to the millisecond. So this is not a
clock, time-zone or format problem, and the phone number would be the same for every user too.

### How sure we are

The literal "..." means someone edited the payload by hand, or pasted it from documentation. Until
a real capture confirms it, I keep these hypotheses, most likely first:

1. a template or sample in the connector or its configuration (the payload points here);
2. an outbound mapping (a midPoint rule that computes an account value) that fills `meta` from the
   user's own data, e.g. when the midPoint user was created, or the hire date: long-standing
   employees would get old dates. It needs `meta` to be creatable (section 4);
3. the connector sends back the `meta` it read from the server (read, modify, write back). That
   fits updates rather than creates, so I would ask whether updates fail too;
4. a conversion bug: seconds read as milliseconds, a default epoch, a time zone.

The layer table in section 4 tells them apart.

### Whose defect: what the specification says

On the three common attributes in the payload, the specification says:

- `id`: "MUST NOT be specified by the client" (RFC 7643 §3.1). The server assigns it on create.
- `meta`: server-owned (its `mutability` is `readOnly`), and "SHALL be ignored when provided by
  clients" (RFC 7643 §3.1; for create also RFC 7644 §3.3). A client does not have to strip
  `readOnly` attributes (RFC 7644 §3.1, §3.5.1), so sending `meta` is pointless rather than forbidden.
- `externalId`: the client's own identifier, so sending it is correct.

**So our defect** is the sample data, above all the `id` the client assigns.

**The customer's part:** their server should ignore `meta` rather than reject it, and RFC 7644 §3.1
advises against "document validation" of requests. They may point to the example in RFC 7644 §3.12,
where a PUT is rejected with the error type (`scimType`) `mutability` because `id` is `readOnly`.
But the normative rule in §3.5.1 is to ignore such values, and `mutability` errors are defined for
PUT and PATCH, not for create.

*So we suspect a sample, and the main defect is ours. A hand-edited payload is not proof, so next
we collect evidence.*

## 3. Collect evidence

This step collects evidence: what we really sent, and what midPoint recorded.

**From the customer:**

- the HTTP method and URL (an `id` in the body may mean we create users with `PUT /Users/{id}`,
  which RFC 7644 §3.5.1 forbids);
- the status and the SCIM error body (`scimType`, `detail`);
- the time stamp and the request ID.

**On our side:**

- the audit record and operation result of the failed provisioning, with the delta (the change
  midPoint tried to apply) and the server's error;
- the user's shadows (midPoint's local records of the user's accounts): pending operations (changes
  kept for a retry), and several shadows sharing one identifier if the connector ever took the
  sample `id` as the account's UID (ConnId's identifier of an account);
- the connector version and the resource configuration.

Captured traffic and TRACE logs contain personal data and credentials. Share them redacted and turn
TRACE off afterwards.

*The evidence shows what we sent, but not which layer added the sample.*

## 4. Find the layer that inserts the sample

The sample enters at one layer between midPoint and the customer's server. This step finds it.

### What midPoint and ConnId refuse

midPoint and ConnId narrow the search:

- midPoint refuses to send an attribute that the resource schema marks as not creatable ("Attempt to
  add shadow with non-creatable attribute"). The flags come from the connector and can be refined by
  `limitations` in the resource's `schemaHandling` (its settings for each attribute).
- ConnId refuses a UID on create ("Parameter 'createAttributes' contains a uid."). The SCIM `id` is
  the UID: midPoint's SCIMREST framework for building connectors (since 4.11, still under
  development) maps "UID ← SCIM id".

So `id` cannot come from a midPoint mapping. `meta` can come from one only if the connector schema,
or a `limitations` override in the resource, wrongly makes it creatable. That makes the connector
the prime suspect.

### Check each layer

To confirm, create one test user in a test environment and check each layer, in the order the
request passes them:

| Layer | How to look | If the sample values are there |
|-------|-------------|--------------------------------|
| midPoint | Preview changes or a simulation: the account attributes midPoint computes | An outbound mapping with constants, e.g. left over from testing |
| midPoint → connector | ConnId operation loggers at `TRACE` (details below) | The connector schema exposes `meta` as creatable |
| Connector → HTTP | The connector's HTTP logging, or a proxy in front of a mock SCIM server (WireMock) | The connector writes them itself (details below) |
| Network | Compare our request with what the customer received | A gateway or proxy rewrites the body |

- **midPoint → connector:** the loggers `org.identityconnectors.framework.api.operations` and
  `...spi.operations` at `TRACE` (midPoint docs: *Troubleshooting connectors*) log `CreateApiOp`
  with every attribute.
- **Connector → HTTP:** a request template, or a serializer of the whole object. In a SCIMREST
  connector, look at hand-written request bodies (`request { body { … } }`), serialization
  customizations, and scripts from the 4.11 connector generator, which may have copied the RFC
  example.

*The first layer that shows the sample values is where the fix goes.*

## 5. Fix

The fix removes the sample, checks the other operations, and adds the tests that would have
caught it.

1. **Remove the sample:** the template, fixture, constant or hand-written body. Build the request
   only from the attributes midPoint provides, and never with an `id` on create. The example
   request in RFC 7644 §3.3 (no `id`, no `meta`) has the right shape.
2. **Check update and delete too.** If PUT or PATCH use the same template, a sample `id` in the URL
   would hit the wrong account. A sample `version` in `If-Match` would fail with 412.
3. **Harden beyond what the spec requires:** leave out `readOnly` attributes based on the server's
   schema (`/Schemas`, `mutability`). The SCIMREST framework does the same when it maps `readOnly`
   to "readable only".
4. **Add tests:**
   - one that serializes a create request and asserts there is no `id` and no `meta`;
   - a contract test against a strict mock server that rejects them;
   - before release, one request against the customer's test endpoint.

   A mock that quietly ignores `meta`, as the spec says it should, may be why our tests passed.
5. **Ship it.** If the cause is configuration, ship a configuration fix before a connector release.
   Asking the customer to relax their check is the last resort.

*The fix stops new bad requests but does not repair what the old ones left behind.*

## 6. Clean up and communicate

The last step repairs what the failed requests left behind and tells the customer.

### Does midPoint retry?

Whether midPoint retries depends on how the connector reports the customer's HTTP 400:

- reported as `InvalidAttributeValueException`, it becomes a fatal schema error, with no pending
  operation and no retry;
- reported as `ConnectorIOException`, `RetryableException` or `OperationTimeoutException`, midPoint
  treats it as a communication error. It keeps the operation pending and resends the bad payload
  when the shadow is refreshed (a shadow refresh task or reconciliation), by default up to 3 times,
  30 minutes apart.

### Clean up, in this order

1. Recompute the affected users, found through the failed operations on this resource in the audit
   log. That evaluates their accounts again and creates the missing ones.
2. Then reconcile the SCIM resource. Reconciliation (a task that compares all accounts in a resource
   with midPoint) finishes unfinished operations, lists the customer's accounts and removes shadows
   that have no account behind them.
3. Find the accounts created earlier with sample data. Reconciliation corrects only values that
   strong outbound mappings enforce (strong = always enforced), so these accounts are found by a
   search on the customer's side, e.g. for the sample phone number.
4. Check other customers and resources that use the same connector version or template.

### Communicate

1. Tell the customer the root cause and the fix plan, with a neutral note on the specification.
2. Then run a short post-mortem on why the tests did not catch it.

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
