# User flows, business case, and task traceability

**Purpose**: Confirm [tasks.md](./tasks.md) follows real dealership booking journeys and Keyloop Scenario A. **Implementation order** may differ from **runtime order** where noted.

**Full flow + edge-case catalog**: [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md) (F0–F9, cross-cutting index A–I, quickstart map, diagrams).

**Implement vs test (multi-agent)**: Runtime flows (F0–F9) unchanged. **Smallest delivery unit** = [business-slices.md](./business-slices.md) (**Sxx**). Example: **F2-16 double-book** = slice **S23** → **T029** TEST → **T035,T036** IMPL. Full **F2 book** = slices **S20–S27** then **S28** (T041).

---

## Business case (why this exists)

| Actor | Pain today | Outcome |
|-------|------------|---------|
| **Customer** | Phone/email to book; unclear if tech + bay are free for full job duration | Self-serve slot search and confirmed appointment with both resources assigned |
| **Dealership** | Double-booking bays or unqualified tech on a job | Single system enforces skills, bay type, and interval overlap under concurrency |
| **Integrator (Keyloop assessment)** | Need provable API + persistence + tests | REST + OpenAPI + automated concurrency and availability rules |

**Scenario A (mandatory)**: book with dual-resource check + persistence. **P4 (product)**: customer changes plans — **cancel** or **reschedule** without losing audit history.

---

## Primary journey — Book a service (US1 + US2, P1)

Runtime order (what the customer/integration does):

```text
0. (Optional) GET dealership + service-types     → FR-021/022 (T087–T088)
1. (Optional) GET availability range/check         → US2
2. POST book with chosen startTime                 → US1  (re-validates; stale check from step 1 can 409)
3. Receive 201 with customer, vehicle, tech, bay   → US1
```

| Step | Business rule | Spec | Tasks |
|------|---------------|------|-------|
| Platform boots, seed data | Demo dealership, skills, bays | FR-013, seed | T001–T011, T025 |
| Eligibility + overlap rules exist | Same rules for check and book | FR-003–005, FR-010a | T018–T020, T024 |
| Anonymous / JWT | Customer on appointment | FR-006a, FR-011a | T022, T028, T033 |
| Slot list / single check | Full duration + pair | FR-010, FR-010b | T042–T048, T049 |
| Auto- or explicit assign | Tie-break / together-or-neither | FR-001a–c | T032, T034, T027, **T078** |
| Transactional book | Locks + overlap + insert | FR-007–009 | T029, T036, T035, **T079** |
| Idempotent retry | Integrator safety | grill Q7 | T030–T031, T037, **T080** |
| Stable errors | 409, 400, 401 | FR-011, SC-005 | T021, T027, **T076** |
| Observability | Conflict counter | plan P-1 | T040, **T081** |
| Adjacent appointments | Touching intervals OK | Edge cases | T023, **T077** |

**Implementation order in tasks.md**: Phases **1 → 2 → 3 (US1) → 4 (US2)**. That is **intentional** (MVP = book without depending on GET availability). **Keyloop demo script** (quickstart 1–3) assumes **US2 before book** — complete Phase 4 before external “browse then book” demo, or document book-only MVP first.

| Checkpoint | Tasks | Quickstart |
|------------|-------|------------|
| MVP (book only) | Through **T041** (+ **T086** gate before T026) | 2, 4–5, 7 |
| Full Scenario A journey | Through **T049** | 1–3, 6 |
| Quality + CI | **T076–T084** | — |
| Catalog browse | **T087–T088** | optional 10 |
| Product P4 complete | **T075** + **T090–T094** | 8–9 |

---

## Secondary journey — Submit assessment (US3, P1–P2)

| Step | Business need | Tasks |
|------|---------------|-------|
| Reviewer clones and runs tests | Keyloop Part 2 | T050, T056, **T083** |
| API discoverable | OpenAPI / cURL | T053, T054, T007, **T084** |
| Design explained | SDD | T052 (**cancel policies**, lock timeout, gateway doc ref **T098**) |
| AI + optional video | FR-016, deliverable | T051, T057 |
| List own appointments | FR-023 | **T089** |

---

## P4 journey — Cancel (US6)

Runtime order:

```text
Book (US1) → GET appointment (optional) → POST cancel → slot free for US2/US1 again
```

