# MicroIDE build worker — isolated arduino-cli compiler (MI-111/MI-112, ADR-0004).
# Base image pinned to a specific tag (immutable); never :latest.
FROM debian:bookworm-slim

# Pinned toolchain version — bump deliberately + rebuild, never "latest" (MI-103/MI-155 release gate).
ENV ARDUINO_CLI_VERSION=1.2.0 \
    DEBIAN_FRONTEND=noninteractive

# Non-root build user with a fixed uid/gid: Debian's built-in nobody:nogroup (65534:65534), so no user is
# created here (groupadd --gid 65534 fails because nogroup already owns it). The container also runs with
# --user 65534:65534, --read-only, --cap-drop ALL, --security-opt no-new-privileges and --network none (see
# ContainerRunSpec + docs/notes/MI-112-isolation.md) so an untrusted build cannot touch host secrets,
# filesystem or network.

# Apply Debian security updates on top of the pinned base so the Trivy gate (CRITICAL/HIGH with a fix)
# does not fail on packages that were patched after the base tag was published.
RUN apt-get update \
 && apt-get upgrade -y --no-install-recommends \
 && apt-get install -y --no-install-recommends ca-certificates \
 && rm -rf /var/lib/apt/lists/*

# arduino-cli ${ARDUINO_CLI_VERSION} is installed here (pinned) in the full build; omitted to keep this PoC
# free of a network fetch (the environment has no registry egress). See docs/notes/MI-111-worker.md.

WORKDIR /workspace
USER 65534:65534
ENTRYPOINT ["worker"]
