# Downloading and uploading a career

A career is kept by the client id in a browser's cookie, so clearing cookies loses it. It can be downloaded as a file
from the list of careers (`/career/menu`), once it's the one open, and uploaded on the page that starts a career (`/career/new`), in the same
browser or another.

## What's in the file

`persistence.CareerFile`: a header, an HMAC-SHA-256 signature, and gzipped JSON holding

- the career, as `CareerMapper.encode` writes it, so a new career component is carried without touching this. Only a
  file of the mapper's own format version is read: an older or newer one is refused with a message saying which, as
  older saves aren't brought up to date (see `docs/sports-framework.md`);
- the history of its fixtures, as the career store has it, which the scorecards come from. A history over
  `CareerFiles.MAX_HISTORY` (about twenty seasons) loses its oldest fixtures, so a download can always be uploaded;
- the matches the user's fixtures of the week are being played in, as `MatchMapper` writes them.

The weekly snapshots kept for going back after a mistake aren't included, and neither are single matches, which aren't
part of a career. No client id is in the file.

## Uploads are untrusted

- Only a file signed with the server's key is read. The mappers trust what they read, and a hand-made career could ask
  for any amount of work from a server others are using, which checking every field wouldn't reliably stop. The
  signature is checked before anything is uncompressed or parsed.
- The key is `career-files.key`, beside the careers database, made when first needed. A file only uploads to a server
  with the key that signed it: keep the two together, and copy the key to move careers between servers.
- Uploads are limited in size (`CareerFile.MAX_BYTES`, and the multipart limits in `application.properties`), and only
  two files are made or read at once.
- Everything in a file is decoded before anything of the client's changes. The upload joins the client's other careers
  (`docs/several-careers.md`), and is refused if they have as many as they may.
- The upload is a form post, which another site can't make with the client's cookie.

## Taking a career in

`CareerFiles.upload`, under the career's lock and then each match's:

- Each match is given an id the client isn't using (`MatchRepository.adopt`), and the career's fixtures are pointed at
  it, so none of the client's matches is overwritten, and the token that starting it in this career would have
  given it, so that it's deleted with the career.
- The career gets a new `id`, so that matches started, or weeks played ahead, for the career it came from (or for an
  earlier upload of the same file) aren't taken for its own.

A file isn't tied to a browser: whoever has it has a copy of the career, on a server with its key.

An old file can be uploaded to go back to it, and a match not yet tossed gets a fair coin rather than the career's.
The game is for one person, so neither is guarded against.
