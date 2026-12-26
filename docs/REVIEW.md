# Project Review Fixes

Reviewed the full repository after Stages 1–50.

Fixed:
- AnimatedSoldier.java missing imports (AnimatableInstanceCache, AzureLibUtil) and cache field

Known intentional stubs (not bugs):
- BlockRegistry.java is a partial example; replace with full output from tools/generate_full_registry.py
- Many entity classes are skeletons pending AzureLib model conversion
- Structure and quest content are notes pending FTB Quests / data gen

No structural errors found in registration pipelines, dependency declarations, or generator tools.

Status: reviewed and fixed.
