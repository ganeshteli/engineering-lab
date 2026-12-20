# Integration hand-off checklist

- Backend module: `lab-app`; build: `mvn -pl lab-app -am package -DskipTests`; run: `java -Dspring.profiles.active=dev -jar lab-app/target/engineering-lab.jar`; port `8080`; health `GET /health`.
- Frontend: Thymeleaf templates/resources are in `lab-core/src/main/resources/templates`, `lab-core/src/main/resources/static`, and `lab-gallery/src/main/resources`; build: `mvn -pl lab-app -am package`; no separate dev server or frontend package manager; UI uses server-rendered views and HTMX.
- API seam: no client-side API client or mock data exists. Controllers call the filesystem service directly. No `src/api/mockClient.ts`, `src/mocks/`, `src/api/previewState.ts`, or mock-state switcher files exist to delete.
- Routes: `GET /`, `GET /system`, `GET /system/status`, `GET /health`, `GET /gallery?path=...`, `GET /gallery/thumb?path=...`, `GET /gallery/view?path=...`, `GET /gallery/download?path=...`, and `GET /gallery/video?path=...` (Range requests supported).
- Database: none. Local filesystem only; no migration tool/directory and no connection environment variables. Do not add a database or seed data.
- Shared types: none; single-language Java modules share interfaces in `lab-core`.
- Services: Essential — Spring Boot backend, Thymeleaf/HTMX web UI, local Syncthing media directory and external thumbnail cache. Enhancement — none in this plan.
