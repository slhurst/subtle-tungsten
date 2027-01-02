# Several careers

A browser can keep up to five careers (`CareerRepository.MAX_CAREERS`; each is megabytes on the server's disk). One is
open at a time. `/career/menu` (`CareerListController`) lists them, the one that's open first and then the last played,
with the club, manager, whose game it is, how far it has got and when it was last played. From there any can be carried
on with, deleted, or, once open, downloaded. Starting or uploading a career adds it to the list and opens it.

## One open, not an id in every address

The career's pages, their links and every service that changes a career take only the client, and only the career that's
open is in memory. Putting an id in each address would have changed all of them, and held several whole worlds in memory
for a client with several tabs. What it would have given is safety from a tab left open on another career, which comes
instead from each form saying which career it's of:

- Every form on a career's page includes `partials/careerField`, the id from `CareerPages.Menu.careerId`.
- `web.CareerShown`, a filter, binds it to `CareerRepository.SHOWN` while the request is handled.
- `CareerRepository.update` checks it once it holds the client's lock, and refuses with a 409 (`StaleCareer`) if another
  career is open. It's checked there, not before, as a request can wait seconds for the lock while the career changes.

A form without the field is refused as soon as the client has two careers, so a forgotten one can't act on the wrong one.
`SeveralCareersPagesTest` fails on any that lacks it. Following a link in an old tab only shows the career that's open.

## Which is open

The one last opened or changed (`StoredCareer.lastPlayed`), so nothing else records it and deleting the open one opens
the last played of the rest. A career this version can't read comes after any it can, so that it doesn't keep the
client from the others. The list is read without loading any career, so it works when the open one is damaged.

A career with a change that couldn't be saved can't be left until it is (`CurrentUnsaved`), as only the open one is in
memory.

## In the store

`careers.db` has a `career` table that lists each client's careers. Snapshots and results are kept under a career's key,
in the column still called `client_id`. A career from when there was one each keeps the client's id as its key, and is
listed the first time its client is seen (`SqliteCareerStore.careers`): none of its rows change, so an older version of
the app still finds it. Any other's key is its own id. A key may be the client's credential, so no page is given one.

## Its matches

A match of a career is told by the token it was started with, made from the career's id and the fixture's
(`CareerService.tokenFor`), which an uploaded career's matches are given too. So deleting a career deletes the matches
of every fixture it has played or is playing, with their super overs, and no other career's nor a match outside one.
The exceptions are a career saved by another version, which can't say what its tokens were, and the finished matches of
one uploaded before its matches had tokens: what isn't found stays in the main menu's list.

A match being played for a career that isn't open isn't shown, as its pages would take their links back, ground and
records from the wrong career. Its address leads to the list, which says which career it's in, and carrying on with that
one goes to the match.

What the browser remembers of a career (the records and season moments seen, alerts dismissed, the last market search)
is kept under the career's id, so careers don't share it. That the first steps have been dismissed is the user's, and is.
