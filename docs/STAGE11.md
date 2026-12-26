# Stage 11 — Full Generator + Portal Skeleton

- [x] tools/generate_full_registry.py — emits complete BlockRegistry.java for all 657 blocks
- [x] PortalSystem.java skeleton (event-based rewrite of the script portal logic)

Usage:
python tools/generate_full_registry.py --bp /path/to/extracted/BP --out forge-1.20.1/src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java

Next (Stage 12):
- Run generator and commit the full BlockRegistry
- Expand PortalSystem with actual particle spawning
- Start trading/quest system skeleton
- Entity class examples for soldiers/villagers

Status: continuing autonomously.
