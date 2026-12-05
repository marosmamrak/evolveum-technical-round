# mpuser – midPoint user CLI (task 1)

Find midPoint users and change their basic attributes through the midPoint REST API.

## Build and run

Java 25 (the current LTS) and Maven 3.9+ (`.sdkmanrc` pins Java 25 for SDKMAN users).

```bash
mvn verify                                    # tests + target/mpuser.jar
alias mpuser="java -jar $PWD/target/mpuser.jar"
export MIDPOINT_URL=https://demo.evolveum.com/midpoint MIDPOINT_USER=administrator
mpuser search leo                             # asks for the password unless MIDPOINT_PASSWORD is set
```

`--url` and `--user` override the environment. The password is never a command-line value.

## Usage

Output from the live demo (midPoint 4.11.0):

```
$ mpuser search leo
NAME             STATUS    E-MAIL                             FULL NAME
borgia           enabled   cborgia@leonardo-workshop.org      Cesare Borgia
donatello        disabled  donatello@leonardo-workshop.org    Donatello di Niccolo di Betto Bardi
leo              enabled                                      Leo Zavich
leonardo         enabled   leonardo@leonardo-workshop.org     Leonardo da Vinci
...

$ mpuser get Leonardo
name                  leonardo
givenName             Leonardo
familyName            da Vinci
fullName              Leonardo da Vinci
emailAddress          leonardo@leonardo-workshop.org
telephoneNumber       +39 6 8687797
title
personalNumber        1
administrativeStatus  enabled
lifecycleState        (not set: active)
effectiveStatus       enabled
oid                   6054d4f2-c245-453e-991f-024c0ea398f1
```

```bash
mpuser update leonardo --set emailAddress=leo@example.com --set title=Painter
mpuser update leonardo --set administrativeStatus=disabled
mpuser update leonardo --set administrativeStatus=     # remove the override; validity and lifecycle decide again
```

`update` prints `"before" -> "after"` for each requested attribute, where "after" is what midPoint
stored, read back after the change. A stored value that differs from the requested one is marked
`(differs from the requested value)`. A strong mapping in the object template may override the
requested value (a normal mapping yields to an explicit change), and an approval policy rule may
suspend the operation. midPoint still answers HTTP 204 then, and the change waits in an approval case.
Values that midPoint changed on its own, such as a `fullName` computed by the template or the
`effectiveStatus`, are printed too, marked `(not requested)`.

Exit codes: `0` success, `1` error, `2` invalid command line, `3` user not found, `4` wrong
credentials or not authorized, `5` midPoint completed the operation only in part (HTTP 250).

## midPoint account

The CLI acts as the administrator who logs in, so midPoint enforces that person's authorizations. A
superuser can do everything. A delegated administrator needs:
- the REST service authorizations `authorization-rest-3#searchObjects` and `#modifyObject`, which are
  "necessary, but not sufficient";
- the model authorizations `authorization-model-3#read` on users, and `#modify` limited to the nine
  items, in the request and the execution phase;
