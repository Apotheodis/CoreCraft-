#!/usr/bin/env python3
"""Generate a deterministic, per-entity coverage report for Bedrock event actions."""
from __future__ import annotations

import argparse
import json
from collections import defaultdict
from pathlib import Path
from typing import Any


def build_report(index: Any) -> dict[str, Any]:
    if not isinstance(index, dict):
        raise ValueError("entity source index must be a JSON object")
    entities = index.get("entities", [])
    if not isinstance(entities, list):
        raise ValueError("entity source index 'entities' must be a list")

    usage: dict[str, list[dict[str, Any]]] = defaultdict(list)
    entities_with_events = 0
    total_nodes = 0
    for entity in entities:
        if not isinstance(entity, dict):
            continue
        event_names = entity.get("event_names", [])
        if isinstance(event_names, list) and event_names:
            entities_with_events += 1
        counts = entity.get("event_action_counts", {})
        if not isinstance(counts, dict):
            continue
        identifier = entity.get("bedrock_identifier")
        behavior_file = entity.get("behavior_file")
        for action, count in counts.items():
            if not isinstance(action, str) or not isinstance(count, int) or isinstance(count, bool) or count <= 0:
                continue
            usage[action].append({
                "bedrock_identifier": identifier,
                "behavior_file": behavior_file,
                "node_count": count,
            })
            total_nodes += count

    actions = []
    for action in sorted(usage):
        records = sorted(
            usage[action],
            key=lambda item: (
                str(item["bedrock_identifier"] or ""),
                str(item["behavior_file"] or ""),
            ),
        )
        actions.append({
            "action": action,
            "entity_count": len(records),
            "total_nodes": sum(item["node_count"] for item in records),
            "entities": records,
        })

    return {
        "schema_version": 1,
        "source_entity_count": len(entities),
        "entities_with_events": entities_with_events,
        "event_action_type_count": len(actions),
        "total_event_action_nodes": total_nodes,
        "actions": actions,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--index", type=Path, required=True, help="schema-v2 entity-source-index.json")
    parser.add_argument("--out", type=Path, required=True, help="output JSON report path")
    args = parser.parse_args()
    try:
        index = json.loads(args.index.read_text(encoding="utf-8"))
        report = build_report(index)
    except (OSError, json.JSONDecodeError, ValueError) as exc:
        parser.error(str(exc))
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(report, indent=2, sort_keys=True, ensure_ascii=False) + "\\n",
        encoding="utf-8",
    )
    print(
        f"event coverage: {report['event_action_type_count']} action types, "
        f"{report['total_event_action_nodes']} nodes across "
        f"{report['entities_with_events']} entities"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
