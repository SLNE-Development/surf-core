# Translations

Every player-facing text of surf-core is a **translation key** with a German and an English text.
This document is the recipe for converting a feature; `friends` is the finished reference
(`core/core-common/src/main/resources/i18n/friends/*.yml`, `core-client/.../friends/**`).

Console and log texts stay English and are **not** translated. Permission nodes, command names and
command arguments are not texts either (arguments become English, see plan §5).

## 1. How it works

```
jar: i18n/<feature>/de.yml, en.yml ──seed──▶ microservice ── table "surf-core".translations
                                                │  RPC findAllTranslations / setTranslation
                                                ▼
every server: SurfTranslations.bundle (defaults of the jar + texts of the database)
                │   cache/translations.json for starts without the microservice
                ▼
Translator: player language → German → the key itself
```

- **Source of truth** is the table `translations` (`language`, `key`, `text`, `edited`,
  `updated_at`) in the schema `surf-core` (`SURF_CORE_SCHEMA_CORE`), owned by the microservice.
- **Defaults** ship in the jar. On start the microservice inserts every key that is missing and
  refreshes texts nobody edited (`edited = false`) whose default changed. A text edited with
  `/surfcore i18n set` (or by a web interface, which must set `edited = true`) is never
  overwritten.
- **Clients** (Paper, Minestom, Velocity; feature `i18n`, loaded right after `core`) load the
  defaults of the jar, then `plugins/<plugin>/cache/translations.json`, then everything from the
  microservice (which rewrites the cache). Without a microservice a server starts with the cache
  or, on its very first start, with the defaults.
- **Live changes**: the microservice publishes `{"type":"translation","language":"de","keys":[…]}`
  on the Redis pub/sub channel `surf-core:changes` after every edit; every server reloads exactly
  those keys. A missing or empty `keys` list means "every key of that language"
  (`/surfcore i18n reload` sends one per language). This is the `translation` type of the shared
  change bus `Changes` (`docs/change-events.md`, builder `ChangeTypes.translation`).

## 2. Converting a feature, step by step

1. **Create the files** `core/core-common/src/main/resources/i18n/<feature>/de.yml` and `en.yml`.
   All features keep their texts in core-common, because that jar is part of every platform plugin
   and of the microservice (which seeds them). The build lists the folders in `i18n/index.txt`
   automatically; nothing else to register.
2. **Move every text**: for each `buildText { … }`, `sendText { … }`, `info("…")`,
   `failCommand("…")`, `notice("…")`, help entry, hover and button of the feature:
   - add a key to `de.yml` with the German text **verbatim** (same words, same punctuation, same
     colours, written as tags; see §4),
   - add the same key to `en.yml` with an English text (same placeholders, same tags around the same
     parts),
   - replace the code with a lookup (§5).
3. **Pass the receiver's language** everywhere a message is built. Functions that built a
   `Component` for "the player" now take the receiver's `UUID` (and call
   `SurfTranslations.language(uuid)`) or a `language: String` parameter. Never build one message
   and send it to several players: render it per receiver (see `FriendConnectionNotifier.announce`).
4. **Constants become keys**: `val NOT_FRIENDS_MESSAGE = buildText { … }` becomes
   `const val NOT_FRIENDS_KEY = "friends.argument.not-friends"` and is rendered where the receiver
   is known.
5. **Tests**: call `TestTranslations.load()` in a `@BeforeEach` (core-client tests) and pass a
   language; assert German texts unchanged and add an English assertion where it helps.
6. Run `./gradlew :surf-core-core-common:test` — `TranslationFilesTest` fails on a missing
   language, a key in only one language, different placeholders between the languages, a key not
   starting with `<feature>.`, or a malformed text.
7. Grep the feature for leftover German: `grep -rn '\(info\|error\|success\|warning\|primary\|spacer\|variableKey\|variableValue\)("' <dirs>`.

## 3. Key names

`<feature>.<area>.<name>`, lowercase, words separated by `-`:

