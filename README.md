# Engineering Lab

A Java 25 modular monolith packaged as one Spring Boot JAR. It provides device health information and a private, read-only media browser for Ubuntu and Termux. Media stays in its configured directory; thumbnail JPEGs are cached separately. Spring MVC streams downloads and supports byte-range video playback.

## Requirements

- OpenJDK 25 and Maven 3.9+
- For Termux deployment: Termux OpenJDK 25, `openssh`, `tmux`, `curl`, Termux:API (for battery telemetry), and Termux:Boot (optional)
- Pure-Java runtime dependencies only; no database, native image library, or Node/npm build

## Local development

Place optional photos/videos/files under `sample-media/`. From the project root:

```sh
set -a
. ./.env
set +a
mvn -pl lab-app -am package -DskipTests
java -Dspring.profiles.active=dev -jar lab-app/target/engineering-lab.jar
```

Copy `.env.example` to `.env` and fill in every placeholder before starting the application. The environment file must contain the server address/port, gallery and thumbnail directories, owner username and BCrypt password hash, remember-me key, and Termux runtime values. `.env` is gitignored; `.env.example` contains placeholders only.

Then export the file before Maven or Java runs:

```sh
set -a
. ./.env
set +a
java -Dspring.profiles.active=dev -jar lab-app/target/engineering-lab.jar
```

The landing page and health/login/static routes are public. Gallery and device-health routes require login.

The equivalent Spring Boot run goal (after the reactor modules have been installed) is:

```sh
mvn -pl lab-app spring-boot:run -Dspring-boot.run.profiles=dev
```

Health probe: `curl -i "http://${SERVER_ADDRESS}:${SERVER_PORT}/health"` (JSON `{"status":"UP"}`). The device-health dashboard reports JVM heap, system available/total RAM, uptime, available processors, storage free space, and Termux battery status including current and charge-counter readings when supported. Warning/Critical card alerts cover JVM heap usage (75%/90%), available RAM (15%/10%), storage free (15%/5%), battery level (20%/10%), battery temperature (40°C/45°C), unhealthy battery status, and recent filtered system/app log signals. Configure numeric limits with the `DEVICE_HEALTH_*` variables in `.env`.

Log checks run in the background every five minutes (first check about 10 seconds after startup); dashboard refreshes only read the cached result. Matching error/crash lines from Android `logcat` and the active Termux `tmux` scrollback are saved as JSONL records with timestamp, source, category, and a bounded line excerpt. At most 100 matching events per source are archived per scan; the dashboard reports if that safety limit is reached. Unmatched lines and full log dumps are not saved. By default, the archive is stored under `$APP_HOME/device-health-audit`, retained for 30 days, and capped at 5 MiB; older segments are removed to stay within the cap. Override these defaults with `DEVICE_HEALTH_AUDIT_DIR`, `DEVICE_HEALTH_AUDIT_INITIAL_DELAY_MS`, `DEVICE_HEALTH_AUDIT_SCAN_INTERVAL_MS`, `DEVICE_HEALTH_AUDIT_RETENTION_DAYS`, and `DEVICE_HEALTH_AUDIT_MAX_SIZE_BYTES` in `.env`. Android kernel messages may be inaccessible on some devices, and circular log buffers overwrite old entries before a scheduled check. This is diagnostic evidence, not a prediction of hardware failure. Generic flash-wear counters are not exposed by this device. RAM is read from `/proc/meminfo` and needs no additional phone setup. Battery telemetry requires installing the Termux:API Android companion app from the same source as Termux, plus `pkg install termux-api`; grant its battery permission when prompted. Battery temperature is not CPU temperature. Battery current is instantaneous and its sign may vary by device.

## Termux deployment

On the phone, install Java 25, OpenSSH, tmux, and curl; start `sshd`, note the phone's LAN address, and prepare the app directory:

```sh
pkg install openjdk-25 openssh tmux curl termux-api
mkdir -p "$APP_HOME"
```

Copy `.env.example` to `.env` and fill every placeholder with actual environment-specific values. `.env` is gitignored. Generate the BCrypt hash with:

```sh
python3 -c 'import bcrypt, getpass; print(bcrypt.hashpw(getpass.getpass().encode(), bcrypt.gensalt(rounds=10)).decode())'
```

Then run one-command deployment from the Ubuntu laptop:

```sh
./scripts/deploy.sh
```

The script builds the fat JAR, copies it as `app.jar.new`, atomically renames it to `app.jar`, restarts the `java-app` tmux session, and checks `/health`. The Termux launcher uses a 300 MiB heap and Serial GC:

```sh
cp scripts/start-app.sh "$APP_HOME/start-app.sh"
chmod +x "$APP_HOME/start-app.sh"
"$APP_HOME/start-app.sh"
```

For automatic start after reboot, install Termux:Boot, copy `scripts/termux-boot-start-app.sh` to `~/.termux/boot/start-engineering-lab.sh`, and make it executable. It acquires a wake lock and starts a detached `java-app` tmux session.

The `prod` profile reads `LAB_GALLERY_ROOT` and `LAB_THUMB_CACHE` exclusively from `.env`. Grant Termux storage access (`termux-setup-storage`) and set environment-specific paths. The server binds to `SERVER_ADDRESS` from `.env`; use Cloudflare Tunnel/Access for remote private access rather than exposing the app directly.

## Modules

- `lab-core`: shared Thymeleaf shell, module navigation extension point, health route, and error handling
- `lab-security`: owner form login, BCrypt credentials, remember-me, rate limiting, and HTMX-safe session handling
- `lab-gallery`: path-safe file browser, serialized subsampled JPEG thumbnail generation, downloads, image preview, and range-aware video endpoint
- `device-health`: authenticated JVM/storage dashboard and optional Termux battery telemetry; device start/stop scheduling is planned but not implemented
- `lab-app`: Spring Boot entry point, profiles, low-memory Tomcat settings, and the sole executable `lab-app/target/engineering-lab.jar`

Runtime routes: public `GET /`, `GET /login`, and `GET /health`; protected `GET /device-health` and `/device-health/status` (legacy aliases `/system` and `/system/status`), `GET /gallery?path=...`, `GET /gallery/thumb?path=...`, `GET /gallery/view?path=...`, `GET /gallery/download?path=...`, and `GET /gallery/video?path=...` (supports `Range`).
