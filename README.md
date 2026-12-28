# Dynamic Screen Markers v0.4.0

An independent RuneLite developer plugin built from the actual BSD-licensed
Screen Markers implementation in RuneLite 1.13.10, with a nested trigger/effect
editor and safe import. The original plugin is neither replaced nor modified.

## Run locally on Windows / IntelliJ

1. Extract the ZIP. Install JDK 17 or 21 if required; open the extracted project
   folder in IntelliJ IDEA as a Gradle project. Select the JDK as the Gradle JVM.
2. From the terminal, run `.\gradlew.bat run` (Windows), or `./gradlew run`
   (Linux/macOS). Internet access is needed to resolve Gradle and RuneLite.
3. In the development RuneLite client, enable **Dynamic Screen Markers** and open
   its sidebar tab. It has the same screen-marker icon as the original.
4. To run the test suite, use `.\gradlew.bat test` or `./gradlew test`.

This is a developer plugin, not a published or reviewed Plugin Hub release.
It is pinned to RuneLite client/API 1.13.10. If RuneLite changes compatibility,
update the dependency version after confirming the source/API changes.

## Import and export configurations

- **Export** writes the current workspace (including unsaved configuration
  edits) as a standalone versioned JSON file. Choose the filename and folder
  in the file chooser; overwriting an existing file requires confirmation.
- **Import** accepts JSON files exported by Dynamic Screen Markers. It validates
  the marker/group IDs, effect targets, and placement keys before adding a
  named preset. Existing presets and the active workspace are not replaced;
  duplicate names receive a numbered suffix. Choose whether to load the new
  preset immediately or later from the dropdown.
- The file includes marker appearance, visibility preferences, size, location,
  relative origins, widget and inventory item references, group membership/conditions, and all
  rules and effects. It does not contain account details, unrelated RuneLite
  settings, temporary runtime colors/visibility, or pending sequences.
- Files can be shared or used as backups across RuneLite profiles/computers.
  Positions, widget anchors and item anchors are preserved; differences in client layout
  or game widgets may require adjustment. The supported JSON format version
  is 1, and the import/export limit is 10 MB.
- The old native Screen Markers import and the global Reset button are no
  longer in the sidebar. Previously imported markers remain intact.

Existing v0.1.0 Dynamic Screen Markers are automatically migrated the first time
v0.2.0 opens a profile with no v2 configuration. Their appearance, geometry,
initial visibility, triggers, effects, and target links are copied to v2.
The old config is retained as a backup. V2 uses separate overlay names and settings.

## Original marker workflow

- Click the original plus control, then drag a rectangle or hover/select a widget.
- Confirm or cancel using the original creation controls.
- Hold Alt and drag/resize ordinary markers using RuneLite's overlay system.
- Rename, edit border/fill colors, choose thickness (including zero), toggle
  labels, show/hide, hover to preview hidden markers, and delete using the
  original controls. Previously imported native markers retain their origins and placements.
- Click a highlighted widget or occupied inventory/bank slot while creating a marker.
  The outlined **Follow widget or item** checkbox controls whether the marker follows
  the selected widget's bounds or the selected item's inventory or bank position.
  Leave it unchecked to create a fixed rectangle at the selected bounds.
  Freehand markers stay fixed regardless of the checkbox. Right-click cancels;
  there are no special item or slot selection mouse shortcuts.
- To attach an existing fixed marker, expand its trigger panel, click
  **Attach** next to **Follow widget or item**, left-click a widget, inventory or bank item,
  and confirm. Attach automatically follows the selected target, using the
  same selection and tracking system as creation. The marker keeps its name,
  styling, visibility, group and trigger/effect rules.
- Live-follow markers are locked against Alt-drag. The row reads
  **Following widget** or **Following item**, with **Detach** available to
  restore the previous fixed placement. Existing saved widget/item anchors
  remain compatible; for a previously misattached inventory widget, detach
  and reattach to select the item ID. Imported native markers preserve their
  original locations but do not acquire a live anchor automatically.
