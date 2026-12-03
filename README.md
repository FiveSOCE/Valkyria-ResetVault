# ValkyriaResetVault

Permanent personal storage for carrying eligible items between Valkyria Factions seasons.

## Downloads and compatibility

| Server target | Java | Final JAR name | Download |
| --- | --- | --- | --- |
| **Paper 1.21.11–26.3** | Java 21 baseline; Paper 26.3 requires Java 25 | `ValkyriaResetVault_1.21.11-26.3.jar` | [Download modern JAR](https://github.com/FiveSOCE/Valkyria-ResetVault/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaResetVault_1.21.11-26.3.jar) |

**Build status:** v0.1.0 has passed both API compilation checks and the build and release verification job. The published JAR is an experimental prerelease. In-game runtime testing remains outstanding. No legacy 1.18.2 build exists.

**Installation:** Use the correct Java runtime and Paper version. Remove older copies of the plugin before installing a newer release.

[Modern source](https://github.com/FiveSOCE/Valkyria-ResetVault) · [All releases](https://github.com/FiveSOCE/Valkyria-ResetVault/releases) · [Build verification](https://github.com/FiveSOCE/Valkyria-ResetVault/actions/runs/47037931276)

## Dependencies and installation

- **Required:** Paper and its matching Java runtime.
- **ValkyriaSeasons:** Required for deposit and withdrawal eligibility; RV reads the active season and does not register a reset handler.
- **EssentialsX:** Required for the configured warp used by /rv.
- **LuckPerms:** Recommended for rank-based permission assignments; no direct API dependency.

## Permissions

| Rank | Base slots | Permission |
| --- | ---: | --- |
| Hestia | 0 | None |
| Hermes | 3 | `valkyriarv.slots.3` |
| Demeter | 6 | `valkyriarv.slots.6` |
| Artemis | 9 | `valkyriarv.slots.9` |
| Apollo | 12 | `valkyriarv.slots.12` |
| Ares | 15 | `valkyriarv.slots.15` |
| Athena | 18 | `valkyriarv.slots.18` |
| Poseidon | 21 | `valkyriarv.slots.21` |
| Zeus | 27 | `valkyriarv.slots.27` |

The highest applicable permission wins. Permanent extra grants stack with rank slots, subject to the configured maximum of 54. Rank reductions do not delete stored items.

| Permission | Default | Purpose |
| --- | --- | --- |
| `valkyriarv.use` | Everyone | Travel to and access personal ResetVault |
| `valkyriarv.admin` | OP | Administer access blocks, grants, settings and inspections |

## Commands

| Command | Purpose |
| --- | --- |
| `/rv` | Travel to configured ResetVault warp |
| `/resetvault` | Alias for /rv |
| `/vrv give <player> [amount]` | Issue physical access blocks |
| `/vrv grant <player> <slots>` | Grant permanent extra slots |
| `/vrv revoke <player> <slots>` | Revoke extra slots without deleting items |
| `/vrv inspect <player>` | Read-only vault inspection |
| `/vrv slots <player>` | View grants and online rank slots |
| `/vrv setwarp <warp>` | Configure destination |
| `/vrv deposits on/off` | Control deposits |
| `/vrv remove` | Remove targeted access block |
| `/vrv status` | Show season, storage and policy state |
| `/vrv reload` | Reload configuration |

## Physical ResetVault and GUI

Administrators place a specially marked purple shulker box. Right-clicking opens the player's UUID-keyed personal vault, not the block's native inventory. Multiple access points share the same storage. Normal shulker boxes are unaffected. The marked block is protected from normal breaking, explosions, pistons and hopper transfers.

Shift-left-click a player inventory stack to deposit. Left-click an eligible stored stack to withdraw. The six-row GUI displays locked slots with red panes. Items deposited during a season cannot be withdrawn until a later active season; previously eligible items remain withdrawable after rank downgrade.

## Configuration

```yaml
warp: resetvault
max-slots: 54
item-policy:
  enabled: false
  allow-materials: []
  deny-materials: []
  deny-custom-data: true
  deny-containers: true
```

Deposits fail closed until the final item policy is configured and enabled. The explicit material allowlist, custom PDC restriction and container restriction are configurable. Full Bukkit ItemStack metadata is persisted for permitted items.

## Storage and season integration

Storage and grants are saved in `plugins/ValkyriaResetVault/vaults.yml`. Seasons is read-only from RV's perspective: RV observes the active season and never registers a reset handler. Replacing a world may require placing new access blocks; it does not clear vault contents.

Each transfer journals a pending item before changing player inventory and explicitly saves player data. The vault file is atomically replaced. Interrupted transactions lock the affected vault for manual reconciliation. Do not blindly clear pending entries; inspect actual player inventory and stored data first. Bukkit player saves and plugin storage are not a single atomic transaction.

## Development status

Initial source, compatibility compilation, JAR publication and release class verification are complete. The final item policy, live season transition testing, block protection testing and crash recovery validation remain outstanding. This is not yet a production-validated build.
