#!/usr/bin/env python3
"""
HD Selective Signal -- reference implementation + backtester.
Same rules as app/src/main/java/com/example/domain/engine/SelectiveSignalEngine.kt

Usage (Windows/Mac/Linux, Python 3.8+, no extra packages):
    python backtest.py --symbol BTCUSDT --days 30 --payout 0.80
    python backtest.py --csv eurusd_1m.csv --by-hour          # forex real-market data
    python backtest.py --csv eurusd_1m.csv --no-filters       # A/B: old logic
Data: Binance public 1-minute candles (real market data).
Trade model: enter at close of the signal candle, win if the NEXT 1m candle closes in the signal direction.
"""
import argparse, json, math, sys, time, urllib.request

# ---------- indicators ----------
def ema_series(v, p):
    k = 2.0 / (p + 1); out = [v[0]]
    for x in v[1:]:
        out.append(x * k + out[-1] * (1 - k))
    return out

def atr_last(c, p=14):
    trs = []
    for i in range(len(c) - p, len(c)):
        h, l, pc = c[i][1], c[i][2], c[i - 1][3]
        trs.append(max(h - l, abs(h - pc), abs(l - pc)))
    return sum(trs) / p

def rsi_last(closes, p=14):
    gains = losses = 0.0
    for i in range(1, p + 1):
        d = closes[i] - closes[i - 1]
        gains += max(d, 0); losses += max(-d, 0)
    ag, al = gains / p, losses / p
    for i in range(p + 1, len(closes)):
        d = closes[i] - closes[i - 1]
        ag = (ag * (p - 1) + max(d, 0)) / p
        al = (al * (p - 1) + max(-d, 0)) / p
    if al == 0: return 100.0
    return 100.0 - 100.0 / (1.0 + ag / al)

def aggregate(c, f):
    start = len(c) % f; out = []
    for i in range(start, len(c) - f + 1, f):
        g = c[i:i + f]
        out.append((g[0][0], max(x[1] for x in g), min(x[2] for x in g), g[-1][3]))
    return out

def zones(c, a, kind):
    """kind='low' -> support zones, 'high' -> resistance zones. returns list of (price, touches)"""
    pv = []
    for i in range(3, len(c) - 3):
        if kind == 'low':
            if all(c[i][2] < c[i - j][2] and c[i][2] < c[i + j][2] for j in (1, 2, 3)): pv.append(c[i][2])
        else:
            if all(c[i][1] > c[i - j][1] and c[i][1] > c[i + j][1] for j in (1, 2, 3)): pv.append(c[i][1])
    pv.sort(); res = []; cur = []
    for p in pv:
        if cur and p - cur[-1] > 0.4 * a:
            res.append((sum(cur) / len(cur), len(cur))); cur = []
        cur.append(p)
    if cur: res.append((sum(cur) / len(cur), len(cur)))
    return [z for z in res if z[1] >= 2]


# ---------- market-regime filters (mirror MarketFilters.kt) ----------
USE_FILTERS = True
MIN_ER, MAX_ER, MAX_WICK_NOISE, MAX_ATR_RATIO, MIN_ATR_RATIO = 0.22, 0.85, 0.68, 2.0, 0.45

def efficiency_ratio(closes, n=10):
    if len(closes) < n + 1: return 0.5
    net = abs(closes[-1] - closes[-1 - n])
    path = sum(abs(closes[i] - closes[i - 1]) for i in range(len(closes) - n, len(closes)))
    return 0.0 if path <= 1e-12 else net / path

def atr_n(c, p):
    m = min(p, len(c) - 1)
    if m <= 0: return 0.0
    trs = []
    for i in range(len(c) - m, len(c)):
        h, l, pc = c[i][1], c[i][2], c[i - 1][3]
        trs.append(max(h - l, abs(h - pc), abs(l - pc)))
    return sum(trs) / m

def regime_ok(c, up):
    n = len(c)
    if n < 25: return True, ""
    closes = [x[3] for x in c]
    er = efficiency_ratio(closes, 10)
    if er < MIN_ER: return False, "choppy"
    if er > MAX_ER: return False, "over-extended"
    t = c[-8:]
    noise = sum((max(x[1] - x[2], 1e-12) - abs(x[3] - x[0])) / max(x[1] - x[2], 1e-12) for x in t) / len(t)
    if noise > MAX_WICK_NOISE: return False, "wick noise"
    slow = atr_n(c, min(30, n - 1))
    if slow > 1e-12:
        r = atr_n(c, 5) / slow
        if r > MAX_ATR_RATIO: return False, "spike"
        if r < MIN_ATR_RATIO: return False, "dead"
    recent = sum(closes[-10:]) / 10; before = sum(closes[-20:-10]) / 10
    if up and recent <= before: return False, "drift down"
    if (not up) and recent >= before: return False, "drift up"
    return True, ""

