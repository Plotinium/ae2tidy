---
navigation:
  title: Pattern Terminal Search
  icon: ae2:pattern_access_terminal
---

# Pattern Terminal Search

AE2 Tidy improves the search of the <ItemLink id="ae2:pattern_access_terminal" />, its wireless versions, and the
pattern terminals of ExtendedAE if it is installed. There is nothing to craft: use the terminal you already have.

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

See also the [ME Inventory Storage Bus](inventory-bus.md).