- Item-follow markers track the item's ID and matching slot in the source
  container (inventory or bank), using the actual widget bounds. The inventory
  tracker supports the normal and bank-side inventory. Bank markers follow
  rearrangements and scrolling in the standard bank grid; hidden, filtered
  or off-screen bank items are suppressed and partially visible bounds are
  clipped. They reappear when visible again (subject to marker/group state).
  Moving an item between the inventory and bank does not move an anchor to
  the other container. Equipment, special storage and custom bank layouts
  are not covered. Bank source and original slot are saved and exported;
  legacy inventory anchors remain unchanged.
- For identical copies of an item, no unique per-copy identity is exposed:
  tracking keeps the current matching slot, prefers a newly matching slot
  after movement, and otherwise chooses the first matching slot. The
  selected item ID and initial preferred slot are saved and transferable;
  subsequent movement does not modify saved presets.
- Expand an item-follow marker to see Following item and the Detach action.
  Detach returns the marker to its original fixed placement.

## World-space markers (3D)

Hold Shift while right-clicking a game object, NPC, or ground tile, and choose
**Add Dynamic Marker** beside the corresponding target. Each distinct target
gets one entry even if the game offers multiple actions for it. Actions are
near the bottom of the menu, above Cancel, and preserve the game's colored
names; ground targets display only Tile. A marked target offers
**Remove Dynamic Markers** instead, removing all its associated markers
and references to those markers in remaining effects. New markers appear
under Ungrouped; move them to a group as usual.

- Objects use RuneLite's native object clickbox. NPCs use the same model
  clickbox projection, including the game's bounding-box picking flag and
  projected interaction tolerance. The outline traces that shape rather than
  the tight mesh silhouette or an enclosing convex hull; non-clickable gaps
  remain outside the marker. The fill, outline and marker click detection
  share the same geometry, updated as the scene moves. Missing clickboxes
  stay hidden. Actual game actions still depend on menu priority and other
  overlapping targets. A ground tile uses its terrain-projected polygon.
- Object markers persist by object ID and selected world tile. Ground tile
  markers persist by location and plane. They hide when outside the scene,
  on another plane, or when the corresponding object is not present.
- NPC markers follow the exact selected live NPC even as it walks. After a
  despawn or reload, the tracker attempts to reacquire a nearby matching NPC
  within eight tiles of the saved location; identical NPCs do not have a
  durable unique identity across sessions.
- World markers use the same colors, fills, labels, visibility, trigger/effect
  rules, groups, saved configurations and JSON exports as screen markers.
  Click triggers use the projected shape instead of its surrounding rectangle and ignore context-menu selection clicks.
- World anchors are locked against Alt-drag and have no Detach control; delete
  the marker to remove it. The main scene is supported, including template
  coordinates in instances (repeated instance chunks may resolve to the
  nearest match). Secondary world views and arbitrary scenery without a
  menu entry or a directly hit object on the selected tile are not covered.

## Saved configurations

The dropdown at the top of the sidebar lists all named configurations for the
current RuneLite profile. Your existing markers open unchanged as an
**Unsaved configuration** until you save them with a name.

- **Save** stores the current configuration under its selected name (or asks
  for a name the first time). **Save as** creates an independent named copy;
  an existing name is only overwritten after confirmation.
- Select a saved configuration from the dropdown to load it immediately.
  If the working configuration differs from the saved snapshot, choose
  Save & switch, Discard changes, or Cancel. The current editable workspace
  is still automatically persisted across plugin/client restarts.
- **New** starts a blank workspace for another configuration. Save it under a
  name when ready. The trash icon deletes the selected saved snapshot after
  confirmation, but keeps its current markers open as an unsaved workspace.
