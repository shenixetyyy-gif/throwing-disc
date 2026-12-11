# InteractionRedstoneFix 1.2.0

Paper 26.4 plugin for recovery of cancelled block-damage, block-break, block-place, block-use, inventory-open, and Paper block-lock checks, plus client block-state refreshes around piston/redstone activity.

## Important
This plugin can override event-based protections and block-lock checks. Review config.yml before installing on a public server. It cannot repair packets rejected before reaching Bukkit/Paper.

## Build
Requires JDK 25 and Maven. Uses the official Paper 26.4 API as a provided dependency:
`io.papermc.paper:paper-api:26.4.build.57-alpha`.

`mvn -B clean verify`

