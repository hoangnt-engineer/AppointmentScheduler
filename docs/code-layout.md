# Java package layout and naming

**Domain:** `com.appointmentscheduler.scheduling` — bounded context for booking and availability (Clean Architecture).

## Production (`src/main/java`)

| Package | Role | Naming |
|---------|------|--------|
| `config` | App-wide Spring config (security, OpenAPI) | `*Config` |
| `scheduling.domain` | Pure rules, value types | nouns: `IntervalOverlap`, `TechnicianBayPair`, `SlotGrid` |
| `scheduling.application` | Use cases and orchestration | `*Service`, `*Resolver`, `*Command`, `*Policy`, `AutoAssignCatalog`, `ConfirmedResourceSchedule` |
| `scheduling.adapter.in.web` | REST controllers | `*Controller` |
| `scheduling.adapter.in.web.dto` | HTTP request/response shapes | `*Request`, `*Response`, `AvailabilitySlot` |
| `scheduling.adapter.in.web.error` | RFC 7807 handling | `*ExceptionHandler`, `ProblemDetailFactory` |
| `scheduling.adapter.out.persistence` | JPA repositories and writers | `*Repository`, `*Entity`, `BookingIdempotencyWriter` |

**Conventions**

- **Entities (JPA):** `*Entity` in `adapter.out.persistence.entity` — not domain models.
- **Application types:** top-level records/classes (e.g. `BookableSlot`, `BookedAppointment`, `BookAppointmentResult`, `AvailabilityCheckResult`, `BookingIdempotencyContext`) instead of nested types in services. `BookAppointmentResult` carries one serialized JSON body per booking; web layer does not re-serialize.
- **Idempotency:** `IdempotencyPolicy` for constants; persistence via `BookingIdempotencyWriter`, not `*Persistence` in the application layer.
- **Security filter chains:** bean methods name the surface (`schedulingApiSecurity`, `openApiDocsSecurity`).
- **Variables:** prefer full words (`requestFingerprint`, `resourcePair`, `rangeStart`) over abbreviations (`ex` → `exception` in handlers).

## Tests (`src/test/java`)

| Package | Contents |
|---------|----------|
| `support` | `AbstractIntegrationTest`, `DemoIds`, `*TestSupport` |
| `config` | OpenAPI / actuator contract ITs |
| `scheduling.booking` | US1 HTTP ITs |
| `scheduling.availability` | US2 HTTP ITs |
| `scheduling.web` | Cross-cutting HTTP (e.g. `ProblemDetailsIT`) |
| `scheduling.security` | JWT resource-server ITs |
| `scheduling.persistence` | Flyway / JPA smoke ITs |
| `scheduling.application` | Unit tests for application services |
| `scheduling.domain` | Unit tests for domain |

Integration test class names: `*IT` for Spring + Testcontainers; `*Test` for fast unit tests.