- in the execution phase also `#modify` on what mappings change as a result: user items computed by
  the object template, and the user's accounts (`ShadowType` with an `owner` selector); see
  [Authorization configuration](https://docs.evolveum.com/midpoint/reference/support-4.11/security/authorization/configuration/).

midPoint removes the items a user may not read from search results, so an empty value may also mean
"not readable". A missing authorization is HTTP 403 (exit 4).

## Code structure

Three packages; dependencies point towards the domain package `user`:

| Package | Contents | Depends on |
|---------|----------|------------|
| `user` | The domain: `User`, `UserAttribute`, `SearchResult`, the `UserDirectory` interface, `ProblemListener` with `Problem`, exceptions | plain Java only |
| `midpoint` | `MidpointUserDirectory` implements `UserDirectory` over REST: `UserQuery` (the search query: MQL filter and paging), `UserJson` (JSON ↔ `User`, item deltas), `MidpointRestClient` (HTTP, authentication, status codes) | `user`, Jackson |
| `cli` | `MidpointCli` (options, credentials, wiring), `UserCommand` and one subclass per command, `UserDirectoryFactory`, `UserPrinter`, `ProblemReport`, `ExitCode` | `user`, picocli; `midpoint` only in `main` |

The domain speaks midPoint's vocabulary on purpose (OID, `administrativeStatus`, `effectiveStatus`):
the boundary hides the protocol (REST, JSON, MQL), not the vendor.

How the SOLID principles show:
- **Single responsibility:** each class has one reason to change: `UserQuery` when the search changes,
  `UserJson` when midPoint's JSON changes, `MidpointRestClient` when the HTTP exchange changes,
  `UserPrinter` when the output changes, and `MidpointCli` when the options or the wiring change.
- **Open/closed:** a new command is a new `UserCommand` subclass plus one entry in `subcommands`. A new
  single-valued attribute is a new `UserAttribute` constant; the exhaustive `switch` in `UserJson` then
  fails to compile until the constant has its midPoint item path.
- **Liskov substitution:** any `UserDirectory` that keeps the contract works with the commands. The
  contract: `get` throws `UserNotFound`, and an empty value removes the attribute. `UpdateCommandTest`
  substitutes an in-memory one.
- **Interface segregation:** `UserDirectory` offers only the three operations the commands use, not
  generic midPoint CRUD, and `ProblemListener` has one method.
- **Dependency inversion:** the commands depend on `UserDirectory`, never on REST, JSON or MQL; only
  `main` chooses `MidpointUserDirectory`. The commands get it through `UserDirectoryFactory`, so the
  directory and the password prompt are created only when a command runs (`--help` asks for nothing),
  and a test passes an in-memory one. HTTP 240 and 250 can come back from any call, including the
  read-back search. They reach the CLI as a domain `Problem` through `ProblemListener`, which the CLI
  implements, so the commands' return types stay free of warnings.

## Design decisions

| Decision | Why | Alternatives |
|----------|-----|--------------|
| Java 25 | The current LTS. It is also what midPoint 4.11 [recommends](https://docs.evolveum.com/midpoint/get-started/install/system-requirements/#java-requirements) for the server | Java 21 |
| picocli subcommands | Scriptable, generated help and validation (e.g. unknown attribute names) | Interactive menu, Spring Shell |
| JDK `HttpClient` + Jackson tree model | No framework for three calls; reading only the needed items does not break across midPoint versions | midPoint Java client library (partial, JAXB-based), Spring `RestClient` |
| Free-text search: `contains` over `name`, `fullName` (`[polyStringNorm]`) and `emailAddress` (`[stringIgnoreCase]`) | One request, ignores case (and diacritics in names), works on every installation | `. fullText` (indexed, but full-text search is disabled by default), one option per attribute, raw MQL `--query` |
| A user is found by search, also by OID (`. inOid (...)`); the name match is `=[polyStringNorm]` | REST addresses objects only by OID, so a username needs a search anyway; one code path then serves both. On HTTP 240/250 search still returns the objects, while `GET /users/{oid}` returns an OperationResult instead. The normalized name is unique in midPoint, so the match is case-insensitive yet unambiguous | `GET /users/{oid}` |
| `search --limit` from 1 to 1000, default 50; one user more is requested to tell "more users match" | A bounded request for midPoint and for the terminal; a lookup tool needs no paging | Paging with `--offset` |
| User input is always quoted in MQL | `search 'x" or name startsWith "'` finds nothing instead of everything (checked on the demo) | String concatenation |
| One `PATCH` with a `replace` delta per attribute, through the model (no `raw` option) | Sends only what changes: one model operation in which midPoint applies its mappings, policy rules and authorizations, and no lost update of other attributes | `PUT` of the whole object; `ninja`, which "bypasses the model component" (no authorizations, no audit) |
| The result is read back after `update` | A strong mapping may override a value, and an approval may suspend the change | Trust the values sent |
| `administrativeStatus` is presented as an override | In midPoint it overrides the validity dates and is usually unset. `effectiveStatus` is what is in force: it combines `administrativeStatus`, validity and `lifecycleState` (by default a state other than active or deprecated wins; no state means active) | Plain enabled/disabled field |
| HTTP 240 → warning, exit 0; HTTP 250 → warning, exit 5 | midPoint documents both as success with a problem: 240 = an error midPoint fixed, 250 = only some changes were executed | Hard error (loses data), plain success (hides failed provisioning) |
| Password from `MIDPOINT_PASSWORD` or a prompt without echo; Basic auth sent preemptively; redirects not followed | No password in the process list, and with the prompt none in shell history either; one request instead of two; credentials never go to another host. A redirect is reported with its target (usually a `--url` without `/midpoint`) | `--password VALUE` |
| 10 s connect timeout, no request timeout | An unreachable host fails fast. An update that provisions to target systems may be slow, and a timeout would report a failure for a change midPoint still completes | A request timeout |
| Kept small: no confirmation, `--dry-run`, JSON output or paging | Not needed for the task; each is a small addition | |

## Testing

- `MidpointCliTest` (4 tests, one parameterized) runs the CLI against WireMock stubs that use the
  demo's response shapes: the search filter, its quoting and paging, the PATCH body, the before/after
  output, and how HTTP 250, 401, 403, 409 and 500 become exit codes and messages.
- `UpdateCommandTest` (2 tests) runs `update` with an in-memory `UserDirectory` that changes values the
  way strong mappings do. A value stored differently and a value midPoint recomputed are both shown;
  an unknown user gives exit 3, and nothing is updated.
- `search` and `get` were also run against the demo, with read requests only (the demo is shared).
- `update` could not be tried on the demo on a user of its own: creating any user there fails with
  HTTP 400. The demo's *Default User Template* computes `fullName` with a Groovy-style script that
  names no language, and in 4.11.0 "MEL replaced Groovy as the default scripting language". With
  that template on the local midPoint, `update` works for users that have a `fullName` (all 34 demo
  users do). Only removing `fullName` fails: midPoint rejects the whole change with HTTP 400, and the
  CLI reports it with exit 1.
- `update` was run against a local midPoint 4.11.0 in Docker (the same version and revision as the
  demo, from Evolveum's official docker-compose) on a test user created for it:
  - several attributes in one PATCH;
  - an empty value removes it;
  - `administrativeStatus=disabled` makes `effectiveStatus` disabled, and removing the override makes it enabled again;
  - rename, lookup by OID and case-insensitively by name, non-ASCII values;
  - error paths: an unknown user (exit 3), a wrong password (exit 4), a `--url` without `/midpoint`
    (the redirect is reported), an unreachable host, and `--limit 0` (exit 2).
- midPoint itself rejects invalid values with readable messages, so the CLI does not duplicate the checks:
  - `administrativeStatus=disable` → HTTP 500 "Cannot find enum value for string 'disable'";
  - an empty `name` → HTTP 500 "No name in the new object";
  - an existing name → HTTP 409 "Found conflicting existing object". midPoint also answers 409 for a policy
    violation (for example, an enforced separation of duties) and for a concurrency conflict.

## Sources

midPoint 4.11 documentation, `{4.11}` = https://docs.evolveum.com/midpoint/reference/support-4.11:
- HTTP outcomes of the REST API (200, 240, 250): {4.11}/interfaces/rest/concepts/methods-http-and-outcome/
- REST authorizations: {4.11}/security/authorization/service/
- Authorization configuration (request and execution phase): {4.11}/security/authorization/configuration/
- Activation (administrative status, validity, effective status): {4.11}/concepts/activation/
- midPoint Query Language: {4.11}/concepts/query/midpoint-query-language/
- Ninja: {4.11}/deployment/ninja/
- Release notes 4.11.0 (MEL as the default script language): https://docs.evolveum.com/midpoint/release/4.11.0/
