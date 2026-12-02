# Funken (premium currency) setup

Funken (`✦`) are a premium currency bought in the Tebex shop at a fixed rate of
**1 € = 100 Funken** and spent on the server (e.g. lobby cosmetics). They have no decimals and
cannot be transferred between players.

## 1. Create the currency

Run once, as console or as a player with `surf.transaction.command.currency.admin.create`:

```
currency admin create funken integer "✦" 0 "<gold>Funken" "<gold>✦"
```

Arguments: `<name> <scale> <symbol> <minimumAmount> <displayName> <symbolDisplay>`.

- `funken` is the technical name used by plugins (`Currency.byName("funken")`).
- `integer` is the scale for 0 decimals.
- The symbol must be quoted because `✦` is not a plain word character.
- Display name and symbol display are MiniMessage; adjust the colors as you like.

## 2. Lock transfers

```
currency admin lockTransfers funken
```

Permission: `surf.transaction.command.currency.admin.lock-transfers`
(`unlockTransfers` / `...unlock-transfers` reverts it).

While transfers are locked, every account-to-account transfer of Funken is rejected by the
microservice: `/pay`, `transfer`, `beginTransfer` and `withPendingTransfer*` return
`TransactionResult.TransfersLocked` / `PendingTransactionResult.TransfersLocked`, and players see
"Die Währung Funken kann nicht an andere Spieler überwiesen werden.". Deposits and withdrawals
(buying cosmetics) are unaffected. Plugins can check `Currency.transferable` up front.

Check the result with `currency admin list` (`Überweisbar: false`).

## 3. Tebex packages

Each package runs one console command on a Paper or Minestom server that has surf-transaction
installed. Disable "player must be online" for these commands: deposits are UUID based and work
for offline players.

| Package      | Price   | Command                                                              |
|--------------|---------|----------------------------------------------------------------------|
| 250 Funken   | 2,50 €  | `transaction admin deposit {id} funken 250 {transaction}-funken250`   |
| 500 Funken   | 5,00 €  | `transaction admin deposit {id} funken 500 {transaction}-funken500`   |
| 1000 Funken  | 10,00 € | `transaction admin deposit {id} funken 1000 {transaction}-funken1000` |
| 2000 Funken  | 20,00 € | `transaction admin deposit {id} funken 2000 {transaction}-funken2000` |
| 5000 Funken  | 50,00 € | `transaction admin deposit {id} funken 5000 {transaction}-funken5000` |

Syntax: `transaction admin deposit <uuid> <currency> <amount> <reference>`

- `<uuid>`: the player's UUID (`{id}` in Tebex for online-mode stores). Dashed and undashed UUIDs
  are both accepted; player names are not.
- `<reference>`: unique per credited package. A deposit is credited **at most once per reference**;
  running the same command again replies "Die Referenz ... wurde bereits gutgeschrieben" and
  changes nothing. The `-funkenXXX` suffix keeps two different packages in the same Tebex basket
  (same `{transaction}`) apart. Do not allow a quantity above 1 on these packages, otherwise
  further units share the reference and are not credited.
- Reusing a reference with a different player, amount or currency is rejected as a conflict.
- Permissions: `surf.transaction.command.transaction.admin.deposit` and
  `surf.transaction.command.transaction.admin.funken` (the console has both).

The guarantee is enforced by the database (the transaction identifier is derived from the
reference and is unique), so it also holds with several microservice instances.

### When a deposit fails

If the microservice is unreachable, the command fails and logs
`Failed external deposit '<reference>' ...; it can be retried with the same command`.
Tebex does not re-run a command because it failed, so run the logged command again from the
console. Because of the reference this is always safe, even if the first attempt was credited
after all.
