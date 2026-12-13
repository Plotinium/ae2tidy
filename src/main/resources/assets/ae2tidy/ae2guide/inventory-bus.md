---
navigation:
  title: ME Inventory Storage Bus
  icon: inventory_bus
item_ids:
  - inventory_bus
---

# ME Inventory Storage Bus

<ItemImage id="inventory_bus" scale="3" />

A storage bus that remembers what goes into the chest it faces, and then only lets those things in.

Place it on a cable, facing a chest, tank or any other block a <ItemLink id="ae2:storage_bus" /> works with. It
holds items, fluids and, with Applied Mekanistics, chemicals.

<RecipeFor id="inventory_bus" />

## The Accepted tab

The tab with the chest icon. Everything that shows up in the chest is remembered, however it got there, within a
few seconds. From then on the network may send more of it there.

**A new bus accepts nothing**: put the things in the chest once, or add them by hand. Items already in your drives
do not move by themselves.

* **Add by hand**: with an item in hand, click any cell, shift-click an item in your inventory, or drag one from
  JEI. Right click with a bucket or tank to add its content.
* **Remove**: click an entry that is not in the chest (it looks faded) with an empty hand. An entry that is in the
  chest stays.
* **Prune**: the bin button removes every entry that is not in the chest.

## Forgetting

The button under the access mode, on the left, changes what happens to an entry that leaves the chest:

| Button | Mode | What it does |
|---|---|---|
| Lock | Never forget | Entries stay until you remove them. The default. |
| Clock | Forget after | An entry goes after it has been out of the chest for a while. The button below sets how long: 30 seconds, 1 minute or 5 minutes (default). |
| Bolt | Forget at once | An entry goes as soon as it leaves the chest. Asks first if some entries are not in the chest. |

While the bus forgets, you cannot add by hand, and the empty cells are darker.

Nothing is forgotten while the chest is broken or in an unloaded area. After the chest is replaced, or the world
loads, entries that are not in it are kept until they have been seen in it again. A wait starts again from zero
after a world load.

Careful with autocrafting and "Forget at once": a craft can take all of an ingredient out, and the entry goes with
it.

## The Excluded tab

The tab with the barrier icon. What you set in these slots never enters the chest, is never taken out of it by
the network and does not show in terminals, even when it is already in the chest. Click a slot with an item, or
shift-click one in your inventory, to exclude it. Hover a slot to see how many are in there. Excluding a thing also removes it from the accepted list.

Dragging from JEI into these slots needs the AE2 JEI Integration mod, as with AE2's own storage bus.

## Cards

* <ItemLink id="ae2:capacity_card" /> (up to 5): more excluded slots.
* <ItemLink id="ae2:fuzzy_card" />: one entry per item, whatever its damage, enchantments or other data. This
  also joins all potions, enchanted books and filled backpacks of one kind, in both lists. Installing it merges
  the entries already accepted; removing it does not split them again.

There is no inverter card.

## Other settings

* **Access mode** and **priority** work as on a storage bus. The priority starts at 0.
* A <ItemLink id="ae2:memory_card" /> copies both lists and the settings. A very large accepted list does not fit
  on the card; you are told, and the rest is still copied.
* Breaking the bus loses its accepted list.

## Limits

The accepted list holds up to 2000 entries, fewer if the items carry a lot of data. The counter turns red when it
is full. Server owners can change `maxEntries` and `maxBytes` in `ae2tidy-server.toml`.

AE2 Tidy also improves the [search of the pattern access terminals](pattern-terminals.md).
