# Task → track map

One **session** = one **track**. **TEST** tasks never edit `src/main/**`. **IMPL** tasks enable/disable tests from paired TEST tasks.

| ID | Track | ID | Track | ID | Track |
|----|-------|----|-------|----|-------|
| T001 | INFRA | T036 | IMPL | T071 | IMPL |
| T002 | INFRA | T037 | IMPL | T072 | IMPL |
| T003 | INFRA | T038 | IMPL | T073 | IMPL |
| T004 | INFRA | T039 | IMPL | T074 | DOC |
| T005 | INFRA | T040 | IMPL | T075 | VERIFY |
| T006 | INFRA | T041 | VERIFY | T076 | TEST |
| T007 | INFRA | T042 | TEST | T077 | TEST |
| T008 | INFRA | T043 | TEST | T078 | TEST |
| T009 | INFRA | T044 | TEST | T079 | TEST |
| T010 | INFRA | T045 | TEST | T080 | IMPL |
| T011 | INFRA | T046 | IMPL | T081 | TEST |
| T012 | INFRA | T047 | IMPL | T082 | INFRA |
| T013 | INFRA | T048 | IMPL | T083 | INFRA |
| T014 | INFRA | T049 | VERIFY | T084 | INFRA |
| T015 | INFRA | T050 | DOC | T085 | DOC |
| T016 | INFRA | T051 | DOC | T086 | GATE |
| T017 | INFRA | T052 | DOC | T087 | IMPL |
| T018 | IMPL | T053 | IMPL | T088 | TEST |
| T019 | IMPL | T054 | DOC | T089 | TEST |
| T020 | IMPL | T055 | IMPL | T090 | TEST |
| T021 | IMPL | T056 | VERIFY | T091 | TEST |
| T022 | IMPL | T057 | DOC | T092 | TEST |
| T023 | TEST | T058 | IMPL | T093 | TEST |
| T024 | TEST | T059 | VERIFY | T094 | TEST |
| T025 | TEST | T060 | VERIFY | T095 | TEST |
| T026 | TEST | T061 | IMPL | T096 | TEST |
| T027 | TEST | T062 | TEST | T098 | DOC |
| T028 | TEST | T063 | TEST | T099 | INFRA |
| T029 | TEST | T064 | IMPL | T100 | IMPL |
| T030 | TEST | T065 | IMPL | T101 | TEST |
| T031 | TEST | T066 | IMPL | T102 | IMPL |
| T032 | TEST | T067 | VERIFY | T103 | TEST |
| T033 | IMPL | T068 | VERIFY | T104 | DOC |
| T034 | IMPL | T069 | TEST | T105 | IMPL |
| T035 | IMPL | T070 | TEST | T106 | IMPL |
| | | | | T107 | IMPL |
| | | | | T108 | IMPL |
| | | | | T109 | IMPL |
| | | | | T110 | IMPL |
| | | | | T111 | TEST |
| | | | | T112 | TEST |
| | | | | T113 | TEST |
| | | | | T114 | TEST |
| | | | | T115 | GATE |

**T098**: DOC — complete in repo (`[x]` in tasks.md).

## Skill / eligibility TEST cluster

| ID | SK ref |
|----|--------|
| T112, T024 | SK-01, SK-02 unit |
| T025 | SK-08 seed |
| T026, T032, T077, T078 | SK-04, SK-07, US1 edges |
| T113 | SK-03 book reject |
| T042, T043, T114 | SK-05, SK-06 availability |

Detail: [skill-test-coverage.md](./skill-test-coverage.md).

## TEST → IMPL pairs (strict order)

| After TEST (green or `@Disabled`) | IMPL session |
|-----------------------------------|--------------|
| T088 | T106 |
| T089 | T107 |
| T111 | T087 |
| T094 | T108 |
| T095 | T109 |
| T096 | T110 |
| T100 | T101 (unit) |
| T101 | T105 → T102; then **T103** (IT) |