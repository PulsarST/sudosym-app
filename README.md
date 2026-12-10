# Sudosym for Android

## Backend configuration

Copy `.env.example` to `.env` in the project root. Set `BACKEND_DEBUG_URL`
and `BACKEND_RELEASE_URL` to the backend URLs for your builds. Use a base URL
with a scheme and host, optionally a port, without a path or credentials.
Use HTTPS for a remote backend. HTTP is permitted only for the host explicitly
configured for that build.

For an emulator using a backend on your development machine, use
`BACKEND_DEBUG_URL=http://localhost:8000` and run `adb reverse tcp:8000 tcp:8000`
for each emulator (use `adb -s <device>` if several are connected). The debug
build defaults to this local URL. Release builds require `BACKEND_RELEASE_URL`.
CI can supply either setting as an environment variable; these take precedence
over `.env`.

`.env` and generated build files are ignored by Git. The backend URL is embedded
in the resulting APK, so this configuration does not hide it from APK recipients.
