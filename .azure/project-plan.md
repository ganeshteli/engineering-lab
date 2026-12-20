# Engineering Lab Project Plan

## Status

Approved by the user on 2026-12-20. The repository's `prompt.md` is the authoritative detailed specification.

## Goal

Build a production-ready modular monolith that runs as one Java 25 executable Spring Boot JAR on Ubuntu and Termux/Android ARM64 with a 300 MiB heap. The application is private and served on localhost behind Cloudflare Tunnel/Access.

## Architecture

- Parent Maven project `engineering-lab` manages Java 25, Spring Boot, and shared dependency versions.
- `lab-core` provides the shared Thymeleaf layout, extensible module navigation, responsive HTMX-based UI, global error handling, and home/system diagnostics.
- `lab-gallery` provides read-only browsing of a configurable Syncthing media directory, safe nested paths, disk-backed serialized thumbnail generation, streamed downloads, and HTTP range video playback.
- `lab-app` composes the modules into the sole executable `target/engineering-lab.jar`, contains the Spring Boot entry point and configuration profiles, and applies low-memory Tomcat settings.

## Requirements

- Use pure-Java runtime dependencies only; avoid JNI/native libraries that require glibc.
- Show JVM heap, uptime, processor count, and storage disk space on the home/system page, with HTMX refresh.
- Browse folders, images, videos, and other files with breadcrumbs and HTMX partial navigation.
- Prevent path traversal and symlink escapes for every media endpoint.
- Generate 320px JPEG thumbnails into a configurable external cache using a single-threaded decode path and a cache key based on relative path, modified time, and size.
- Serve images lazily, stream downloads without loading full files into memory, and support browser seeking for video via HTTP Range requests.
- Provide dev/prod configuration, Termux start/boot scripts, laptop deployment script, and concise local build/run/deployment documentation.

## Configuration and delivery

- `dev`: `./sample-media`, `./.thumbs`, Thymeleaf cache disabled.
- `prod`: `/storage/emulated/0/syncthing`, `${user.home}/apps/thumbs`, Thymeleaf cache enabled.
- Bind to port 8080 and use the specified low-memory Tomcat limits.
- Deliver a single fat JAR and scripts to build, copy atomically over SSH, restart under tmux, and check `/health`.

## Validation

- Run `mvn clean package -DskipTests`.
- Check that the dev Spring Boot launch command and documented deploy flow target the generated JAR and configured endpoints.
