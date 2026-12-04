# Chat link filter

The chat finds links once, in `ChatLinks` (`core/core-client/.../chat/util/links.kt`). The link
filter (`LinkPreChatProcessor`) and the clickable links of rendered messages (`updateLinks`) both
use it, so a link the filter does not see is never made clickable.

Players with `CorePermissions.Chat.BYPASS_FILTER` are not filtered.

## What counts as a link

- anything with a scheme (`https://…`, `ftp://…`),
- anything starting with `www.`,
- an IPv4 address, optionally with port (`1.2.3.4:25565`),
- a host with a known top level domain after its first label (`castcrafter.de`, `free.sbs`).

A link ends before trailing sentence punctuation, closing brackets and quotes
(`. , ; : ! ? ) ] } > ' "`). In `(https://castcrafter.de),` the link is `https://castcrafter.de`.

A host that contains characters no host has (`https://castcrafter.de,evil.com`) is no usable host.
Such a link is always blocked and never clickable.

### Known top level domains (policy)

The known top level domains are every ASCII top level domain of the Public Suffix List, plus every
ISO 3166 country code, `uk`, `eu`, `ac`, `su`, and `web`, `server`, `gaming` (not delegated, but
links before the list was complete). The list is the resource
`core/core-client/src/main/resources/dev/slne/surf/core/core/client/chat/util/top-level-domains.txt`.
Its header says where it comes from. Update it when new top level domains matter.

The filter fails closed on purpose. Links on rarely used top level domains that scam links like
(`.sbs`, `.party`, `.quest`, `.cfd`, …) are links and are blocked. The price is that a few words
are top level domains too. `das.ist`, `ok.cool` and `jetzt.haus` count as links. Plain `word.word`
text without a known top level domain (`ok.danke`, `z.B`, `1.21.4`) is still no link.

Labels after a known top level domain belong to the host. `castcrafter.de.evil.party` has the
host `castcrafter.de.evil.party`, never just the allowed `castcrafter.de`. This holds even when
the last label is no known top level domain (`castcrafter.de.evil.zzqq`).

## Allowlist

`allowedDomains` in the chat config lists hosts, optionally with a path prefix:

- `castcrafter.de` allows `castcrafter.de` and its subdomains (`shop.castcrafter.de`). It does not
  allow `evilcastcrafter.de`.
- `twitch.tv/castcrafter` allows that path and the paths below it (`twitch.tv/castcrafter/videos`).
  It does not allow `twitch.tv/castcrafterx` or `twitch.tv/other`.

A path with a `.` or `..` segment never matches a path prefix. This also covers percent-encoded
segments (`%2e`) and segments between backslashes or encoded slashes. Browsers resolve these
segments, so `discord.gg/castcrafter/../invite` would open `discord.gg/invite`.