- Each snapshot includes every marker's persistent properties, placement,
  size, relative origin, widget/item anchor and fallback coordinates, imported
  identity, groups, group conditions, enabled states, triggers and ordered
  effects (including waits and fill colors). Marker and group IDs are scoped
  to the loaded configuration; cross-marker effect targets remain intact.
- Temporary visibility/color effects, hover previews, pending waits, and
  sidebar expansion state are not saved. Loading replaces the workspace
  with fresh marker objects, cancels pending effects, and re-evaluates group
  context. Saves use the configured base appearance and visibility, not
  temporary runtime changes.
- Presets are stored locally through RuneLite's per-profile configuration
  system. Use Export/Import to transfer a configuration between profiles. Preset
  commands are disabled while drawing a marker; malformed saved preset data
  is protected from accidental overwrite.

## Context-sensitive groups

- Click **+ Group** to name and create a group. Its header contains a collapse
  button, group name, compact rename (pencil) and delete icons, a marker add
  button, a manual enable checkbox, and a Tab open/Tab closed/Disabled status (Always enabled for Always). Groups are separated by 16 px, and marker cards within a group by a solid 9 px rectangle in the same sidebar background color.
- Open the group and choose **Enable when**. Available conditions are Always,
  Inventory, Equipment, Prayer, Magic, Combat, and Bank open.
  The plugin checks the selected side panel and actual widget visibility on
  client ticks, including whether the panel is hidden or replaced. Bank takes
  precedence over the selected side tab while the main bank interface is visible;
  closing it restores the visible tab context. Bank deposit box and PIN screens
  are not considered the main bank.
- Groups previously using Skills or Quests are preserved but disabled on upgrade,
  with their condition reset to Always. Choose a replacement condition and
  re-enable them when ready.
- Click the **+** in a group's header to create a marker directly in that group.
  It opens the group if collapsed and uses the same screen selection and widget
  anchoring controls as the global plus button.
- To move an existing marker, drag its **≡** handle onto the destination group
  header (even when collapsed), or onto **Ungrouped** to remove its membership.
  The Ungrouped drop target stays available even when empty. The **Group**
  dropdown in the marker's trigger tree remains available as an alternative.
  Moving preserves the marker, its position, colors, rules, and anchor.
- Each marker belongs to at most one group. Group collapse affects only the
  sidebar. Group disabling hides all of its markers and prevents new automatic
  rules from firing from them; it does not overwrite their own show/hide,
  color or runtime values. A marker hidden individually remains hidden when
  its group reactivates. Already-started effect sequences continue independently;
  their changes are visible when the group is active again. The explicit Test
  button remains usable for configuring and testing a rule, including when the
  group is inactive, except for paused tab rules with no tab-specific group.
- Rename or delete groups using the icons next to the group name. Deleting a group moves its
  markers to Ungrouped, without deleting markers, rules, or effects.
- Groups, conditions, and membership are saved per RuneLite profile. Old
  markers are automatically Ungrouped; the global plus button starts
  Ungrouped. Configuration import preserves saved groups and membership. A group plus button creates markers directly in that group.

Example: create a group called Inventory, choose Inventory tab open, and move
your inventory markers into it. They appear only when that tab is actually
visible. Switch to Magic or hide the side panel and the inventory group hides;
return to Inventory and the group's previously visible markers reappear.

## Rules and effects

Every marker card has a small disclosure chevron immediately left of the
original show/hide icon. Click it to expand or collapse the per-marker tree.

- **+ Trigger** adds a trigger node. All markers can select On click, XP
  drop/gain, On player idle, or On player active. Markers in a tab-specific group can also select Tab open and
  Tab closed; the group condition determines which tab (including Bank).
  Ungrouped markers and Always groups do not offer those trigger options.
  Checkbox enables/disables the rule. XP allows a skill filter and a minimum
  XP increase. Changes save immediately.
