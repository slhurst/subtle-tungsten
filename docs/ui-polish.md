# The pages: how they are, and what's left

The career is designed for desktop widths. It isn't meant to be played on a phone for now, so a narrow screen only has
to not break badly.

## Principles

- **Server-rendered first.** The pages are Mustache with small scripts, and work without scripts where they can.
  Sorting and filtering are links with parameters before they're scripts.
- **A page model is a record.** New things on a page are components of its record (`PageModel`), so a page that loses
  one fails a test rather than showing a blank (CLAUDE.md, "Pages").
- **No new framework.** Bootstrap 5 and the app's green. Charts are inline SVG drawn on the server, with no charting
  library, so a page with scripts off still shows them.

## Current state

### Look

- Links, controls and focus rings are the app's green in both themes, through Bootstrap's own variables. Text colours
  pass WCAG AA in both.
- The header is 1280 px wide on every page. Field widths are named classes in `style.css`.
- The pages are kept quiet. A card is a hairline panel with no shadow. Links are underlined only in running text: in
  a table, a list of facts, a heading or the navigation the line comes with the pointer. A table's headings and a
  fact's label are smaller or greyer than what they name.
- What's as usual recedes, and what isn't stands out: the squad greys a steady, settled, fresh player's words
  (`td[data-v]`), marks a contract that ends with the season in amber, and shows a status only for a player who can't
  be picked. An explanation that's only sometimes wanted is folded under its question (`details.st-more`).
- A long list that's wanted only sometimes is folded too: the market's finer filters (open when one is in use,
  `MarketPage.refined`) and the candidates for a coach's or the groundsperson's job. Whoever holds a job is a line,
  not a list of facts.
- The match page has its settings in two places: how fast balls are replayed, with the ways out of playing ball by
  ball, on a line under the action; and the 3D moments and sound on the pictures' card.
- The same goes for the finances' week-by-week forecast and ledger, a player's loan form, the team sheet's rules, the
  match page's auto-play options and its list of the sides, and the paragraphs of rules that opened the staff, ticket
  and board pages.
- Nothing is said twice on a page: the hub's alerts are for money and sponsors, and the transfer window is in the
  club's business; the board's targets are in the list of what moves its confidence. A week's many sponsors' deals
  are one line of news (`HubDashboard.news`).
- The main menu is one card with a row for each thing to do.
- Short things don't each take a line of the wide page: a long list is set in columns (`st-cols`: the cup's winners,
  a season's movement), small tables sit side by side (`st-grid`: a season's final tables), the achievements are
  tiles (`st-tiles`), and a season's champions follow one another in their cell (`st-flow`).
- A wide table of players (`st-rows`) keeps each row to one line. A long list of facts about one thing runs in two
  columns (`st-two`).
- The squad, team sheet and market show every column without scrolling sideways from a 1100 px window up (a laptop at
  125%), since a table's scroll bar is at its foot, off the screen, and a column past the card's edge looks lost. Below
  1400 px those tables are set smaller with closer columns, and their card has less padding. A contract is its last
  season and wage, with part-time marked `PT`; the market shows a player's style as the squad does, not their bowling
  in words; the team sheet's captaincy figures sit before the captain's mark, in its column. Below 1100 px the market's
  role and club, and the sheet's names, wrap before anything scrolls.

### Navigation

- The career's pages are in five groups (Club, Competition, Money, History, Jobs), shown in the header beside the
  brand, with the shown group's pages as one row of tabs beneath it (`CareerPages.Group`, `partials/header`,
  `partials/careerNav`). A new page joins whichever group fits it.
- Pages reached from another have a way back under the menu. A link says where it was with `from=`, and `BackLink`
  only leads back to pages it knows.
- Clubs are linked from the tables, fixtures, cup, stats, scorecards and news, and players from the squad, market,
  stats, scorecards and news. Amateurs have no pages. News is stored as plain text, and `NameLinks` finds the names
  when it's shown: of two players with one name the user's own is linked, and otherwise neither.
