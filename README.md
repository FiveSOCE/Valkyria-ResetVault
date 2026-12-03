# ValkyriaResetVault

Permanent season carry-over storage. Experimental v0.1.0. Paper 1.21.11–26.3. No hard external dependency; ValkyriaSeasons is required for deposit/withdrawal eligibility, Essentials for warp travel. LuckPerms manages permission nodes.

## Usage
- /rv or /resetvault: use configured Essentials warp.
- Right-click a marked shulker block to view personal storage.
- Shift-left-click a player inventory stack to deposit. Left-click an eligible stored stack to withdraw.
- Deposits are locked until a later active season; previous-season items remain withdrawable even after rank downgrade.
- Six-row GUI, maximum 54 slots, unused slots locked.
- Rank permissions valkyriarv.slots.3/.6/.9/.12/.15/.18/.21/.27; highest wins, additional grants stack up to configured capacity.

## Administration
/vrv give <player> [amount], grant <player> <slots>, revoke <player> <slots>, inspect <player>, slots <player>, setwarp <warp>, deposits on|off, remove (look at marked block), status, reload. Permission valkyriarv.admin.

## Item policy
Deposits fail closed until item-policy.enabled is true and an explicit material allowlist is configured. Custom PDC items and containers default to denied. Final policy pending. Full Bukkit ItemStack metadata is persisted.

## Storage and recovery
vaults.yml is UUID keyed and atomically replaced. Each transfer journals the pending item before changing the player's inventory and explicitly saves player data. Interrupted transactions lock the affected vault for manual reconciliation. Do not blindly clear pending entries; inspect actual player inventory and stored data first. Bukkit player saves and plugin storage are not a single atomic transaction. Runtime testing and crash recovery validation required. No reset handler is registered with Seasons. Access blocks must be placed again if their world is replaced; stored items and grants remain.

## Downloads
[Build status](https://github.com/FiveSOCE/Valkyria-ResetVault/actions)