- **On player idle** has an Idle game ticks field (minimum 1). The
  rule runs once after the specified number of consecutive stationary,
  non-animating, non-interacting game ticks. Walking, action animations,
  interacting with another actor, or a missing player resets the idle period.
  Client-tick observations catch activity between game ticks; only game ticks
  advance the timer. Each enabled rule counts independently, including on
  hidden markers in active groups. Disabling the rule/group, changing the
  threshold or changing configurations clears its counter. The initial
  player observation establishes a baseline; logout and region loading clear
  idle tracking. Mouse or keyboard inactivity alone is not the trigger.
- **On player active** runs once on the first game tick with observed
  movement, action animation, or actor interaction after at least one
  fully idle game tick. It does not require an On player idle rule or wait
  for that rule's configured threshold. Continuous activity does not
  retrigger it; another idle interval rearms it. Initial observations,
  missing player data and session/configuration changes are not treated
  as activity transitions. Like idle rules, active rules support hidden
  source markers in enabled, active groups and all ordered effects.
- Tab triggers run once per observed change in the visible tab, even if the
  owning marker is individually hidden. Closing rules run before opening
  rules for the incoming context, including when the bank opens/closes.
  Disabled groups and disabled rules do not fire. The initial observed
  context after startup, login, loading or preset/profile switching establishes
  a baseline; it does not fire a synthetic event. Logging out does not count
  as closing a tab. Rules automatically follow a new group condition.
  Existing tab rules are paused (not deleted) when the marker is moved to
  Ungrouped or Always, and resume on a later genuine transition when moved
  back to a tab-specific group.
- On login and Reset marker are retired; those rules/effects are stripped
  from loaded legacy markers and presets, while other rules and effects are
  retained. The former Reset button has been replaced by Export.
- **+ Effect** below that trigger adds an indented child with an effect dropdown,
  a target-marker or target-group dropdown when needed, an optional color picker, and
  up/down/delete controls. Effects run in displayed order. Each trigger owns
  its own independent list.
- **Change fill color** changes the target marker's temporary fill color.
  Choose a color and opacity (0 is transparent; 255 is opaque). The saved
  original fill is unchanged. Reload the saved configuration to restore it.
- **Enable group** and **Disable group** target a named group, rather than
  individual markers. A disabled group suppresses all its markers and
  their automatic triggers; enabling restores each marker's independent
  visibility and still respects the group's Enable when condition.
  These effects change only the live group gate, not its saved default.
  The group header checkbox and status reflect the live state; manual
  checkbox changes set the saved default and clear the temporary override.
  Reloading a configuration restores saved group enable states. Effects
  that already started continue through waits even if their own group
  becomes disabled. Group effects are available when at least one group
  exists. Deleting a group removes effects that target it.
- **Wait X game ticks** has a tick count instead of a marker target. It pauses
  only the current effect sequence. Each activation starts an independent
  sequence using a snapshot of the effect list. Wait uses actual logged-in
  GameTick events, not milliseconds, and resumes on the Nth subsequent tick.
  Multiple waits and simultaneous activations are supported.
  Removing or disabling the source trigger, removing its owner, loading a configuration,
  changing profiles, logging out/hopping or disabling the plugin cancels
  unfinished sequences. Edits to effects apply to subsequent activations.
  The Test button obeys waits too; waits advance only on logged-in ticks.
- **Test** runs the selected rule's effects (even if the trigger is disabled),
  except paused tab rules without a tab-specific group.
- Remove a trigger to remove its children. Deleting a target marker removes
  effects that pointed to it; renaming does not break ID-based references.
- Multiple triggers per marker are supported. There is no recursive triggering.
- Reloading a saved configuration cancels pending sequences and restores
  its saved visibility and border/fill settings.

## Example: click first marker, reveal second

