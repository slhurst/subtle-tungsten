# Plan: polishing the pages

## Goal

The pages grew one feature at a time, each PR adding the page or card it needed. The result works and is consistent in
its prose, but it shows its history: the career has thirteen pages in one flat row of links, the hub is a column of
cards that says little about the week ahead, half the links and controls are Bootstrap's blue while the rest are the
app's green, wide tables are hard to use on a phone, and nothing tells the user that Continue is working while a week
is played.

This plan is a prioritised list of improvements, each with where it is in the code and a rough size, grouped into
PRs. It's for the user's idea "Make a plan for possible UI polish/improvements".

## How this was surveyed

The app was run from a build of `master` (`106f3878`) with a fresh career at Hull (National League North) and its
first fixture started, and each career page, the main menu, the toss and the match screen were captured at 1280 and
390 pixels wide in a headless browser, in the light theme. The templates (`templates/*.mustache` and `partials/`),
`static/style.css` and the page scripts were read alongside. The dark theme, the end-of-match page, the highlights
reel and a career late in a season weren't looked at, and should be before the work below starts on them.

## Sizes

- **S**: an hour or two; one template or a few CSS rules.
- **M**: half a day to a day; a template and its page model, or one script.
- **L**: several days; a new partial used across pages, or a new page.

## Principles

