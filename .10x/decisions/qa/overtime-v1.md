# QA: overtime-v1
Server: 17 tests pass (engine 7, HTTP 10). Android: 3 unit tests pass (minute format, 06:00 day key, blackjack totals).
Emulator (Pixel 10 Pro, API 37) walk-through with screenshots against the design: welcome, intros, limit, picker, tune, permissions overview, usage access, overlay settings, device-admin dialog, all-set check, ready, home, warn, locked, app detail (dark + light), Play intro, account (email code, dev server), hub overview/pool/friends, friend profile, commit, hand, win, lose, pause, settings.
Real behaviour confirmed: Chrome opened past its limit gets covered by the lock screen; a full hand round-trips (deal, hit/stand, settle) and raises the app limit and moves the pool; daily cap blocked a 4th hand.
Bugs found and fixed this pass: lock never re-shown after first dismissal (stale `showing` flag), footer under the gesture bar, coin stack covering its label, centred slot pushed to the bottom.
Not covered: 15-minute notification delivery, real 06:00 rollover, reboot restart, OEM battery kills, tablets/landscape/font scaling, release (minified) build, Postgres, Docker.
