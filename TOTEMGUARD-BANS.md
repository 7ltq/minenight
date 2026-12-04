# MineNight TotemGuard sanctions

Use the central MineNightAllInOne moderation policy with the patched MineNight-TotemGuard build. Native punishment dispatch in that build is disabled; do not enable it in parallel. The checks.yml punishment string for an unmodified native engine would be:

```yaml
default-punishment: "[BAN] minenightallinone:ban %tg_player% cheating 7d"
```

The central policy enables AutoTotemA, InventoryA and InventoryB at VL 4 with four distinct flag windows, only when the bridge marks a flag eligible. AutoTotemB is heuristic and remains review-only. Existing explicitly customized policy is preserved; the old empty disabled policy is migrated once. Staff are exempt from automatic sanctions. Test the checks on staging before production use and disable automatic-bans if false positives occur.

Commands: /ban <player> <reason_key> [duration], /mnban as an unambiguous alternative. Use /minenightallinone:ban in external console integrations.