# ---------- engine ----------
# candle = (open, high, low, close) ; list oldest -> newest, all CLOSED
def evaluate(c):
    n = len(c)
    if n < 150: return ("WAIT", 0, ["not enough candles"])
    closes = [x[3] for x in c]
    e20 = ema_series(closes, 20); e50 = ema_series(closes, 50)
    a = atr_last(c)
    if a <= 0: return ("WAIT", 0, ["flat market"])
    L, P = c[-1], c[-2]
    price = L[3]
    sep = e20[-1] - e50[-1]; slope = e50[-1] - e50[-11]
    up = sep >= 0.35 * a and slope > 0 and price > e50[-1]
    dn = -sep >= 0.35 * a and slope < 0 and price < e50[-1]
    if not (up or dn): return ("WAIT", 0, ["no clean trend"])
    d = "UP" if up else "DOWN"
    s = 1 if up else -1
    reasons = []; score = 20; reasons.append("trend")
    if USE_FILTERS:
        ok_r, why = regime_ok(c, up)
        if not ok_r: return ("WAIT", score, ["regime: " + why])
        reasons.append("regime")
    if abs(sep) >= 0.7 * a: score += 0   # reserved (kept equal to Kotlin)
    # higher timeframe (5m EMA9 vs EMA21)
    h = aggregate(c, 5)
    hc = [x[3] for x in h]; h9 = ema_series(hc, 9)[-1]; h21 = ema_series(hc, 21)[-1]
    if s * (h9 - h21) <= 0: return ("WAIT", score, ["5m trend disagrees"])
    score += 15; reasons.append("5m aligned")
    # pullback to EMA20 zone
    last4 = c[-5:-1]
    counter = sum(1 for x in last4 if (x[3] < x[0] if up else x[3] > x[0]))
    if up: touched = min(x[2] for x in c[-5:]) <= e20[-1] + 0.5 * a
    else:  touched = max(x[1] for x in c[-5:]) >= e20[-1] - 0.5 * a
    if counter < 1 or not touched: return ("WAIT", score, ["no pullback"])
    score += 15; reasons.append("pullback")
    # trigger candle
    rng = max(L[1] - L[2], 1e-12); body = abs(L[3] - L[0])
    if up:
        wick = min(L[0], L[3]) - L[2]
        bull = L[3] > L[0]; engulf = (P[3] < P[0]) and L[3] > P[0] and L[0] <= P[3]
        ok = bull and body >= 0.35 * rng and L[3] > P[3] and L[3] > e20[-1] and (wick >= 0.25 * rng or engulf)
    else:
        wick = L[1] - max(L[0], L[3])
        bear = L[3] < L[0]; engulf = (P[3] > P[0]) and L[3] < P[0] and L[0] >= P[3]
        ok = bear and body >= 0.35 * rng and L[3] < P[3] and L[3] < e20[-1] and (wick >= 0.25 * rng or engulf)
    if not ok: return ("WAIT", score, ["no trigger candle"])
    if rng > 2.5 * a: return ("WAIT", score, ["spike candle"])
    score += 20; reasons.append("trigger")
    # level confluence + room to run
    win = c[-150:-3]
    if up:
        sup = zones(win, a, 'low'); res = zones(win, a, 'high')
        near = any(abs(min(L[2], P[2]) - z[0]) <= 0.6 * a for z in sup)
        blocked = any(0 < z[0] - price <= 0.8 * a for z in res)
    else:
        sup = zones(win, a, 'high'); res = zones(win, a, 'low')
        near = any(abs(max(L[1], P[1]) - z[0]) <= 0.6 * a for z in sup)
        blocked = any(0 < price - z[0] <= 0.8 * a for z in res)
    if blocked: return ("WAIT", score, ["blocked by opposite level"])
    if near: score += 15; reasons.append("at level")
    score += 5; reasons.append("room")
    r = rsi_last(closes)
    if (42 <= r <= 68) if up else (32 <= r <= 58): score += 10; reasons.append("rsi ok")
    if score < 85: return ("WAIT", score, reasons + ["score<85"])
    return (d, score, reasons)

