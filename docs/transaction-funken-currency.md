# Funken (premium currency) setup

Funken (`✦`) are a premium currency bought in the Tebex shop at a fixed rate of
**1 € = 100 Funken** and spent on the server (e.g. lobby cosmetics). They have no decimals and
cannot be transferred between players.

Since surf-core 3.0 the commands are part of the `transaction` feature of surf-core
(`/surfcore transaction …`, Paper and Minestom); before, they were `/currency admin …` and
`/transaction admin …` of surf-transaction (mapping in [command-migration.md](command-migration.md)).

## 1. Create the currency

Run once, as console or as a player with `surf.core.admin.transaction.currency.create` (plus
`surf.core.admin` to see `/surfcore`):

```
surfcore transaction currency create funken integer "✦" 0 "<gold>Funken" "<gold>✦"
```

Arguments: `<name> <scale> <symbol> <minimumAmount> <displayName> <symbolDisplay>`.

- `funken` is the technical name used by plugins (`SurfTransactionApi.findCurrency("funken")`).
- `integer` is the scale for 0 decimals. The scale is a booking rule: an amount with more decimals
  than the scale allows (`deposit … funken 250.5 …`, `/pay … 1.5` in an integer currency) is
  rejected, never rounded. Balances are displayed truncated to the scale.
- The symbol must be quoted because `✦` is not a plain word character.
- Display name and symbol display are MiniMessage; adjust the colors as you like.

Admin transactions in the currency need the node `surf.core.transaction.currency.funken` (§3);
the servers declare one such node per currency when they load the currencies.

## 2. Lock transfers

```
surfcore transaction currency lock funken
```

Permission: `surf.core.admin.transaction.currency.lock`
(`unlock` / `surf.core.admin.transaction.currency.unlock` reverts it).

While transfers are locked, every account-to-account transfer of Funken is rejected by the
microservice: `/pay`, `transfer`, `beginTransfer` and `withPendingTransfer*` return
`TransactionResult.TransfersLocked` / `PendingTransactionResult.TransfersLocked`, and players see
that the currency cannot be transferred to other players. Deposits and withdrawals (buying
cosmetics) are unaffected. Plugins can check `Currency.transferable` up front.

Check the result with `surfcore transaction currency list`.

## 3. Tebex packages

Each package runs one console command on a Paper or Minestom server that runs surf-core with the
`transaction` feature switched on. Disable "player must be online" for these commands: deposits
are UUID based and work for offline players.

| Package      | Price   | Command                                                                 |
|--------------|---------|-------------------------------------------------------------------------|
| 250 Funken   | 2,50 €  | `surfcore transaction deposit {id} funken 250 {transaction}-funken250`   |
| 500 Funken   | 5,00 €  | `surfcore transaction deposit {id} funken 500 {transaction}-funken500`   |
| 1000 Funken  | 10,00 € | `surfcore transaction deposit {id} funken 1000 {transaction}-funken1000` |
| 2000 Funken  | 20,00 € | `surfcore transaction deposit {id} funken 2000 {transaction}-funken2000` |
| 5000 Funken  | 50,00 € | `surfcore transaction deposit {id} funken 5000 {transaction}-funken5000` |

Syntax: `surfcore transaction deposit <uuid> <currency> <amount> <reference>`
(before 3.0: `transaction admin deposit …` with the same arguments).

- `<uuid>`: the player's UUID (`{id}` in Tebex for online-mode stores). Dashed and undashed UUIDs
  are both accepted; player names are not.
- `<reference>`: unique per credited package. A deposit is credited **at most once per reference**;
  running the same command again replies that the reference was already credited and changes
  nothing. The `-funkenXXX` suffix keeps two different packages in the same Tebex basket
  (same `{transaction}`) apart. Do not allow a quantity above 1 on these packages, otherwise
  further units share the reference and are not credited. References credited before 3.0 stay
  credited (same table).
- Reusing a reference with a different player, amount or currency is rejected as a conflict.
- Permissions: `surf.core.admin.transaction.deposit` and `surf.core.transaction.currency.funken`
  (the console has both).

The guarantee is enforced by the database (the transaction identifier is derived from the
reference and is unique), so it also holds when a command is run twice on different servers.

### When a deposit fails

Whenever a deposit fails (microservice or RabbitMQ unreachable, no answer within the RabbitMQ
request timeout, a database error, the server stopping meanwhile), the server logs at SEVERE
`Failed external deposit '<reference>' ...; retry it with: surfcore transaction deposit <uuid> <currency> <amount> <reference>`
(`Interrupted ...` when the server stopped). The command waits for the microservice up to the
RabbitMQ request timeout (60 s by default), not the 10 s of interactive commands. Tebex does not
re-run a command because it failed, so run the logged command again from the console. Because of
the reference this is always safe, even if the first attempt was credited after all. An amount
with more decimals than the currency allows is rejected before anything is booked and logged as
`Rejected external deposit ...`; credit such a package by hand.