- The fixtures page puts the user's fixtures of the week first and folds the rest by competition.
  `/career/fixtures?club=mine` lists the club's season, and is where a pitch is asked for.

### The hub and pages

- The hub is a dashboard: the week's business and news on the left, and the club at a glance on the right. It says
  what Continue played, and explains the career in the first pre-season.
- The tables mark promotion and relegation places, show form, and chart the user's position week by week
  (`PositionChart`). The finances page charts the forecast bank balance (`BalanceChart`).
- The squad sorts by its headings, shows each player's style as a scorecard abbreviates it (the sport's `StatBook.style`:
  cricket's batting hand and bowling, "RHB RFM", spelt out on hover), and its badges and abbreviations are explained.
- The main menu has one card for a career under way.

### Feedback

- Slow buttons say what they're doing and are disabled until the next page (`data-busy`, `static/busy.js`).
- A form that changes something says so on the page it returns to. The address carries only a code and ids
  (`CareerNotices`).
- What can't be undone asks first (`data-confirm`, `static/confirm.js`).
- A match page that can't connect says so and offers a reload.

### Accessibility

- Inputs are labelled, changes made without a page load are announced, the pitch map and wagon wheel have words, and a
  wicket that needs a choice moves focus to it.

## Testing

- No JavaScript test covers the pages, so each page model change has a controller test.
- `CareerPagesRenderTest` renders every career page and fails on a missing heading, an empty element or a gap left by a
  blank key. A new page is covered when it joins the menu; a page or view reached another way needs adding.
- CSS and layout are checked by eye at 1280 px in both themes, and the wide tables at 1100 px.

## What's left

### Phones, when the career is meant for them

- Squad, market and stats tables: keep the name column in place as they scroll sideways.
- Bigger hit targets for table links and small buttons.
- Check on a real phone that Bowl next over is within reach on the match screen.

### Suggested from reading the pages

These came from reading the templates and stylesheets, not from playing, so each wants checking by eye first. Roughly
in order of worth.

- **Mark the sorted column.** The squad, market and stats tables sort by their headings, but only the caption says
  which order is shown. The heading in use could carry `aria-sort` and a small arrow, still drawn on the server.
- **Keep the hub's Next card first.** Celebrations and the latest results come before it, so Continue, Play it and
  Pick your side move down the page from week to week. First in its column, the main button stays put, as the match
  page's action card does.
- **Shortcuts in the career.** The match page has single keys (`shortcuts.js`) and no career page has any. One for the
  hub's main button would make playing through a season quicker.
- **Table headings that stay in view.** The headings of the squad, market and stats tables scroll away. A
  `.table-responsive` wrapper scrolls on its own, which stops `position: sticky`, so it would have to go at the widths
  where the table already fits (1100 px up).
- **Defer the match page's scripts.** `innings.mustache` loads its scripts in the head, each holding up the page, and
  starts from `onload`. With `defer`, which keeps their order, the scoreboard the server drew is shown first.
- **An over's decisions together.** Batting, how each batter plays is set under the batters on the left, and Bowl next
  over is in the action card on the right. The action card could hold both.
- **The main menu's matches as a list.** Continue a match is a `select` of ids and names, with details that `home.js`
  keeps in step. A row for each match, a link with its format and progress, needs no script and no id.
- **Explanations that need a pointer.** Some things are said only in a `title` (which way a heading sorts, "Ends with
  the season", a style spelt out), which a keyboard or a touch screen never shows. The squad's key has some; the rest
  could join it, or fold under `details.st-more`.
- **A word on the theme toggle.** It goes from system to light to dark behind one icon, so what a press does is a
  guess. It could have a word beside it, as Main menu has.

### Smaller things

- The position chart applies a points deduction to every week, as deductions aren't dated.
- Refusals, and the board's answer on wages, still show text taken from the `notice` parameter (capped at 300
  characters). Codes, as `CareerNotices` uses, would stop a crafted link putting words on a page.
- A form posted from a player's page loses `from`, so its way back becomes the usual one.