1. Create Marker 1 and Marker 2. Hide Marker 2 with its normal visibility icon.
2. Expand Marker 1 using its chevron. Add an On click trigger.
3. Add effect 1: Hide marker → Marker 1.
4. Add effect 2: Show marker → Marker 2.
5. Collapse the panel if desired. Click inside Marker 1 in the game or use Test.
6. Marker 1 disappears and Marker 2 appears. Reload a saved configuration to restore both original states.

On click rules now run once on the left-button press inside a marker, even if the mouse moves before release. Movement, held-button drags and mouse release do not trigger additional effects. Normal clicks pass through to the game without synthetic input. Alt-click,
creation clicks and consumed clicks do not run rules. Only the topmost visible
marker with a matching rendered rectangle receives a click trigger. XP, idle and
tab triggers can activate while their source marker is hidden. XP drops are
detected as positive StatChanged XP deltas, not the drawn XP drop widget.
Rule effects alter temporary rendering
state; manual show/hide and color tools change saved native preferences.

### Example with a delay

1. On click: Hide marker → Marker 1.
2. Wait X game ticks → 3.
3. Show marker → Marker 2.

Marker 1 hides immediately; Marker 2 appears on the third subsequent game tick.
Other triggers continue executing during the wait.

The plugin does not generate input, change menus, or modify other plugins'
configuration. Exported files contain only Dynamic Screen Markers configuration data. Review
RuneLite's and Jagex's guidelines before attempting Plugin Hub publication;
visual guidance can be subject to review depending on intended use.

## Validation

All Java source compiled against the RuneLite 1.13.10 client/API with
Lombok delombok and Eclipse Java Compiler (Java 11 target). All 104 automated tests passed and cover
the original v1 rule engine, v2 visibility/effect ordering, native-format parsing,
placement-key copying, runtime-state persistence, widget movement/hiding,
overlay hit bounds, headless Swing card expansion, moving mouse presses, no duplicate activation, input filtering, tick sequencing, fill rendering, cancellation, effect editor parameters, context-sensitive group gates, group persistence, collapsible group cards, grouped creation, validated marker drag-and-drop transfers, bank conditions, independent preset snapshots, placement restoration, startup persistence, saved configuration switching, cancellation and recovery, tab transitions, dropdown filtering, retired-rule migration, portable JSON round trips, collision protection, invalid import rejection and sidebar spacing, including rendered spacer color, item-follow movement, missing/hidden item suppression, duplicate matching, mouse selection and item-anchor persistence, and attachment of existing markers (including selection, cancellation, detach, widget movement, inventory item attachment and movement, duplicate selection, unified checkbox-driven selection, bank item movement, hover highlighting, clipping, bank-side inventory, checkbox contrast, grouped attach-label layout, world menu selection/order/removal, colored names, native clickbox outlines, concave gaps, overlapping clickbox polygons, NPC bounding-box picking and tile projection, NPC identity tracking, player idle movement/animation/interaction detection, independent and rearming idle timers, idle-to-active transitions without repeated or synthetic activations, group gating, idle and active trigger editors, group enable/disable effects, group target validation, temporary state restoration, and group effect UI, waits and portable configuration round trips, and persistence).

A live RuneLite session, native file chooser dialogs and full in-game Alt-drag and
widget-selection, inventory/bank item-follow behavior, world-space menu entries and scene highlights, real fixed/resizable tab switching, and live preset swapping (including RuneLite overlay geometry reload) still require on-device testing. The Gradle wrapper could not download its distribution in this environment; the Gradle launcher
was not exercised in this environment.

## Credits

Original Screen Markers code and UI icons from RuneLite tag
`runelite-parent-1.13.10` under the BSD 2-Clause license:
https://github.com/runelite/runelite/tree/runelite-parent-1.13.10/runelite-client/src/main/java/net/runelite/client/plugins/screenmarkers

Original copyright notices are retained in the derived Java files. The included
RuneLite license applies to the reused code/resources; the added implementation
is also BSD 2-Clause. The Gradle wrapper is from the RuneLite example-plugin
template.
