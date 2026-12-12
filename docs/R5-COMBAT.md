# R5: optional combat transitions

`combat_enter` and `combat_exit` are optional condition/effect triggers, not built-in enchantments. A player who is wearing or holding a matching enchantment starts combat after a qualifying settled melee or projectile hit dealt or received. The first hit dispatches enter and subsequent hits restart a 100-server-tick inactivity window. The exit dispatch runs when that window expires. It checks current equipment; an enter dispatch verifies the enchantments are still in the same slots as in the hit observation.

Only ordinary melee (including sweep) and projectiles from a living shooter qualify. Late cancellation, environment damage, plugin-derived damage, no applied health/absorption loss or a superseded last-damage event do not count. Losing a lifecycle boundary (death, respawn, disconnect, world change, disable or reload) clears the player's tracked state without an exit. Ambiguous same-tick hits are intentionally skipped rather than guessed. An eventless effect cannot mutate the original damage event.

The observer reads at most 64 hits per tick, tracks at most 512 participants, and drains at most 16 expired entries per tick in deadline order. Over-capacity observations are dropped, not retried. No periodic polling of the entire player list occurs. Use no event-dependent conditions or effects:

```yaml
id: combat_recovery_example
rarity: common
targets: [DIAMOND_SWORD]
effects:
  - id: heal
    amount: 1
    triggers: [combat_enter]
  - id: heal
    amount: 2
    triggers: [combat_exit]
```

`combat_enter` and `combat_exit` expose the wearer as the affected entity, not the previous opponent. This example serves to demonstrate the trigger and is not added to the 80 defaults.


Isolation evidence: Paper 1.21.4 / 26.3, 90 / 91 tests. Native entity melee corroborates the settlement signal; player-side transitions use a substitute rather than a logged-in client.

Native skeleton-attributed arrows and late cancellation verified on Paper 1.21.4 and 26.3. Additional defender substitution covers absorption-only hits, superseded hits, environmental damage and removed chestplate. See release record for 92 / 93 regression results.