| Step | Business rule | Tasks |
|------|---------------|-------|
| Only CONFIRMED cancellable | State machine | T064, T067 (schema in T009) |
| Same ownership as book | FR-018a | T063, T064, **T090** (403 cross-customer) |
| Idempotent second cancel | US6 #3 | **T090** (200), **T094** (optional header) |
| Slot released | SC-007 | T062 |
| API | FR-018 | T065–T066 |
| Concurrent cancel vs book | — | **T093** |

**Depends on**: US1 green (**T041** minimum); Keyloop gate optional at **T056**.

---

## P4 journey — Reschedule (US7)

Runtime order:

```text
Book → POST reschedule (new startTime, optional pair) → same id, new interval
      → on conflict: 409, row unchanged (FR-019a)
```

| Step | Business rule | Tasks |
|------|---------------|-------|
| Re-validate like new book | FR-019, FR-010a | T071 (SchedulingPolicy + locks) |
| Exclude self from overlap | Avoid false conflict | T071 |
| Ownership | FR-006a | T071 (reuse **CustomerResolver**) |
| Validation | FR-001c | T070 |
| Concurrency | SC-008 | T070, **T092** |
| CANCELLED row | US7 #4 | **T091** |

**Depends on**: US1; **recommended after US6** (cancel is simpler; shared controller ownership).

---

## Traceability summary

| User story | Priority | Task IDs | Gating Keyloop? |
|------------|----------|----------|-----------------|
| Setup / foundation | P0 | T001–T025 | Yes (implicit) |
| US1 Book | P1 | T026–T041, **T077–T078**, T079–T080 (post-US1 platform) | Yes |
| US2 Availability | P1 | T042–T049, **T099–T103** (hours + turnover) | Yes (Scenario A #2) |
| US3 Deliverables | P1–P3 | T050–T057, **T083–T089** | Yes |
| Polish | P2–P3 | T058–T061, **T085–T086** | No |
| US6 Cancel | P4 | T062–T068, **T090–T094** | No |
| US7 Reschedule | P4 | T069–T075, **T091–T092** | No |
| US4 OAuth | P3 backlog | **T095** | No |
| US5 Admin | P5 backlog | **T096** | No |
| Platform | P2–P3 | **T082–T084**, **T098** | No |

---

## Gaps addressed (register closed)

Former “not in tasks” items now map as follows:

| Former gap | Resolution |
|------------|------------|
| SC-005 dedicated IT | **T076** `ProblemDetailsIT` |
| Adjacent booking IT | **T077** |
| Skill eligibility (FR-003) | **T112**, **T113**, **T024**, **T114** — [skill-test-coverage.md](./skill-test-coverage.md) |
| Bay/dealership validation IT | **T078**, **T027** |
| Lock timeout IT | **T079** |
| Idempotency purge | **T080** |
| NFR observability | **T081** + T052 |
| Compose app service | **T082** |
| CI pipeline | **T083** |
| OpenAPI in CI | **T084** |
| Checklist gate | **T086** (before T026) |
| tasks-board drift | **T085** + regenerated board |
| GET dealership / service-types / list appointments | **T087–T089**, OpenAPI, FR-021–023 |
| Cancel policy (200 / 403) | Spec pinned; **T090** |
| Reschedule CANCELLED | Spec **409**; **T091** |
| Concurrent reschedule + book | **T092** |
| Concurrent cancel + book | **T093** |
| Cancel Idempotency-Key | FR-018b; **T094** |
| US4 OAuth/PKCE | **T095** |
| US5 admin CRUD | **T096** |
| Turnover buffer | **T102** (FR-025) |
| Gateway rate limit | **T098** |

### Still intentionally out of scope (no tasks)

Waitlists, payments, DMS, parts, reminders, **admin UI**, **frontend**, shop-floor statuses beyond `CONFIRMED` \| `CANCELLED`, mandated microservices topology, video production (except **T057** outline).

### Process / repo (not feature tasks)

Gradle implementation (**T001+**), archify HTML exports, constitution — tracked only via normal dev workflow.

---

## Review checklist

- [ ] Every quickstart scenario 1–10 maps to at least one IT or manual step in tasks (see [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md))
- [ ] No book task duplicates availability rules outside **SchedulingPolicy**
- [ ] Cancel/reschedule ownership matches US1 acceptance scenarios 11–12
- [ ] **T086** checklist gate completed before US1 tests land