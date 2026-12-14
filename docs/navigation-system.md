# Navigation and warps

## Creating places

- `/warp create` creates a geocoded warp in the configured Earth world. Region ownership is checked before the editor opens; the address is filled asynchronously with Nominatim. If Nominatim is unavailable, creation remains possible with no address.
- In another world, `/warp create` creates a **local Minecraft-coordinate warp** instead. Use `/warp local` to explicitly create one even in the Earth world. A local warp keeps its exact world, X, Y, Z, yaw and pitch. If that world is not loaded, teleportation fails rather than sending the player to a different world.
- `/warp groups` opens the grouped display. Admins can left-click the plus item to create a network group, or **right-click** it to create a server-local group. The latter can contain local warps. Existing network groups and their ordering remain intact.
- In a warp list, left-click to visit, right-click to read its information, or shift-right-click (with edit permission) to edit it. The editor's **More Information** item manages descriptions, labels (comma-separated), sort index (`0`–`9999`, `-1` = alphabetical), translated search names (`fr:Nom`, `fr:` removes one) and the educational flag. The description can be read as a book; an educational warp can be used as a stop on a tour.
- Highlights appear in warp lore and can be isolated from the search tab. Sort indices precede alphabetical order in the group list and on tours.

## Finding and visiting places

Open the Search tab from the navigator or Explore menus, `/navigator search`, or `/warp search [query]`. The tab can show the current team or all teams, grouped browsing, only highlights, and geocoded or Minecraft-coordinate warps. Search terms are matched across names, translations, groups, labels, addresses, descriptions, country/world and team names. Terms are combined with AND, accept partial words and small typos, and ignore accents and case.

Filters can be included in a query, including quoted values with spaces:

```text
/warp search cathedral label:heritage group:"Old Town" geo:FR
/warp search museum lang:en highlight:true
/warp search workshop world:creative type:minecraft team:FR
```

Supported filters: `label:`, `group:`, `geo:` (country code or address), `world:`, `team:`, `lang:`, `highlight:true`, and `type:geocoded|minecraft`. `lang:` restricts translated names; the ordinary warp name and other fields remain searchable. The search tab's group button opens the existing group menu.

`/warp tour [group name]` starts a tour of this team's warps, ordered by sort index and name. `/warp next` advances to the next stop; `/warp tour stop` ends the tour. Each stop has a Visit button and, when available, an information book and Next button. The cursor is stored in a player cookie so it can be resumed after a supported server transfer.

## Storage and network compatibility

The existing network API still owns **geocoded warps and network groups**. It does not accept raw Minecraft X/Z, labels, sort indices, educational descriptions or local groups. Those are stored in `plugins/BuildTeamTools/modules/navigation/warps-local.json` and merged by UUID after each API cache refresh. Back up this file with the plugin data. Data is tied to the team ID and written by replacing a temporary file. The network API's highlight flag is still synchronized for its warps.

Local warps and additional information are **server-local**: other build teams' servers cannot discover them through the current API. Network warps can still travel through the existing proxy channel or Paper transfers; destination worlds must exist and the player must have `btt.warp.use`. The proxy channel for incoming warp requests is `btt:buildteam`; transfer cookies are processed on the server thread. To share local warps and their metadata across multiple servers, the network API and database need explicit world/X/Z and metadata fields (and a rollout/migration plan); placing this JSON on a shared filesystem is **not** a substitute for a coordinated backend change.
