# MicroIDE build worker

Izolyatsiyalangan Arduino CLI build worker ([ADR-0004](../docs/adr/0004-build-worker-isolation.md)).
Implementatsiya MI-111 (Arduino CLI worker PoC) va MI-112 (isolation) task'larida boshlanadi.

Talablar (TAD §9.3): non-root, read-only base image, CPU/memory/PID/disk/vaqt limitlari, default-deny egress,
ephemeral workspace, secret'siz, image digest bilan pin, job tugagach cleanup.
