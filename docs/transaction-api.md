# Transaction API (surf-core 3.0.1)

The transaction feature (formerly surf-transaction) follows the same API shape as every other
feature since 3.0.1: one entry point `SurfTransactionApi` and one per-player capability
`TransactionCapability`, both in `dev.slne.surf.core.api.transaction`
(see [api-conventions.md](api-conventions.md) §1–4). 3.0.0 shipped the old surf-transaction shape
as an exception; that exception is gone. This page is the design and the migration table.

## Shape

```kotlin
// network-wide
val funken = SurfTransactionApi.findCurrency("funken")
val coins = SurfTransactionApi.defaultCurrency
val account = SurfTransactionApi.findAccount(accountId)
val tx = SurfTransactionApi.findTransaction(identifier)

// one player (SurfPlayer implements TransactionCapability)
val player = SurfCoreApi.player(uuid)
player.balance(coins)
player.deposit(100.toBigDecimal(), coins)
player.transfer(10.toBigDecimal(), coins, receiver = SurfPlayer(other).defaultAccount())
player.withPendingWithdrawal(50.toBigDecimal(), funken) { id -> shop.deliver(id) }
```

### `SurfTransactionApi` (network-wide)

| Group        | Members |
|--------------|---------|
| Currencies   | `defaultCurrency`, `currencies` (incl. disabled), `enabledCurrencies`, `findCurrency(name)` |
| Accounts     | `findAccount(accountId)`, `findAccountByName(name)`, `defaultAccount(uuid)`, `findAccountsByOwner(owner)`, `createAccount(owner, name)`, `deleteAccount(account)` |
| Balances     | `balance(account, currency, ignoreDisabled)`, `cachedBalance(uuid, currency, ignoreDisabled)` |
| Immediate    | `deposit(account, initiator, …)`, `withdraw(account, initiator, …)`, `transfer(initiator, sender, amount, currency, receiver, …)` |
| Pending      | `beginDeposit` / `beginWithdrawal` / `beginTransfer`, `withPendingDeposit` / `withPendingWithdrawal` / `withPendingTransfer`, `withPendingDepositDecision` / `withPendingWithdrawalDecision` / `withPendingTransferDecision` (all account-based, same parameters as before) |
| Transactions | `findTransaction(identifier)`, `commitTransaction(identifier)`, `rollbackTransaction(identifier)` |

Immediate bookings take an optional `identifier` (the idempotency key; for a transfer the
sender side's, the receiver side's is derived from it). When the answer of the microservice is
lost (request timeout, lost connection) they throw `TransactionOutcomeUnknownException` with the
identifiers: reconcile with `findTransaction`, or repeat the call with the same `identifier`,
which books at most once. Admin bookings (`/surfcore transaction add|remove`) carry the admin's
UUID as `initiator` (the console: the nil UUID `00000000-0000-0000-0000-000000000000`).

`identifier` was added in 3.1.0. The 3.0.x signatures without it stay as HIDDEN overloads on
`SurfTransactionApi` and `TransactionCapability` (each call gets a fresh identifier), so plugins
compiled against 3.0.x keep linking instead of failing with `NoSuchMethodError`;
`TransactionBinaryCompatibilityTest` guards them. New code never sees these overloads.

There are no transaction listeners in the public API: balance, currency and payment events stay
internal Redis events of surf-core, exactly as in 3.0.0.

### `TransactionCapability` (one player, default account)

Only `val uuid` is abstract; every member delegates to `SurfTransactionApi` and uses the player's
default account and the player's UUID as initiator:

`defaultAccount()`, `accounts()`, `createAccount(name)`, `balance(currency)`,
`cachedBalance(currency)`, `deposit`, `withdraw`, `transfer`, `beginDeposit`,
`beginWithdrawal`, `beginTransfer`, `withPendingDeposit`, `withPendingWithdrawal`,
`withPendingTransfer`, `withPendingDepositDecision`, `withPendingWithdrawalDecision`,
`withPendingTransferDecision`.

These names are unique across all capabilities of `SurfPlayer`.

### Domain objects and results (kept)

`Currency`, `CurrencyScale`, `Account` (with its member operations), `Transaction` (with
`commit()`, `rollback()`, `refresh()`, `senderAccount()`, `receiverAccount()`), `TransactionData`,
`TransactionState`, `PendingTransactions.DEFAULT_TIMEOUT`, the sealed results
(`TransactionResult`, `PendingTransactionResult`, `TransactionCommitResult`,
`TransactionRollbackResult`, `AccountCreationResult`, `PendingExecutionResult`, …),
`PendingExecutionDecision`, `PendingRollbackPolicy`, `PendingReservationTimeoutException` and
`CurrencyDisabledException` are unchanged.

Removed: their static lookups (`Currency.byName`, `Account.byId`, …), the HIDDEN binary-compat
overloads (3.0.1 is a source and binary break for the transaction API anyway), and
`Account`'s `Transactional` supertype (`account.deposit(account, …)` repeated its receiver;
use `SurfTransactionApi.deposit(account, …)`).

## Old → new

