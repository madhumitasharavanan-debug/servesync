# SERVESYNC – Cooperative Gig Services Platform
Java 17 · Spring Boot 3 · MySQL · HTML/CSS/JS (served by Spring Boot)
Core innovation: **Trust-Based Smart Worker Matching**

## Run it
1. Install JDK 17, Maven (or open the folder in VS Code with the Java extensions) and MySQL Server.
2. Edit `src/main/resources/application.properties` and set your MySQL username/password.
   The `servesync` database is created automatically (or create it in MySQL Workbench: `CREATE DATABASE servesync;`).
3. Start: `mvn spring-boot:run`
4. Open **http://localhost:8080**

Demo accounts (seeded when `servesync.seed-demo=true`):
| Role | Login | Password |
|---|---|---|
| Customer | 9000000001 | customer123 |
| Workers | 9100000001 (Electrician, rated), 9100000002 (Electrician, NEW), 9100000003 (Plumber), 9100000004 (Cleaner), 9100000005 (Carpenter, PENDING) | worker123 |
| Admin | admin | admin123 |

## Demo flow (plan section 21)
Customer: New request -> Electrician, location `Erode`, morning -> ranked workers with score breakdown -> Book.
Worker (9100000001): My jobs -> Accept -> Start job -> Complete job.
Customer: My bookings -> Confirm job is complete -> Rate this service -> reliability is recalculated.
Admin: Overview shows statistics and opportunity distribution; Workers tab verifies/rejects.

## How the plan maps to the code
| Plan item | Where |
|---|---|
| Worker/Customer/Admin, PENDING -> VERIFIED/REJECTED | `AuthController`, `AdminController`, `Worker` |
| Service request + unique ID (`SR-XXXXXXXX`) | `RequestController`, `ServiceRequest` |
| Eligibility filtering, Match Score, ranking | `matching/MatchingService` |
| Reliability Score (30/30/20/10/10) | `service/ReliabilityService` |
| New Worker Opportunity Rule | `MatchingService` (NOT RATED YET, no artificial 100; every Nth request) |
| Accept / reject / reallocation | `BookingService.respond`, `reallocate` |
| Booking, tracking, completion timestamps, on-time | `BookingService` |
| Feedback + reliability update | `BookingService.feedback` -> `ReliabilityService.recalculate` |
| Payment status PENDING/PAID | `Booking.paymentStatus` |
| Admin dashboard, opportunity monitoring | `AdminController.dashboard` |
| Configurable weights | `application.properties` (`servesync.*`) |

## Notes
- Distance is area-based: exact area = 100, partial = 70, no match = not eligible. Swap in GPS distance later inside `MatchingService.distanceScore`.
- Auth uses BCrypt hashes and in-memory bearer tokens (prototype). Add Spring Security/JWT later.
- Scheduled completion = end of the chosen slot (morning 12:00, afternoon 16:00, evening 20:00).

## Test checklist (plan section 22)
New worker registration -> PENDING, reliability NOT RATED YET · admin verify/reject · request with wrong skill/area/time -> no worker ·
existing worker (Ravi) shows a Match Score with reliability · new worker (Karthik) shows "not rated yet" and an opportunity slot on every 4th request ·
worker reject -> next ranked worker gets the booking · completion stores timestamp · confirmation -> COMPLETED · feedback -> reliability changes · dashboard updates.
