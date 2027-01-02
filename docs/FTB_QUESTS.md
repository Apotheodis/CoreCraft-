# FTB Quests Compatibility

FTB Quests is an **optional** companion mod. Core Craft's own quest acceptance, objectives, completion state, and Ruby rewards continue to work when FTB Quests is absent, disabled, or incompatible.

## Declared loader ranges

- Forge 1.20.1: optional `ftbquests` mod dependency, version range `[2001.4,)`.
- NeoForge 1.21.1: optional `ftbquests` mod dependency, version range `[2101.1,)`.

Install a matching FTB Quests build for the selected Minecraft version and loader. Do not copy a Forge JAR into a NeoForge instance or vice versa.

## Progress synchronization

Core Craft can mirror a completed Core Craft quest into a quest that already exists in the FTB Quests quest book. The integration is deliberately opt-in and uses FTB Quests' documented server command:

`/ftbquests change_progress <player> complete <quest ID>`

Add a mapping to `config/corecraft.json` under `ftbQuestMappings`:

```json
{
  "enableFtbQuestsBridge": true,
  "ftbQuestMappings": {
    "farming_common": "0123456789ABCDEF",
    "adventure_rare": "FEDCBA9876543210"
  }
}
```

The left side is a Core Craft quest ID (for example, `farming_common`). The right side is the 16-character hexadecimal ID of an existing FTB Quests quest. Copy the actual ID from FTB Quests; the IDs above are examples only. Unmapped Core Craft quests do not run any FTB command.

When a mapped Core Craft quest is turned in, Core Craft submits the FTB Quests progress command with the completing player's name and the minimum documented command permission. The callback runs after Core Craft has committed the completion and issued Ruby rewards. The bridge does not verify that the external quest ID exists or that FTB Quests accepted the request: NeoForge's command-dispatch API returns no completion result, so a Core Craft debug entry means the command was submitted, not independently confirmed. Exceptions thrown while submitting are logged and never roll back Core Craft completion or duplicate Ruby rewards. The resulting player/team scope follows the installed FTB Quests team configuration. Core Craft completion and Ruby rewards remain authoritative.

## Compatibility boundaries

- FTB Quests remains optional in both loader metadata files.
- Core Craft contains no compile-time import or direct linkage to FTB Quests classes.
- The bridge is inactive when `enableFtbQuestsBridge` is false or FTB Quests is not installed.
- The mapping is intentionally empty by default. Core Craft never guesses external quest IDs or creates/edits a pack author's quest book.
- A mapping is accepted only when the Core Craft ID uses the supported quest-ID alphabet and the FTB ID is exactly 16 hexadecimal characters.
- Run the mixed-mod CI profile with the exact FTB Quests JAR installed to validate command execution, player/team progress behavior, and the server permission configuration.

## References

- [FTB Quests command reference](https://docs.feed-the-beast.com/mod-docs/1.21.1/mods/suite/Quests/Developer/Commands/)
- [FTB Quests command reward documentation](https://docs.feed-the-beast.com/mod-docs/1.21.1/mods/suite/Quests/Developer/Quests/Rewards/Command_Reward/)