- `<feature>` is the folder name (`friends`, `chat`, `clan`, `essentials`, …). Shared texts are
  `common.*` (`common/de.yml`), the i18n admin texts `i18n.*`.
- `<area>` groups by command or situation: `help`, `argument`, `request`, `list`, `info`,
  `remove`, `notify`, `admin`, `menu`, … Use the subcommand name where there is one.
- `<name>` says what the text is, not what it says: `already-friends`, `empty`, `title`,
  `entry-online`. Pairs seen by both sides end in `-executor` / `-target`. Buttons and their
  hovers: `accept-button`, `accept-hover`.
- Help lines: `<feature>.help.<subcommand>` and `<feature>.help.title`; admin action
  descriptions: `<feature>.admin.help.<action>`.
- One key per complete message (prefix included). Do not glue a message from several keys unless
  one part is a button or hover (§5).

## 4. Text format

The texts use ICU-style placeholders and surf-api colours as tags. Parsing never fails: anything
malformed stays literal, and `TranslationFilesTest` reports it.

| Write | Means |
|---|---|
| `<info-prefix/>` `<success-prefix/>` `<warning-prefix/>` `<error-prefix/>` `<prefix/>` | surf-api's `appendInfoPrefix()` etc. (command conventions §4: success / failure / neutral) |
| `<primary>…</primary>` `<secondary>` `<info>` `<note>` `<success>` `<warning>` `<error>` `<key>` `<var>` `<spacer>` `<dark>` | the colour of `primary(…)`, …, `variableKey(…)` (`key`), `variableValue(…)` (`var`), `spacer(…)`, `darkSpacer(…)` (`dark`); the innermost colour wins |
| `<bold>` `<italic>` `<underlined>` `<strikethrough>` | decorations, they add up with the colour |
| `<smallcaps>…</smallcaps>` | the text in surf-api's `toSmallCaps()` (write it normally, `Freunde`, not `ꜰʀᴇᴜɴᴅᴇ`) |
| `{player}` | a placeholder (§5); names are letters, digits, `_`, `.`, `-` |
| `{count, plural, one {# Anfrage} other {# Anfragen}}` | plural by CLDR rules of the language; `#` is the count formatted for the language (`1.000` / `1,000`); selectors `zero one two few many other` and exact `=0`, `=1`; `other` is required |
| `\<` `\{` `\}` `\\` | a literal `<`, `{`, `}`, `\` |
| a line break | a new line in chat (start the next line with its prefix again) |

Example (`friends.request.already-friends`):

```yaml
friends.request.already-friends: '<error-prefix/><error>Du bist bereits mit </error>{player}<error> befreundet.</error>'
```

was

```kotlin
buildText { appendErrorPrefix(); error("Du bist bereits mit "); append(target.displayName()); error(" befreundet.") }
```

Placeholder values:

- a `Component` (display names, buttons) is inserted **unchanged** and does not take the colour
  around it — that is why the text closes `</error>` before `{player}`;
- a `Number` is formatted for the language and can drive a plural;
- anything else is inserted as plain text and takes the colour around it (`<var>{name}</var>`).

**YAML quoting**: write texts in single quotes `'…'`; an apostrophe inside is doubled (`''`). For a
text with line breaks use double quotes and `\n` — inside double quotes a text escape needs two
backslashes (`\\{`). Every file is a flat map of full keys; comments (`#`) are welcome.

Keep the German texts verbatim even where the grammar is odd ("Aktuell sind 1 deiner Freunde
online"); fixing German wording is a separate change. English may use plurals where German did not.

## 5. Code

Package `dev.slne.surf.core.core.client.i18n` (core-client):

```kotlin
// receiver known as UUID (players on this server)
SurfTranslations.translate(uuid, "friends.notify.online", "player" to displayName)
val language = SurfTranslations.language(uuid)          // setting, then client, then "de"

// receiver is an Audience (Player, CommandSender, console)
sender.sendTranslated("friends.remove.not-friends")
sender.translate("common.command.player-not-found")     // Component
sender.language()

// language already known
SurfTranslations.translate(language, "friends.request.self")
SurfTranslations.translator.raw(key, language)          // plain text without rendering (patterns, hover warnings)
```

- **Buttons, hovers, clicks** cannot be written in a text. Translate the button as its own key and
  pass it as a component placeholder:
  ```kotlin
  SurfTranslations.translate(language, "friends.request.already-received",
      "player" to target.displayName(),
      "accept" to SurfTranslations.translate(language, "friends.request.accept-button")
          .clickEvent(ClickEvent.runCommand("/friend accept ${target.username}")))
  ```
  A hover is `.hoverEvent(SurfTranslations.translate(language, "…-hover", …))`.
- **Command help** (`CommandHelp`, `HelpEntry`) and **admin action descriptions**
  (`PaperAdminAction(…, description)`): put the key where the German text was
  (`"friends.help.add"`). A help text that is a known key is translated for the sender, anything
  else is shown as written. These keys must be plain texts (no tags, no placeholders).
- **Command failures**: `failCommand(sender.translate(key))` (component overload on every platform),
  shared commands return `failure(component)`; `CommandOutcome.Failure` carries a component.
- **Argument errors**: pass the key into the argument and translate with the sender in `parse`
  (`FriendsPlayerArgument(…, NOT_FRIENDS_KEY)`).
- **Lists and maps inside a message**: the YAML stays a flat key → text map (no YAML lists or
  maps). Build the list in code with surf-api's helpers and insert it as one component
  placeholder: `Iterable.joinToComponent { … }` (", "), `joinToComponentNewLine(prefix) { … }`
  (one line per element with —), `Map.joinToComponent(keyFormatter, valueFormatter)`, or in a
  builder `appendCollection` / `appendCollectionNewLine` / `appendMap`. Each element's text comes
  from its own key (`network.list.entry`), the frame from another
  (`'<info-prefix/><info>Online: </info>{players}'`). Do not hand-roll join loops.
- **Paginated lists**: `translatedPagination(language) { title { append(translate(…)) }; rowRenderer { … } }`
  (page buttons translated) and check `unknownPageMessage(language, page, size)` first — surf-api's
  own "Unbekannte Seite" is German only.
- **Confirmations**: `translatedConfirmation(language, question, warningText, click)` instead of
  `CommandMessages.confirmation`.
- **Dates and durations**: `moment.formatDateTime(language)` (pattern in
  `common.time.date-time-pattern`), `duration.formatDuration(language)` (instead of
  `CommonComponents.formatTime`).
- Shared texts of `CommandMessages` exist as `common.command.*`; add more there when a second
  feature needs the same text.

## 6. Player language

- Client language: `de_*` → `de`, everything else → `en` (`Languages.ofLocale`).
- Overridden by the setting `language:override` (`AUTO`, `DE`, `EN`) in `/settings`
  (category "Allgemeines").
- Lookup order for a key: the player's language, then German, then the key itself (so a missing
  text shows up as `friends.foo.bar` in game instead of failing).
- Consoles and command blocks get German.

## 7. Editing texts live

- `/surfcore i18n set <language> <key> <text>` (`/surfcorevelocity i18n set …` on the proxy,
  permission `surf.core.admin.i18n.set`) stores the text as edited and every server shows it within
  moments. A malformed text is refused; placeholders that differ from the other language are stored
  with a warning.
- `/surfcore i18n reload` (`surf.core.admin.i18n.reload`): every server loads all texts again, for
  edits made in the database directly.
- Editing the table directly (web interface): set `edited = true`, `updated_at = now()`, then
  publish `{"type":"translation","language":"<language>","keys":["<key>", …]}` on
  `surf-core:changes`.

## 8. Checklist per feature

- [ ] `i18n/<feature>/de.yml` and `en.yml` with every text of the feature
- [ ] no German string literal left in the feature's code (log texts English)
- [ ] every message rendered for its receiver's language
- [ ] help titles/descriptions and admin descriptions are keys
- [ ] `./gradlew :surf-core-core-common:test` (key parity) and the feature's tests green
- [ ] in game: the messages read the same in German as before, and in English with an English client
