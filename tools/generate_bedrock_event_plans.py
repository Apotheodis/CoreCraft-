#!/usr/bin/env python3
"""Compile the preserved Bedrock entity source index into a runtime event-plan resource.

The compiler is lossless: unsupported operations and conditions remain explicit.
It never executes filters, Molang, randomization, or gameplay adapters.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

RUNTIME_CANDIDATE_OPERATIONS = {"add", "remove", "set_property"}


def compile_action(value: Any, path: str = "$") -> dict[str, Any]:
    if isinstance(value, list):
        return {"kind": "sequence", "source_path": path,
                "children": [compile_action(item, f"{path}[{i}]") for i, item in enumerate(value)]}
    if not isinstance(value, dict):
        return {"kind": "literal", "source_path": path, "value": value}

    # Never execute an action while silently discarding its Bedrock filters.
    if "filters" in value:
        unconditional = {key: item for key, item in value.items() if key != "filters"}
        return {
            "kind": "conditional",
            "source_path": path,
            "filters": value["filters"],
            "action": compile_action(unconditional, f"{path}.action"),
        }

    nodes: list[dict[str, Any]] = []
    for operation, payload in value.items():
        node_path = f"{path}.{operation}"
        if operation == "sequence":
            children = payload if isinstance(payload, list) else [payload]
            nodes.append({"kind": "sequence", "source_path": node_path,
                          "children": [compile_action(item, f"{node_path}[{i}]") for i, item in enumerate(children)]})
        elif operation == "randomize":
            branches = payload if isinstance(payload, list) else []
            nodes.append({
                "kind": "randomize", "source_path": node_path,
                "branches": [
                    {"weight": branch.get("weight") if isinstance(branch, dict) else None,
                     "action": compile_action({k: v for k, v in branch.items() if k != "weight"}
                                              if isinstance(branch, dict) else branch,
                                              f"{node_path}[{i}]"),
                     "source": branch}
                    for i, branch in enumerate(branches)
                ],
                "source": payload,
            })
        else:
            nodes.append({"kind": "operation", "operation": operation,
                          "support": "runtime_candidate" if operation in RUNTIME_CANDIDATE_OPERATIONS else "adapter_required",
                          "source_path": node_path, "payload": payload})
    if len(nodes) == 1:
        return nodes[0]
    return {"kind": "sequence", "source_path": path, "children": nodes}


def build_plan(index: Any) -> dict[str, Any]:
    if not isinstance(index, dict) or index.get("schema_version") != 2:
        raise ValueError("entity source index must be a schema_version 2 JSON object")
    entities = index.get("entities")
    if not isinstance(entities, list):
        raise ValueError("entity source index 'entities' must be a list")

    compiled = []
    for entity in entities:
        if not isinstance(entity, dict):
            continue
        events = entity.get("event_data", {})
        groups = entity.get("component_group_data", {})
        events = events if isinstance(events, dict) else {}
        groups = groups if isinstance(groups, dict) else {}
        compiled.append({
            "bedrock_identifier": entity.get("bedrock_identifier"),
            "java_id": entity.get("java_id"),
            "behavior_file": entity.get("behavior_file"),
            "component_groups": [{"name": name, "components": payload} for name, payload in sorted(groups.items())],
            "events": [{"name": name, "action": compile_action(events[name], f"events.{name}"),
                        "source": events[name]} for name in sorted(events)],
        })
    compiled.sort(key=lambda item: (str(item["bedrock_identifier"] or ""), str(item["behavior_file"] or "")))
    return {
        "schema_version": 1, "source_index_schema_version": 2,
        "source_entity_count": len(entities),
        "entities_with_events": sum(bool(item["events"]) for item in compiled),
        "event_count": sum(len(item["events"]) for item in compiled),
        "entities": compiled,
        "runtime_boundary": {
            "implemented_by_this_plan": ["lossless event/action structure", "ordered sequence nodes",
                "component-group add/remove identification", "set_property identification",
                "explicit conditional/filter preservation",
                "health, movement and attack vanilla-attribute adapters"],
            "not_executed_here": ["Molang evaluation", "filter evaluation", "randomize selection",
                "automatic event dispatch and recursion",
                "unsupported gameplay component adapters such as AI, effects and collision"],
        },
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--index", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    try:
        plan = build_plan(json.loads(args.index.read_text(encoding="utf-8")))
    except (OSError, json.JSONDecodeError, ValueError) as exc:
        parser.error(str(exc))
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(plan, indent=2, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"event plans: {plan['event_count']} events across {plan['entities_with_events']} entities")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
