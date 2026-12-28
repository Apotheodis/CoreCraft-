#!/usr/bin/env python3
"""Compile preserved Bedrock entity events into a deterministic execution-plan IR.

This is deliberately a lossless planning layer, not a Molang interpreter. It
makes component-group operations explicit while retaining every original
payload and marking operations that still need runtime adapters.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

RUNTIME_CANDIDATE_OPERATIONS = {"add", "remove", "set_property", "trigger", "randomize", "queue_command"}


def compile_action(value: Any, path: str = "$") -> dict[str, Any]:
    """Convert an event action object to a deterministic, lossless action tree."""
    if isinstance(value, list):
        return {
            "kind": "sequence",
            "source_path": path,
            "children": [compile_action(item, f"{path}[{index}]") for index, item in enumerate(value)],
        }
    if not isinstance(value, dict):
        return {"kind": "literal", "source_path": path, "value": value}

    # Filters guard the other actions in the same Bedrock action object. Keep
    # that relationship explicit so the runtime can evaluate the guard before
    # executing any nested action rather than treating "filters" as a sibling.
    if "filters" in value:
        guarded_action = {key: item for key, item in value.items() if key != "filters"}
        return {
            "kind": "conditional",
            "source_path": path,
            "filters": value["filters"],
            "action": compile_action(guarded_action, f"{path}.action"),
            "source": value,
        }

    nodes: list[dict[str, Any]] = []
    for operation, payload in value.items():
        node_path = f"{path}.{operation}"
        if operation == "sequence":
            children = payload if isinstance(payload, list) else [payload]
            nodes.append({
                "kind": "sequence",
                "source_path": node_path,
                "children": [compile_action(item, f"{node_path}[{i}]") for i, item in enumerate(children)],
            })
        elif operation == "randomize":
            branches = payload if isinstance(payload, list) else []
            nodes.append({
                "kind": "randomize",
                "source_path": node_path,
                "branches": [
                    {
                        "weight": branch.get("weight") if isinstance(branch, dict) else None,
                        "action": compile_action(
                            {key: item for key, item in branch.items() if key != "weight"}
                            if isinstance(branch, dict) else branch,
                            f"{node_path}[{i}]",
                        ),
                        "source": branch,
                    }
                    for i, branch in enumerate(branches)
                ],
                "source": payload,
            })
        else:
            nodes.append({
                "kind": "operation",
                "operation": operation,
                "support": "runtime_candidate" if operation in RUNTIME_CANDIDATE_OPERATIONS else "adapter_required",
                "source_path": node_path,
                "payload": payload,
            })

    if len(nodes) == 1:
        return nodes[0]
    return {"kind": "sequence", "source_path": path, "children": nodes}


def build_plan(index: Any) -> dict[str, Any]:
    if not isinstance(index, dict):
        raise ValueError("entity source index must be a JSON object")
    if index.get("schema_version") != 2:
        raise ValueError("entity source index must use schema_version 2")
    entities = index.get("entities")
    if not isinstance(entities, list):
        raise ValueError("entity source index 'entities' must be a list")

    compiled_entities = []
    for entity in entities:
        if not isinstance(entity, dict):
            continue
        events = entity.get("event_data", {})
        if not isinstance(events, dict):
            events = {}
        root_components = entity.get("root_component_data", {})
        if not isinstance(root_components, dict):
            root_components = {}
        groups = entity.get("component_group_data", {})
        if not isinstance(groups, dict):
            groups = {}
        property_definitions = entity.get("entity_property_definitions", {})
        if not isinstance(property_definitions, dict):
            property_definitions = {}
        event_plans = []
        for event_name in sorted(events):
            event_plans.append({
                "name": event_name,
                "action": compile_action(events[event_name], f"events.{event_name}"),
                "source": events[event_name],
            })
        compiled_entities.append({
            "bedrock_identifier": entity.get("bedrock_identifier"),
            "java_id": entity.get("java_id"),
            "behavior_file": entity.get("behavior_file"),
            "properties": property_definitions,
            "root_components": root_components,
            "component_groups": [
                {"name": name, "components": payload}
                for name, payload in sorted(groups.items())
            ],
            "events": event_plans,
        })

    compiled_entities.sort(key=lambda item: (
        str(item["bedrock_identifier"] or ""),
        str(item["behavior_file"] or ""),
    ))
    return {
        "schema_version": 1,
        "source_index_schema_version": 2,
        "source_entity_count": len(entities),
        "entities_with_events": sum(bool(item["events"]) for item in compiled_entities),
        "event_count": sum(len(item["events"]) for item in compiled_entities),
        "entities": compiled_entities,
        "runtime_boundary": {
            "implemented_by_this_plan": [
                "lossless event/action structure",
                "ordered sequence nodes",
                "component-group add/remove operation identification",
                "set_property operation identification",
            ],
            "not_executed_here": [
                "Molang evaluation",
                "randomize selection",
                "event dispatch and recursion",
                "Minecraft component mutation",
                "gameplay effects for adapter-required operations",
            ],
        },
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--index", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    try:
        index = json.loads(args.index.read_text(encoding="utf-8"))
        plan = build_plan(index)
    except (OSError, json.JSONDecodeError, ValueError) as exc:
        parser.error(str(exc))
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(plan, indent=2, sort_keys=True, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(
        f"event plans: {plan['event_count']} events across "
        f"{plan['entities_with_events']} entities"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
