# Stage 45 — Release Readiness

Phase 5 progress:
- Data gen auto-models for all blocks
- Packaging notes
- Client testing checklist
- Balance notes
- FTB Quests as the quest system
- All dependency JARs documented in libs/

**To produce a build:**
1. Run `./tools/setup_libs.sh /path/to/jars`
2. Run the full registry generator
3. `./gradlew build` in both loader folders

The mod is structurally ready for content filling and dual-loader release.

Status: Phase 5 underway, release path clear.