- **Server-rendered first.** The pages are Mustache with small scripts, and work without scripts where they can (the
  hub's celebrations, the forms). Improvements keep that: sorting a table, say, is a link with a `sort` parameter, as
  the market's is, before it's a script.
- **A page model is a record.** New things on a page are components of its record (`PageModel`), so a page that loses
  one fails a test rather than showing a blank (CLAUDE.md, "Pages").
- **No new framework.** Bootstrap 5 and the app's green stay. The fixes below are mostly about using Bootstrap's own
  variables properly.
- **Other work is in flight.** Staff, the economy, squads and rivalries are being changed by other PRs at the time of
  writing, so items on the staff, stadium, finances and squad pages should be rebased onto those before starting, and
  kept small and local.

## The list

In priority order: first what's broken or inconsistent and cheap to fix, then what makes the career easier to run,
then density, mobile and accessibility, then the match screen.

### 1. Consistency

1. **One colour for links and controls.** The navigation pills, the money tabs, plain links such as the market's
   "Clear" and the match's "Simulate the rest of the match", the board's confidence bar and focus rings on some
   controls are Bootstrap's default blue, while buttons and table links are the app's green. `style.css` sets
   `--bs-link-color-rgb`, but Bootstrap 5.3 reads `--bs-link-color`, `--bs-primary`, `--bs-primary-rgb`,
   `--bs-nav-pills-link-active-bg` and `--bs-progress-bar-bg` separately. Setting those to the green (and the lighter
   green in the dark theme) in the two `:root` blocks fixes every page at once.
   `static/style.css`. **S**, and the most visible improvement in the list.
2. **The page width.** Career pages are 1280 px wide (`.st-career`), the main menu, toss and between-innings pages are
   720 px, and the match is 1280 px (`.st-wide`), so the header's links jump left and right between pages of the same
   career. Make every career-reached page, the toss included, use the career's width for the header, and keep only the
   content of narrow pages narrow. `style.css` (`.st-container` rules) and `partials/header.mustache`. **S**.
3. **Capitals and wording.** Small things a reader notices: the board's "Reach the First round" (the round's label is
   capitalised in the board's Cup target, `careerBoard.mustache`, against "the first round" lower down); "Manager is Unknown: 10 out of
   100" on the board's reputation card; "His wage" in the market, and "him" on a player's page, which should be "their"
   (it also prepares for women's cricket, planned separately in `docs/womens-cricket.md`). Templates `careerBoard`, `careerMarket`, `careerPlayer`,
   `careerMarketPlayer`, and `Transfers`' and `MarketBook`'s messages. **S**.
4. **Confirm what can't be undone.** Resigning from the jobs page asks first (`careerJobs.mustache`,
   `onsubmit="return confirm(...)"`), but the hub's "Resign from Hull" button doesn't (`careerHub.mustache`, the
   "Your job" card), and neither do releasing a player or "Simulate the rest of the match". Use the same confirmation,
   or a Bootstrap modal like `declareDialog.js`'s, for each. **S**.
5. **Clipped controls.** The groundsperson hiring table's seasons select is `width: 6rem` and shows "3 seaso"
   (`careerStadium.mustache`, the `seasons` select); the theme toggle's half-filled circle is cut off at the header's right edge at
   both widths. Widen the select (or say "3 yrs"), and give the toggle a fixed square size. **S**.
6. **Inline styles.** `careerMarket` has seven `style=` attributes, `careerStadium` two, and a few more elsewhere;
   move them to named classes in `style.css` so the same control looks the same on every page. **S**.

### 2. Navigation

1. **Group the career's pages.** The thirteen links in `partials/careerNav.mustache` (from `CareerPages.Page`) wrap to
   four lines on a phone and are in no order a manager would recognise. Group them into five, with the rest a click
   away as the money pages already are (`partials/moneyNav.mustache`):
   - **Club**: Hub, Squad, Market, Board;
   - **Competition**: Fixtures, Tables, Cup, Stats;
   - **Money**: Finances, Tickets, Staff, Sponsors, Stadium (as now);
   - **History**: Season review, Honours, Clubs;
   - **Jobs**.

   `CareerPages.Page` gains its group, `Menu` gives the groups and the active group's pages, and a second row of tabs
   (the `moneyNav` partial made general) shows the active group's pages. On a phone the groups fit one line. **M**.
2. **Link every club and player where it's named.** Club pages exist (`/career/clubs/{id}`) but only the Clubs page
   links to them: the tables, the fixtures, the cup draw, the hub's results and the news name clubs as plain text.
   Players are linked from the squad and market, but not from scorecards or the stats leaders. A small helper on the
   page models (`ClubPages.link`, beside `PlayerPages`) and a partial (`partials/clubLink.mustache`) make each name a
   link. **M**.
3. **The user's own fixtures.** The fixtures page lists every fixture of every division for a week, about 60 lines,
   with the user's own somewhere in the middle (`careerFixtures.mustache`). Put the user's club's fixtures first, in a
   card of their own, then the user's division, then the rest under a collapsed heading for each division; and add a
   "My club's season" view (`?club=mine`) listing all the club's fixtures and results, which is what a manager
   checks most. `CareerFixturesController` and its template. **M**.
4. **A breadcrumb back from deep pages.** A player's page, a market player's page, a scorecard and a club page have no
   way back but the browser's; each gets a small "Back to the squad / the market / the fixtures" link from where it
   was opened (`LastSearch` already does this for the market). **S**.

### 3. The career hub

The hub (`careerHub.mustache`, `CareerHubController`) is the page seen most, and at 1280 px it's a single column of
cards using a third of the width.

1. **Two columns on a wide screen.** The main column has what needs doing: the alerts, Next (with the fixture's
   details), the club's business and the news. A side column has the club at a glance: the division table's few rows
   around the user's club, the last five results as a form strip (W W L W NR), the board's confidence as a bar, the
   bank and the wage bill against budget. Bootstrap's grid (`row`, `col-lg-8`, `col-lg-4`) is enough. **M**.
2. **Say more about the next fixture.** "Your fixture: National League North, Stoke v Hull (50 overs)" could also give
   the week's day, home or away, the opponent's position and form, the pitch the user asked for at home, and how many
   of the user's players are injured or tired, with a link to pick the side. The page model already knows most of
   this (`OwnFixture`, the tables, `PlayerCondition`). **M**.
3. **Before a ball is bowled.** "Position 6 (0 points from 0)" in pre-season, and the board's "League position:
   Helping" with no matches played, read oddly. Show "Not started" until the club has played, in the hub and in
   `careerBoard.mustache`'s confidence breakdown. **S**.
4. **Resign belongs on the board's page.** The "Your job" card holds a red Resign button and two links; move the
   button to the board page (with its confirmation, 1.4) and drop the card, as the board and jobs pages are in the
   navigation. **S**.
5. **News that can be scanned.** News is a list of lines starting "Pre-season:" or "Week 3:". Group it by week with
   the week as a small heading, mark the user's own club's items, and link the clubs and players named (2.2). **S**.

### 4. Feedback and loading

1. **Continue is silent.** Posting Continue plays the world on to the user's next decision, which takes from under a
   second to several seconds a week (`docs/league.md`, "Continue"), and the page does nothing until the next one
   arrives; a second click posts again. Disable the button on submit and show "Playing week 7..." with a spinner. This
   is a few lines of shared script (`static/busy.js`, used by Continue, Play it, Have it simulated, founding a career
   and accepting a job), and works with scripts off as now. **S**.
2. **Say what Continue did.** After Continue, the hub shows the new state but not how far it went. A one-line summary
   at the top ("Played weeks 3 to 5: two wins and a defeat; the transfer window has closed") from what
   `CareerEngine.advance` already records in the news. **M**.
3. **Notices after a form.** Refusals already come back in a `notice` parameter (`docs/league.md`, "Posting a squad or
   market form"). Show successes the same way ("Signed Peter West for 3 seasons", "Ticket prices saved"), as a
   dismissible alert at the top of the page the form returns to, so every form ends with a word about what happened. A
   `notice` partial shared by the career's pages. **M**.
4. **Saving warnings.** `partials/saveWarning.mustache` and the hub's "isn't being saved" alert say the same thing in
   two styles; make them one partial. **S**.

### 5. Tables and information density

1. **Sortable squad and stats.** The market's columns sort by a link in the header (`careerMarket.mustache`); the squad
   (`careerSquad.mustache`) and stats (`careerStats.mustache`) don't, though the squad has twelve figures a manager
   wants to sort by (ability, form, tiredness, contract). Reuse the market's `sort` parameter pattern. **M**.
2. **Explain the badges.** The squad's and market's "O" badge for an overseas player has only a `title` (not shown on
   a phone or read reliably by screen readers); add a key below the table and visually hidden text in the badge.
   Likewise "4d W", "NR", "NRR" and "Pts" in the tables, and "Pot" in the market, get `abbr` elements with titles and a
   key. **S**.
3. **Promotion and relegation zones in the tables.** `careerTables.mustache` highlights the user's club only. Shade
   the promotion places and the relegation places (from `PromotionRelegation`'s numbers for the division), add a form
   column of the last five results, and link the clubs (2.2). The tables spread twelve narrow columns across the whole
   width: use `.st-fit` (`style.css`) so the figures sit next to the names. **M**.
4. **The finances page's long tables.** The cash forecast (`careerFinances.mustache`, "Coming up") is nine rows of
   nine columns of figures; a small line chart of the balance week by week (an inline SVG drawn server-side, as the
   match's worm is drawn in `insight.js`) above the table would say "you'll be fine until the winter" at a glance. The
   ledger and the profit and loss stay as they are. **M**.
5. **The market's interest column.** At a club the market's players don't want to join, every row says "Unlikely", which
   is noise; hide the column's text when it's the same for every row, and say once above the table instead. **S**.

### 6. Mobile

The pages have the viewport meta tag, and wide tables are in `.table-responsive`, but they were laid out for a laptop.

1. **Tall rows in scrolled tables.** On a phone, the squad table's cells wrap (a contract is "Part-time to 2030,
   £19,200 a year" in a narrow cell), so each row is six lines tall and the table scrolls sideways without any sign
   that it does. Set `white-space: nowrap` on cells in `.st-career .table-responsive` tables, shorten the contract to
   "2030, £19.2k" on small screens, and keep the player's name column sticky as the rest scrolls (`position: sticky;
   left: 0`). `style.css`, `careerSquad`, `careerMarket`, `careerStats`. **M**.
2. **The header on a phone.** On the match screen at 390 px, "Career hub" and "Main menu" push the theme toggle off the
   screen. Shorten them to icons with visually hidden labels below 400 px, or move Main menu into the toggle's place
   and the toggle into the menu page. `partials/header.mustache`, `style.css`. **S**.
3. **Navigation on a phone.** With the groups of 2.1, the top row fits; the second row scrolls sideways
   (`flex-nowrap; overflow-x: auto`) rather than wrapping. **S**, after 2.1.
4. **Hit targets.** The table links in the squad and market, the fixture list's "Scorecard", and the stadium page's
   small "Hire" buttons are under 44 px tall; give table rows on a phone a little more padding and make the whole row's
   name cell the link. **S**.
5. **The match screen's controls** are meant to stay at the bottom on a phone (`.action-card` is `position: sticky`
   below 992 px), but the card comes after the batters' cards in the page, so it isn't reached until the user scrolls.
   Check on a real phone whether the order should change below 992 px (`order` in the grid) so Bowl next over is the
   first thing under the scoreboard. `innings.mustache`, `style.css`. **S** to check, **M** if the layout changes.

### 7. Accessibility

1. **Live regions.** The match's score, the commentary and the result of each over change without a page load, and
   only four elements in the templates have `aria-live`. Make the scoreboard's score and the latest commentary line
   polite live regions, so a screen reader hears the over's result, and announce the result of the toss
   (`newMatch.js`). `innings.mustache`, `partials/commentary.mustache`, `app.js`' `revealBalls`. **M**.
2. **Colour alone.** Badges for wins and losses (`latestResults`), the board's "Helping" and "Hurting", and the profit
   or loss in green or red also carry words, which is right; the pitch map and the wagon wheel in the match's insight
   panes rely on colour and dots only. Give those panes a text summary (balls on each length, runs to each zone) under
   a `details` element. `partials/insightPanes.mustache`, `insight.js`. **M**.
3. **Contrast.** Check every text colour in both themes against WCAG AA once 1.1 is done; the secondary text on the
   cream page background (`--st-page-bg`) and the scoreboard's `.muted` labels at 75% opacity on green are the likeliest
   to fail. `style.css`. **S**.
4. **Forms' labels.** The forms surveyed label their fields (the market's search with `for`, the stadium's hiring rows
   with `aria-label`s); a pass over every `<input>` and `<select>` in the templates, the match's dialogs included,
   would confirm none is missed. **S**.
5. **Focus after a reply.** After an over, focus stays on Bowl next over, which is right; after a wicket that needs
   the user's choice of batter, focus should move to the choice. `app.js`, `bowlerPicker.js`. **S**.

### 8. The match screen

The match screen (`innings.mustache`, `app.js`, `insight.js`, `replay.js`) has been polished more than the career's
pages, so the items here are smaller.

1. **The scoreboard's empty figures.** At the start of a first innings it showed "R.P.O. - · Required" with nothing
   required. `innings.mustache` hides the `requiredRpo` span when there's no required rate, but `app.js`'s state update
   shows it whenever `newState.requiredRunRate` is truthy, so the state sent for a first innings has something in
   it. Find what, send nothing, and show "R.P.O." only once a ball is bowled. **S**.
2. **Bowl next over looks disabled.** The button (`#bowlNextOver` in `innings.mustache`) starts `disabled`, a pale green, until
   the page's scripts have loaded and connected; if the connection fails it stays pale with no word. Show
   "Connecting..." and, after a few seconds, a "Reload" link. `app.js`. **S**.
3. **A career match's context.** The scoreboard doesn't say it's a league or cup match, or what's at stake (a win
   that takes the club top). The `Occasion` already has the stakes (`Stakes`); a line under the scoreboard's title
   would say "National League North · Stoke v Hull · a win takes Hull top". **M**.
4. **Between innings and the end of a match.** These pages (`betweenInnings.mustache`, `endMatch.mustache`) weren't
   looked at in the survey; check them at both widths with 1.1 and 1.2 in place.

### 9. Main menu and starting out

1. **The main menu** (`index.mustache`) is four tall cards with large emoji; at 1280 px it's a narrow column with
   empty space on either side. With a career under way, "Resume" and "Career" lead to the same place; show one card for
   the career (with its club, season and week, and its next fixture), and the match cards below. **S**.
2. **Starting a career.** The club picker (`careerNew.mustache`) is a select of 70 clubs with their divisions. A short
   description of each club when chosen (its catchment, ground, budget and the board's expectations, all known from the
   pre-history's beginnings) would help a first-time player choose. **M**.
3. **First-time help.** Nothing says what the career is or what to do first. A dismissible "How the career works" card
   on the hub in the first pre-season, with three or four lines and links (pick your side, the market, ticket prices),
   remembered in `localStorage` as `dismissAlerts.js` remembers alerts. **S**.

## PRs

They're lettered to keep them apart from the list's numbers. Each is independent unless it says so, and each should
be checked at 1280 and 390 px in both themes before merging.

- **Before A.** **A rendering guard** (see "Testing"), on its own, so that every later PR is checked by it.
- **A.** **Colours, widths and clipped controls** (1.1, 1.2, 1.5, 1.6, 6.2, 7.3). CSS and the header; the biggest
  improvement for the least code. It starts by capturing every page in the dark theme too, which the survey didn't,
  as 1.1 and 7.3 set dark-theme colours. 1.1 comes first, as the contrast check (7.3) is of its colours. The market's
  and stadium's inline styles (1.6) wait until the work in flight on those pages has landed.
- **B.** **Wording and confirmations** (1.3, 1.4, 3.3, 3.4, 5.5). 1.4 and 3.4 go together, so Resign is never
  without its confirmation. `Transfers`' and `MarketBook`'s messages are asserted in tests, which change with them.
- **C.** **Busy buttons, notices and the scoreboard** (4.1, 4.3, 4.4, 8.1, 8.2). 8.1 and 8.2 change the match's
  state and script, so `MatchFlowIntegrationTest` covers them.
- **D.** **Grouped navigation and breadcrumbs** (2.1, 2.4, 6.3).
- **E.** **Links to clubs and players** (2.2), then **the fixtures page** (2.3) and **the tables** (5.3).
- **F.** **The hub** (3.1, 3.2, 3.5, 4.2).
- **G.** **Tables on phones, sorting and keys** (5.1, 5.2, 6.1, 6.4).
- **H.** **Accessibility pass** (7.1, 7.2, 7.4, 7.5).
- **I.** **The finances chart** (5.4) and **the match's context line** (8.3).
- **J.** **The main menu and starting out** (9.1 to 9.3), and a look at the pages not surveyed (8.4, 6.5).

## Testing

There are no JavaScript tests (CLAUDE.md), so:

- Each page model change has a controller test asserting the new component is in the model, as the existing career
  page tests do, so a page put together key by key doesn't lose part of itself silently.
- A cheap guard for that risk across every page: a test that renders each career template with its controller's model
  (Spring's `MockMvc` and the real Mustache view) and asserts the page has its expected headings and no section came
  out empty where the model had something for it. It's its own PR, before A. It finds the pages from `CareerPages.Page`
  and the money tabs, so a new page is covered when it joins the menu, and it renders each from its page record
  through `PageModel`, as the controllers do.
- The CSS and layout changes are checked by eye: run the app (README, "Running"), found a career, and capture each
  page at 1280 and 390 px in both themes with a headless browser, as the 3D stage is checked (README, "Key moments in
  3D"). A short `docs/` note or README section on capturing career pages would make that repeatable; a career page
  needs the client cookie, which a headless Firefox profile can be given.
- `MatchFlowIntegrationTest` covers the match screen's flow end to end and must still pass after 8.1 and 8.2.

## Decisions

The user answered the plan's open questions before the work began:

1. **Grouping the navigation.** The five groups of 2.1, with a second row of tabs for the active group's pages, and
   no sidebar. Pages added to the career since the survey join whichever group fits them when D is done.
2. **The hub** becomes a dashboard (3.1, 3.2).
3. **Charts.** The career gets charts, drawn on the server as inline SVG, as nothing else in the app needs a charting
   library and a page with scripts off still shows them. The balance forecast (5.4) is the first; a league position by
   week is the obvious second.
4. **Phones.** The career isn't meant to be played on a phone for now, so the phone layout only has to not break
   badly. 6.1's sticky columns and shortened contracts, and 6.4's larger hit targets, are deferred; 6.2 and 6.3 stay,
   as they're cheap and stop the header and the menu from breaking.

## The rendering guard

`CareerPagesRenderTest` founds a career, plays its first week, and renders every page in the career's menu and the
money pages' tabs, and one of each page they link to (a player, a market player, a club and a scorecard). Each must
have a heading, mark itself in the menu, and have no element that's never meant to be empty (a heading, a list, a
table body, a link) with nothing in it, nor a gap in its writing where a blank key would leave one ("( )", "for .").
It found the cup's and the clubs' pages without a heading, the sponsors' heading only when there were offers, and a
manager's past job with an empty list of seasons.

## What was done

- **A.** Bootstrap's primary, link, focus-ring, pill, list-group, progress-bar, checkbox and slider colours are the
  app's green in both themes (the fills behind white text keep the dark green, as buttons do). The header is 1280 px
  wide on every page, the theme toggle is a fixed square with drawn symbols (the half-filled circle's glyph was
  missing its outline in some fonts), and below 400 px the header's links become symbols with their words kept for
  screen readers. The inline widths of the market's, stadium's and pick page's fields are named classes, and the
  groundsperson's seasons select is wide enough for "3 seasons". The contrast check (7.3) found every pair in AA
  already: secondary text on the cream page is 6.4:1, the scoreboard's 75% labels on the green 5.1:1, the dark
  theme's links on a card 7.7:1, so no colour changed for it.
- **C.** Buttons that start something slow (Play it, Have it simulated, Give it up, Continue, Accept, Start) say what's
  happening and are disabled until the next page comes, through a `data-busy` attribute that `static/busy.js` reads;
  going back to the page restores them. The hub's unsaved warning is the shared partial. The money pages say what a
  change did (`?done=`, from `CareerNotices`) instead of redirecting silently. The scoreboard leaves out a run rate
  before a ball has been bowled and a required rate when nobody is chasing: the blank required rate was an empty
  string, which Mustache treats as present. A match page that hasn't connected within a second says so, and offers a
  reload after eight.
- **D.** The career's pages are in five groups (Club, Competition, Money, History, Jobs), shown as pills, with the
  shown group's pages as tabs beneath (`CareerPages.Group`); a group of one page has no tabs. The money pages' own
  tabs are gone, since Money is now a group, and the academy (#323) is a Club page; the render guard found its actions
  column had no heading, which now has one for screen readers. Pages reached from another (a player from the squad or
  market, a scorecard from the fixtures, a club from the clubs, the pick from the hub) have a way back under the menu.
  On a narrow screen the tabs scroll sideways rather than wrapping.
- **E.** Clubs' names link to their pages from the tables, the fixtures and the cup (amateur clubs, which have none,
  stay plain). The fixtures page puts the user's club's fixtures of the week first and folds each competition's in a
  `<details>`, the user's own open. The tables mark the promotion and relegation places by a bar as well as a tint,
  with a key under the table, add each club's last five results, and spell out their abbreviated headings. Linking
  players from the news and the stats, and clubs from the scorecards, is left for later.
- **F.** The hub is a dashboard: the club's name and week in a slim header, then the week's business on the left, and
  on the right "At a glance" (position, bank, wages against budget, tickets, sponsor, any squad shortage), the board's
  confidence as a bar, the division's table around the club, and its form. News is grouped by week, with the club's
  own news marked. The next fixture says where it's played and how the opponents stand. After Continue the hub says
  what was played on the way (`?from=`), such as "Played weeks 3 to 5: 2 wins and one defeat".
- **G.** The squad sorts by its column headings (name, age, ability, batting, bowling, form, contract), as the
  market's results do, and its caption says how it's ordered. The squad's badges have a key under the table, the
  overseas badge says "Overseas" to screen readers, and the stats' and market's abbreviated headings are spelt out.
  The phone layouts (6.1, 6.4) are deferred, as decided.
- **H.** The pitch map says in words where the over's balls landed (full toss to short, each ball's length named by the server from the bowler's pace, as the commentary names it), as
  the ground's picture already did for the shots; a wicket that needs the user's choice moves focus to the batter
  list. The audit of every `<input>` and `<select>` found each labelled, and the existing live regions (the announcer,
  the charts' readouts, the field editor's counts) cover what changes without a page load. The contrast check (7.3)
  was done in A.
- **I.** The finances page draws the forecast bank balance as a line (`BalanceChart`), written into the page as SVG
  by the server: no script or library, one series so no legend, the zero line and (when the balance comes near it)
  the administration limit labelled where they're drawn, the lowest week marked, each week's figure on hover, a
  sentence for screen readers, and the table under it kept as the exact view. A career match's scoreboard says what
  the match is: its division, or the cup's round, and whether a title, promotion or relegation is at stake
  (`CareerService.matchContext`, from the same `FixtureStakes` that weigh its moments).
- **J.** With a career under way the main menu has one card for it, "Your career", with Resume and a link to start
  another, instead of a Resume card and a Career card that led to the same place. The career's start page says what
  the chosen club is (county or city club, region, founded, catchment, ground and its capacity). In the first
  pre-season the hub has a dismissible "How the career works" note with links to the squad, the market, the ticket
  prices and the board, remembered as the money alerts are. The end of a match (8.4, 6.5) was looked at in both themes
  at 1280 and 390 px with A in place and needed nothing but its headline, which cheered the other side's win
  ("Leicestershire won by 309 runs!") and now does so only for the user's. The innings break wasn't looked at again.