| 3.0.0                                                     | 3.0.1                                                                     |
|-----------------------------------------------------------|---------------------------------------------------------------------------|
| `TransactionUser.byUuid(uuid)` / `TransactionUser[uuid]`  | `SurfPlayer(uuid)` / `SurfCoreApi.player(uuid)` (`TransactionCapability`) |
| `surfPlayer.transactionUser`                              | `surfPlayer` itself                                                       |
| `audience.transactionUser()` / `transactionUserOrNull()`  | `SurfPlayer(uuid)` from the platform player (`player.surfPlayer` etc.)    |
| `user.userUuid`                                           | `player.uuid`                                                             |
| `user.getDefaultAccount()`                                | `player.defaultAccount()` / `SurfTransactionApi.defaultAccount(uuid)`     |
| `user.getAllAccounts()`                                   | `player.accounts()` / `SurfTransactionApi.findAccountsByOwner(uuid)`      |
| `user.createAccount(name)`                                | `player.createAccount(name)` / `SurfTransactionApi.createAccount(uuid, name)` |
| `user.getAccountByName(name)`                             | `SurfTransactionApi.findAccountByName(name)`                              |
| `user.deleteAccount(account)`                             | `SurfTransactionApi.deleteAccount(account)`                               |
| `user.balance(c)` / `cachedBalance(c)`                    | `player.balance(c)` / `player.cachedBalance(c)`                           |
| `user.deposit/withdraw/transfer(…)`                       | `player.deposit/withdraw/transfer(…)` (same parameters)                   |
| `user.begin*/withPending*/withPending*Decision(…)`        | same names on `player` (same parameters)                                  |
| `user.deposit(account, initiator, …)` (the `Transactional` overloads), `account.deposit(account, …)` | `SurfTransactionApi.deposit(account, initiator, …)` (same for every `Transactional` member) |
| `Currency.default()`                                      | `SurfTransactionApi.defaultCurrency`                                      |
| `Currency.all()`                                          | `SurfTransactionApi.currencies`                                           |
| `Currency.allEnabled()`                                   | `SurfTransactionApi.enabledCurrencies`                                    |
| `Currency.byName(name)` / `Currency[name]`                | `SurfTransactionApi.findCurrency(name)`                                   |
| `Account.byId(id)`                                        | `SurfTransactionApi.findAccount(id)`                                      |
| `Account.byName(name)`                                    | `SurfTransactionApi.findAccountByName(name)`                              |
| `Account.create(owner, name)`                             | `SurfTransactionApi.createAccount(owner, name)`                           |
| `Transaction.byIdentifier(id)`                            | `SurfTransactionApi.findTransaction(id)`                                  |
| `TransactionService.find/commit/rollback(id)`             | `SurfTransactionApi.findTransaction/commitTransaction/rollbackTransaction(id)` |
| `CurrencyService.defaultCurrency/currencies/getCurrencyByName` | `SurfTransactionApi.defaultCurrency/currencies/findCurrency`         |
| `AccountService.getAccountByAccountId/getAccountByName/createAccount` | `SurfTransactionApi.findAccount/findAccountByName/createAccount` |
| `TransactionUserService`, `AccountAccess`, `Transactional`, `@InternalTransactionApi` | removed                                         |
| `TransactionCapability.transactionUser`                   | removed; the capability has the members directly                          |

Imports of the removed types (`…transaction.user.*`, `…transaction.account.AccountAccess`,
`…transaction.transactional.Transactional`) go away; everything else keeps its package.

## Also in 3.0.1: `CorePlayerInfoProvider` removed

`dev.slne.surf.core.api.paper.CorePlayerInfoProvider` was a static holder (`setInstance` /
`getServerInfo`) with a nested `ServerInfo(serverName, serverDisplayName, serverRegion)`. It broke
§1 and §4, and none of its data needs a new type or capability:

- server name and display name are the player's current server, which `PresenceCapability`
  already exposes;
- the region was the Bukkit world environment of a player on *this* Paper server (the provider
  returned `null` for every other player), a platform fact that §4 keeps out of the API.

| 3.0.0                                                     | 3.0.1                                                                     |
|-----------------------------------------------------------|---------------------------------------------------------------------------|
| `CorePlayerInfoProvider.getServerInfo(uuid)`              | `SurfPlayer(uuid).currentServer` (`PresenceCapability`) / `SurfPresenceApi.currentServer(uuid)` |
| `serverInfo.serverName`                                   | `currentServer?.name` / `SurfPresenceApi.currentServerName(uuid)`         |
| `serverInfo.serverDisplayName`                            | `currentServer?.displayName`                                              |
| `serverInfo.serverRegion` (`"Overworld"`/`"Nether"`/`"End"`) | Paper: `Bukkit.getPlayer(uuid)?.world?.environment`                    |
| `CorePlayerInfoProvider.setInstance(…)`, `DefaultCorePlayerInfoProvider` | removed (nothing to wire)                                  |

No code in the SLNE-Development org called it (crownclash has an unrelated class of the same
name); the surf-gitbook page `surf-core/entwickler/plattform-apis.md` still documents it.

## Implementation

- `SurfTransactionApiImpl` (`core.client.transaction.api`, `@AutoService(SurfTransactionApi::class)`)
  delegates to the client objects `ClientCurrencyService`, `ClientAccountService`,
  `ClientTransactionService` and `BalanceCache`, which are referenced directly.
- `CoreTransactionApi` (core-common) extends `SurfTransactionApi` with what the domain objects
  need internally (account member changes); its companion is the unguarded client instance.