# ---------- data + backtest ----------
def fetch(symbol, days):
    """returns (candles, open_times_ms) oldest -> newest"""
    out = []; ts = []; end = int(time.time() * 1000); need = days * 1440
    while len(out) < need:
        url = f"https://api.binance.com/api/v3/klines?symbol={symbol}&interval=1m&limit=1000&endTime={end}"
        data = json.loads(urllib.request.urlopen(url, timeout=20).read())
        if not data: break
        out = [(float(k[1]), float(k[2]), float(k[3]), float(k[4])) for k in data] + out
        ts = [k[0] for k in data] + ts
        end = data[0][0] - 1
    return out[-need:], ts[-need:]

def load_csv(path):
    """CSV with header time_ms,open,high,low,close (use this for FOREX 1m data exported from any broker/MT4/MT5)."""
    import csv
    out = []; ts = []
    with open(path, newline="") as f:
        for r in csv.DictReader(f):
            ts.append(int(float(r["time_ms"])))
            out.append((float(r["open"]), float(r["high"]), float(r["low"]), float(r["close"])))
    return out, ts

def run_trades(c, ts, payout, cooldown=3, start=200, stop=None):
    """list of (index, hour_utc, win:bool). Entry at close of signal candle, result = next candle close."""
    trades = []; i = start; stop = stop or len(c) - 1
    while i < stop:
        sig, score, _ = evaluate(c[max(0, i - 400):i + 1])
        if sig != "WAIT":
            nxt = c[i + 1][3]; ent = c[i][3]
            if nxt != ent:
                win = nxt > ent if sig == "UP" else nxt < ent
                hr = int((ts[i] // 3600000) % 24) if ts else -1
                trades.append((i, hr, win))
            i += cooldown
        else:
            i += 1
    return trades

def wilson_lower(wins, t, z=1.96):
    if not t: return 0.0
    wr = wins / t; den = 1 + z * z / t
    return (wr + z * z / (2 * t) - z * math.sqrt(wr * (1 - wr) / t + z * z / (4 * t * t))) / den

def report(name, trades, payout):
    t = len(trades); w = sum(1 for x in trades if x[2]); wr = w / t if t else 0.0
    lo = wilson_lower(w, t); be = 1 / (1 + payout); pnl = w * payout - (t - w)
    print(f"[{name}] trades={t} wins={w} winrate={wr*100:.1f}% (95% low {lo*100:.1f}%) breakeven={be*100:.1f}% net={pnl:+.1f} stakes")
    return lo > be

def backtest(c, ts, payout, by_hour=False):
    print(f"candles={len(c)}  filters={'ON' if USE_FILTERS else 'OFF'}")
    split = int(len(c) * 0.7)
    tr_train = run_trades(c, ts, payout, stop=split)
    tr_test = run_trades(c, ts, payout, start=split, stop=len(c) - 1)
    report("TRAIN 70%", tr_train, payout)
    ok = report("TEST  30% (out-of-sample, the one that matters)", tr_test, payout)
    if by_hour:
        print("hour(UTC)  trades  winrate   <- use only hours with MANY trades; few trades = luck")
        for h in range(24):
            hh = [x for x in tr_train + tr_test if x[1] == h]
            if hh: print(f"  {h:02d}      {len(hh):5d}   {100*sum(1 for x in hh if x[2])/len(hh):5.1f}%")
    print("VERDICT:", "possible edge on unseen data (still demo-test first)" if ok else
          "NO PROVEN EDGE on unseen data -- do not trade real money with this")

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--symbol", default="BTCUSDT"); ap.add_argument("--days", type=int, default=30)
    ap.add_argument("--payout", type=float, default=0.80)
    ap.add_argument("--csv", help="forex 1m CSV: time_ms,open,high,low,close (match the asset you trade on Quotex)")
    ap.add_argument("--no-filters", action="store_true", help="old engine without regime filters (A/B compare)")
    ap.add_argument("--by-hour", action="store_true"); ap.add_argument("--synthetic", action="store_true")
    a = ap.parse_args()
    USE_FILTERS = not a.no_filters
    if a.synthetic:
        import random; random.seed(7); p = 100.0; c = []; ts = []; t0 = 1700000000000
        for k in range(a.days * 1440):
            o = p; p *= 1 + random.gauss(0, 0.0007); hi = max(o, p) * (1 + abs(random.gauss(0, 0.0003)))
            lo = min(o, p) * (1 - abs(random.gauss(0, 0.0003))); c.append((o, hi, lo, p)); ts.append(t0 + k * 60000)
    elif a.csv:
        c, ts = load_csv(a.csv)
    else:
        c, ts = fetch(a.symbol, a.days)
    backtest(c, ts, a.payout, a.by_hour)
