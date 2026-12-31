#!/usr/bin/env python3
"""Start the loader's Gradle development server with optional client mods absent.

The profile loads Core Craft, AzureLib, Better Combat, Player Animator, and
Cloth Config. Fancy Tab Sections and FTB Quests are deliberately omitted.
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path


RUNTIME_DEPENDENCIES = {
    "azurelib": "azurelib-*.jar",
    "bettercombat": "bettercombat-*.jar",
    "playeranimator": "player-animation-lib-*.jar",
    "cloth-config": "cloth-config-*.jar",
}
OPTIONAL_MODS_TO_OMIT = ("fancytabsections", "ftbquests")


def collect_runtime_dependencies(libs_dir: Path) -> list[Path]:
    """Resolve exactly one pinned runtime JAR for each required mod."""
    selected: list[Path] = []
    for mod_id, pattern in RUNTIME_DEPENDENCIES.items():
        matches = sorted(path for path in libs_dir.glob(pattern) if path.is_file())
        if len(matches) != 1:
            raise RuntimeError(
                f"Expected exactly one {mod_id} JAR matching {pattern} in {libs_dir}; "
                f"found {len(matches)}: {[path.name for path in matches]}"
            )
        selected.append(matches[0])
    return selected


def prepare_server_directory(run_dir: Path, runtime_jars: list[Path], *, stage_jars: bool = True) -> Path:
    """Stage the dedicated-server profile without deleting unrelated run data."""
    run_dir.mkdir(parents=True, exist_ok=True)
    mods_dir = run_dir / "mods"
    mods_dir.mkdir(parents=True, exist_ok=True)

    # This helper is used only by ephemeral CI server runs. Keep configs and
    # other run data, but remove every prior JAR so the profile is exact and
    # cannot accidentally inherit a client-only or incompatible local mod.
    for path in mods_dir.glob("*.jar"):
        if path.is_file():
            path.unlink()

    if stage_jars:
        for jar in runtime_jars:
            shutil.copy2(jar, mods_dir / jar.name)

    staged_names = {path.name.lower() for path in mods_dir.glob("*.jar")}
    omitted = sorted(
        name for name in staged_names
        if any(optional in name for optional in OPTIONAL_MODS_TO_OMIT)
    )
    if omitted:
        raise RuntimeError(f"Optional mods must be absent from this server profile: {omitted}")

    (run_dir / "eula.txt").write_text("eula=true\n", encoding="utf-8")
    properties_path = run_dir / "server.properties"
    properties: dict[str, str] = {}
    if properties_path.is_file():
        for line in properties_path.read_text(encoding="utf-8", errors="replace").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                properties[key.strip()] = value.strip()
    properties.update({
        "online-mode": "false",
        "spawn-protection": "0",
        "enable-command-block": "false",
    })
    properties_path.write_text(
        "".join(f"{key}={value}\n" for key, value in sorted(properties.items())),
        encoding="utf-8",
    )
    return mods_dir


def loaded_mod_files(log: str) -> list[str]:
    """Extract explicit mod JAR discovery messages from either loader's logs."""
    found: list[str] = []
    for line in log.splitlines():
        match = re.search(r"Found mod file\s+(\S+)", line, re.IGNORECASE)
        if match:
            found.append(match.group(1).strip("\"'").lower())
    return found


def mod_is_loaded(log: str, mod_id: str) -> bool:
    """Use loader discovery or the target mod's own runtime initialization evidence."""
    mod_id = re.escape(mod_id.lower())
    if any(mod_id in name for name in loaded_mod_files(log)):
        return True
    if mod_id == "azurelib":
        return bool(re.search(r"azurelib\.[a-z0-9_.-]+\.json|\[azurelib/", log, re.IGNORECASE))
    if mod_id == "bettercombat":
        return bool(re.search(r"WeaponRegistry|bettercombat", log, re.IGNORECASE))
    # For optional mods use explicit loader JAR-discovery evidence only.
    # Never mistake a Core Craft bridge status message for a loaded FTB Quests mod.
    return any(mod_id in name for name in loaded_mod_files(log))


def corecraft_initialized(log: str) -> bool:
    """Require actual server-side Core Craft systems to have initialized."""
    return (
        "Core Craft QuestRegistry loaded" in log
        and "Core Craft PortalSystem restored" in log
    )


def server_is_ready(log: str) -> bool:
    return bool(re.search(r"Done \([^\n]+\)! For help, type", log, re.IGNORECASE))


def _tail(log: str, lines: int = 100) -> str:
    return "\n".join(log.splitlines()[-lines:])


