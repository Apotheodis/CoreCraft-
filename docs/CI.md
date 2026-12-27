# GitLab CI

The pipeline runs the Python Bedrock importer unit tests, then builds Forge 1.20.1 and NeoForge 1.21.1, including the existing NeoForge headless server smoke test.

## Validation

The `test-importer` job runs the importer unit suite with `python -m unittest discover -s tools -p 'test_*.py' -v` before either loader build.

## Dependency JARs
The following must be present in `forge-1.20.1/libs/` for the build to succeed:
- azurelib-neo-1.20.1-3.2.16.jar
- fancytabsections-7.0-FORGE-1.20.1.jar
- ftb-quests-forge-2001.4.22.jar

These binaries are not committed by default (size + best practice).

## To include them in CI
Option 1 (local):
```bash
./tools/setup_libs.sh /path/to/jars
git add forge-1.20.1/libs/*.jar
git commit -m "Add dependency JARs for CI"
git push
```

Option 2: Use GitLab CI secure files or a variable that downloads them in before_script.

Once the JARs are in the repo or supplied to the runner, the pipeline will produce the mod JAR as an artifact.
