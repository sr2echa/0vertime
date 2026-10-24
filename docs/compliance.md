# Branding, copy and store compliance

Positioning: Overtime is a screen time limiter (Productivity / Tools). The card game is an optional twist inside it, used to make limits stick, and it is limited harder than the screen is.

## Words
Use: limit, lock, hand, commit, bonus minutes, spent, pause play, focus board, saved minutes.
Never in UI, store copy, notifications or server strings: bet, wager, casino, jackpot, win money, gamble (the support-line text in Settings and Pause is the one allowed mention, because it names a helpline).

## Always say, wherever the game is mentioned
- Optional and separate from your limits.
- Minutes only. No money, no cash value, nothing can be bought or sold.
- You can pause it, and hands are capped per day.

## Harm limits (these are product features, list them in the store description)
- Hands per day: default 3 (1, 3, 5 or no cap). Lowering applies now, raising applies next day. Enforced on the phone for solo hands and on the server for pool hands.
- Pause play 24h / 7d / 30d, no early exit. A pause is never shortened; the phone holds it and the server mirrors it for pool play.
- Solo hands work offline with no account; a free account only adds the shared pool, friends and the focus board.
- Lost minutes stay lost until 06:00. No way to buy them back.
- A confirm tap before committing all minutes of an app.
- Support line: 1-800-GAMBLER (US), ncpgambling.org. Add local lines per market before launch.

## Store declarations (do not hide the mechanic)
- Content-rating questionnaires: declare a simulated card game, no real-money wagering, no purchasable in-game currency. Expect a simulated-gambling rating (likely 17+ / Mature).
- Google Play: `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, device admin, `QUERY_ALL_PACKAGES` and a `specialUse` foreground service each need a declaration and a short video showing the user-facing purpose. No accessibility service is used on purpose.
- App Store (later): Screen Time API entitlement, same rating answers.

## Hard rules
Minutes are never purchasable, transferable between accounts, or convertible to anything. Any change to this needs a new ADR.
