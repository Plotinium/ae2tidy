# ME Inventory Storage Bus

The same is in game, in AE2's guide: hover the bus and hold G.

A storage bus that remembers what goes into the chest it faces, and then only lets those things in.

Craft it from an ME Storage Bus and an Engineering Processor. Place it on a cable, facing a chest, tank or any
other block a storage bus works with. Items, fluids and, with Applied Mekanistics, chemicals.

## The Accepted tab

Everything that shows up in the chest is remembered, however it got there. From then on the network may send
more of it there. **A new bus accepts nothing**: put the things in the chest once, or add them by hand.

- **Add by hand**: click any cell with an item in hand, shift-click an item in your inventory, or drag one
  from JEI. Right click with a bucket or tank to add its content.
- **Remove**: click an entry that is not in the chest (it looks faded) with an empty hand. An entry that is in
  the chest stays.
- **Prune** (bin button): removes every entry that is not in the chest.

The bus learns on its own schedule, a few seconds at most. Items already in your drives do not move by
themselves.

## Forgetting

The top button after the access mode cycles through:

| Mode | What it does |
|---|---|
| Never forget (lock) | Entries stay until you remove them. The default. |
| Forget after (clock) | An entry goes after it has been out of the chest for 30 seconds, 1 minute or 5 minutes (default). |
| Forget at once (bolt) | An entry goes as soon as it leaves the chest. Asks first if some entries are not in the chest. |

While the bus forgets, you cannot add by hand, and the empty cells are darker.

Nothing is forgotten while the chest is broken or in an unloaded area. After the chest is replaced, or the world
loads, entries that are not in it are kept until they have been seen in it again. Mind that a five minute wait
starts again from zero after a world load.

Careful with autocrafting and "at once": a craft can take all of an ingredient out, and the entry goes with it.

## The Excluded tab

Things listed here never enter the chest, are never taken out of it by the network and do not show in terminals,
even when they are already in it. Click a slot with an item, or shift-click one in your inventory, to exclude
it. Hover a slot to see how many are in the chest. Excluding a thing also removes
it from the accepted list. Capacity cards add rows. Dragging from JEI into these slots needs the AE2 JEI
Integration mod, as with AE2's own storage bus.

## Cards

- **Capacity card** (up to 5): more excluded slots.
- **Fuzzy card**: one entry per item, whatever its damage, enchantments or other data. This also joins all
  potions, enchanted books and filled backpacks of one kind, in both lists. Installing it merges the entries
  already in the accepted list; removing it does not split them again.

There is no inverter card.

## Other settings

- **Access mode** and **priority** work as on a storage bus. The priority starts at 0.
- **Memory card**: copies both lists and the settings. A very large accepted list does not fit on the card; you
  are told, and the rest is still copied.
- Breaking the bus loses its accepted list.

## Limits

The accepted list holds up to 2000 entries, fewer if the items carry a lot of data. The counter turns red when
it is full. Server owners can change `maxEntries` and `maxBytes` in `ae2tidy-server.toml`.

# Pattern access terminals

AE2 Tidy also improves the search of the pattern access terminals: AE2's, its wireless versions, and those of
ExtendedAE if it is installed. You need nothing but the terminal you already have.

With a version of AE2 or ExtendedAE whose terminal screen has changed, the game starts as usual and that terminal
simply has none of this.

## Words in any order

Every word you type has to be there, in any order, whole or in part: `planks oak` finds Oak Planks. The words are
looked for in the name of the pattern provider and in what each terminal already searches: what the patterns make
on AE2's terminals, and on ExtendedAE's whatever its search mode says.

To get the terminals' own search back, set `wordSearch = false` in `config/ae2tidy-client.toml`.

## Exact search

The crosshair button on the left shows only the patterns that match what you typed, packed together. On AE2's
terminals they are grouped under the name of their providers; on ExtendedAE's each provider keeps its own rows and
its locate button. With nothing typed you see the normal view. The button stays as you left it until you close the
game.

Empty slots are hidden while you search this way. Shift-clicking a pattern from your inventory still works as
without the button.

## Broken patterns

The diamond button appears only when some pattern no longer works, for instance because a mod or a recipe was
removed. It shows those patterns alone; type a provider's name to narrow them down. Shift-click does not insert
anything in this view. When the last one is gone, the normal view comes back.

The terminal only knows the providers it is showing: with the option that hides full providers, their broken
patterns are not counted.