def run_server_smoke(
    project_dir: Path,
    run_dir: Path,
    startup_timeout: int = 240,
    shutdown_timeout: int = 45,
) -> None:
    project_dir = project_dir.resolve()
    run_dir = run_dir.resolve()
    gradlew = project_dir / "gradlew"
    if not gradlew.is_file():
        raise RuntimeError(f"Gradle wrapper not found: {gradlew}")

    runtime_jars = collect_runtime_dependencies(project_dir / "libs")
    # ForgeGradle development runs need mapped runtime dependencies on
    # their transformed classpath. NeoForge's ModDevGradle server consumes
    # ordinary production mod JARs from the run/mods directory.
    stage_jars = project_dir.name.startswith("neoforge-")
    mods_dir = prepare_server_directory(run_dir, runtime_jars, stage_jars=stage_jars)
    log_path = project_dir / "build" / "ci-dedicated-server-smoke.log"
    log_path.parent.mkdir(parents=True, exist_ok=True)
    # ForgeGradle 6 registers run tasks during projectsEvaluated; its
    # configure-on-demand property can hide them from Gradle's task graph.
    # Explicitly disable that optimization for this launch on both loaders.
    command = [
        str(gradlew),
        "runServer",
        "--no-daemon",
        "--no-configure-on-demand",
        "--console=plain",
    ]

    print(f"Dedicated-server profile: {project_dir.name}")
    print("Staged mod JARs:")
    for jar in sorted(mods_dir.glob("*.jar")):
        print(f"  - {jar.name}")
    if stage_jars:
        print("Runtime libraries staged into the NeoForge mods directory.")
    else:
        print("Forge runtime dependencies are supplied through fg.deobf runtimeClasspath.")
    print("Deliberately absent: Fancy Tab Sections, FTB Quests")
    print("Launching: " + " ".join(command))

    process: subprocess.Popen[str] | None = None
    try:
        with log_path.open("w", encoding="utf-8") as log_file:
            process = subprocess.Popen(
                command,
                cwd=project_dir,
                stdin=subprocess.PIPE,
                stdout=log_file,
                stderr=subprocess.STDOUT,
                text=True,
                bufsize=1,
            )

            deadline = time.monotonic() + startup_timeout
            log_text = ""
            while time.monotonic() < deadline:
                if process.poll() is not None:
                    log_text = log_path.read_text(encoding="utf-8", errors="replace")
                    raise RuntimeError(
                        f"Dedicated server exited before readiness (exit={process.returncode}).\n"
                        + _tail(log_text)
                    )
                log_text = log_path.read_text(encoding="utf-8", errors="replace")
                if "You need to agree to the EULA" in log_text:
                    raise RuntimeError("Dedicated server did not read the prepared EULA file.\n" + _tail(log_text))
                if server_is_ready(log_text):
                    break
                time.sleep(1)
            else:
                log_text = log_path.read_text(encoding="utf-8", errors="replace")
                raise RuntimeError(
                    f"Dedicated server did not reach readiness within {startup_timeout}s.\n"
                    + _tail(log_text)
                )

            log_text = log_path.read_text(encoding="utf-8", errors="replace")
            if not corecraft_initialized(log_text):
                raise RuntimeError(
                    "Core Craft server systems did not finish initialization.\n" + _tail(log_text)
                )

            if not mod_is_loaded(log_text, "azurelib"):
                raise RuntimeError(
                    "AzureLib was staged but no AzureLib runtime/mixin activity was detected.\n"
                    + _tail(log_text)
                )
            if not mod_is_loaded(log_text, "bettercombat"):
                raise RuntimeError(
                    "Better Combat was staged but its runtime registry was not initialized.\n"
                    + _tail(log_text)
                )
            if any(mod_is_loaded(log_text, optional) for optional in OPTIONAL_MODS_TO_OMIT):
                raise RuntimeError(
                    "A deliberately omitted optional mod was detected in the server log.\n"
                    + _tail(log_text)
                )

            print("Dedicated server ready; Core Craft and Better Combat were discovered.")
            print("FTB Quests and Fancy Tab Sections remained absent.")

            if process.stdin is None:
                raise RuntimeError("Dedicated server stdin pipe was not created.")
            process.stdin.write("stop\n")
            process.stdin.flush()
            try:
                process.wait(timeout=shutdown_timeout)
            except subprocess.TimeoutExpired as exc:
                raise RuntimeError(
                    f"Dedicated server did not stop within {shutdown_timeout}s.\n"
                    + _tail(log_path.read_text(encoding="utf-8", errors="replace"))
                ) from exc

            final_log = log_path.read_text(encoding="utf-8", errors="replace")
            if process.returncode != 0:
                raise RuntimeError(
                    f"Dedicated server exited with {process.returncode} after stop.\n" + _tail(final_log)
                )
            if "Stopping server" not in final_log:
                raise RuntimeError("Dedicated server exited without a normal stop marker.\n" + _tail(final_log))
            print(f"Dedicated-server smoke passed. Full log: {log_path}")
    finally:
        if process is not None and process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=5)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", required=True, help="Loader project directory")
    parser.add_argument("--run-dir", required=True, help="Dedicated server run directory relative to project")
    parser.add_argument("--startup-timeout", type=int, default=240)
    parser.add_argument("--shutdown-timeout", type=int, default=45)
    args = parser.parse_args()

    project_dir = (Path(__file__).resolve().parents[1] / args.project).resolve()
    run_dir = (project_dir / args.run_dir).resolve()
    try:
        run_server_smoke(
            project_dir,
            run_dir,
            startup_timeout=args.startup_timeout,
            shutdown_timeout=args.shutdown_timeout,
        )
    except (OSError, RuntimeError, subprocess.SubprocessError) as exc:
        print(f"Dedicated-server smoke failed: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
