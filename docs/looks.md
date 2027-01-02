# Looks and motion

The pages can wear one of several looks, chosen with the header's **Look** button, and in every look but the classic
one they move. This is how both are put together, and how to keep, change or drop a look.

## Looks

- A look is one stylesheet, `static/looks/<name>.css`, with every rule under its name on the root element
  (`html[data-st-look=<name>]`, written with CSS nesting), and its fonts in `static/fonts/<name>/`. So a look can be
  dropped by deleting its stylesheet, fonts, `<link>` and list entry, and none can change another.
- **Classic** has no stylesheet: it's the pages as `style.css` and the page stylesheets draw them, which the looks
  leave alone. `ui-polish.md` describes it.
- `partials/head.mustache` sets `data-st-look` on `<html>` before the stylesheets load, from
  `localStorage["st-look"]`, so a page never flashes another look. The first look in its list is what a new visitor
  sees. `looks/looks.css` holds what the looks share: the Look button's list (`partials/header.mustache`) and the
  marks in the shared templates that only some looks show.
- A look restyles Bootstrap through its variables and the app's (`--st-*`), in both themes: a look has its own light
  and dark.
- The fonts are open-licensed (SIL OFL) and served by the app, each look's with its licence beside it, so nothing is
  fetched from anywhere else.
- `/dev/moments` holds itself to the classic look (`data-st-fixed-look` on its `<html>`), as its pictures are compared
  with saved ones (`screenshot-comparison.md`).

### Hooks in the templates

A look is only CSS, so what it needs from a page is a hook every other look draws as before:

- `.st-brand-mark` is the header's drawn ball (`--st-ball`, `--st-ball-seam`); Classic shows the emoji instead.
- `.st-tab-line` (under the shown page's tab) and `.st-pill` (behind the shown group) are elements of their own, so
  that they can slide from one tab to the next as the page changes.
- `.st-result` is the end page's result, with `data-st-won` when the user's side won.
- On the hub, `.st-hub-head` is the heading with the club's name, and `.st-sub` the words beside a figure in "At a
  glance", so that a look can set the figure large.
- A mark only one look shows is hidden by that look's stylesheet everywhere else: Pavilion's crest on the hub
  (`.pv-only`), and the mown stripes its ground is filled with (`#pvMown`, a pattern in `partials/ground.mustache`
  that nothing else refers to).

## Motion

`static/motion.css` and `static/motion.js` are shared by every look but Classic: the root element has
`data-st-motion` where things may move. The looks tune the motion through custom properties (`--st-ease-out`,
`--st-ease-spring`, `--st-dur-1` to `--st-dur-3`, `--st-confetti` and the rest at the top of `motion.css`), but what
moves and when is the same in all of them. `motion.css` is loaded before the looks, so a look's value wins without
having to out-specify it. The scoreboard's glow at a flourish is named the same way (`--st-glow-four` and the rest,
keyframes of `atmosphere.css` unless a look names its own, or `none`: Almanack is print, and doesn't glow).

- **Between pages:** a cross-document view transition (`@view-transition`, written by the head's script so that it
  can depend on the look, and put on the page or taken off it when the look is changed, as the page being left has
  to ask for it too). The header and the row of tabs stay still, the tab's line and the group's pill slide, and
  the page under them fades up. A browser without it just loads the page. One that gives a transition up, as
  Chromium does when the next page is some four seconds in being drawn, says so by rejecting a promise, which the
  head's script catches so that it isn't reported as an error.
- **As a page loads:** its cards and alerts come up one after another. The animation fills backwards only, so a card
  at rest has no transform to hold what's fixed inside it (a 3D moment over the whole window).
- **On the match page:** the scoreboard's figures roll over, a batter's score swells as it changes, the over's newest
  ball pops into its row, commentary slides in, a four sends a sheen across the scoreboard and a wicket a flash, a six
  and a milestone throw confetti, fielders walk to a new field, and the button play was waiting on rings when it's
  ready.
- **Elsewhere:** confetti cannons for a win of the user's and for a celebration on the hub (once, which a look
  with nothing moving leaves for one that does), a chart's line drawn from its start, the toss's coin, dialogs and
  folded parts opening, and a change of theme or look opening out from its button.

Two rules keep it safe:

- **`motion.js` only watches.** It marks what has just changed (`MutationObserver`) and never changes what the page
  says: `app.js` and the browser tests read figures back from the page, so a figure holds its new value from the
  start, and the old one is a ghost laid over it. The scripts that change the page know nothing of it, and a page
  works the same without it.
- **Less motion means none.** Everything that moves in `motion.css` is inside
  `prefers-reduced-motion: no-preference`, and `motion.js` asks `moving()` before it starts anything. A look's own
  transitions are either inside it too (Almanack's) or take their time from `--st-dur-1` to `--st-dur-3`, which the
  look then sets to nothing for someone who has asked for less (Pavilion's and Floodlit's). The browser tests hold
  each look to it (`e2e/tests/looks.spec.js`).

The browser tests open the pages in Classic, all but the looks' own (`browser-tests.md` has why). One that
measures where something is waits for the page's animations to finish first (`e2e/tests/batting.spec.js`), and one
that chooses a look waits for it to be worn before leaving the page, as a look that moves puts the next one on a
moment after the click.

## Choosing between them

The three new looks are options to choose from: **Pavilion** (club green, cream and gold), **Floodlit** (a night match
on television) and **Almanack** (ink and paper). To keep one, make it the first in the head's list, and delete the
others' stylesheets, fonts, `<link>`s and list entries; with one look left the Look button can go, or stay as the way
back to Classic.
