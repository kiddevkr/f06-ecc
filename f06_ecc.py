"""F06 (FSK 200/1000) payload error correction: 4 interleaved RS(15,9) codewords over GF(16).

Field: x^4 + x + 1. Generator roots: a^1 .. a^6. First data nibble = highest power.
Nibbles are in exponent notation: 0 -> 0, v -> a^(v-1).
Data and ECC are given as hex, in on-air (interleaved) order. No dependencies.

    python f06_ecc.py        # self-test
"""
import random

EXP = [1]
for _ in range(14):
    v = EXP[-1] << 1
    EXP.append(v ^ 0b10011 if v & 16 else v)
LOG = {v: i for i, v in enumerate(EXP)}
GEN = [1, 7, 9, 3, 12, 10, 12]                  # (z + a^1)(z + a^2)...(z + a^6)
RAW = "AJS1BKT2CLU3DMV4ENW5FOX6GPY7HQZ8IR09"    # interleaving as given on priyom.org
ORDER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"


def to_field(v):
    return EXP[v - 1] if v else 0


def from_field(f):
    return LOG[f] + 1 if f else 0


def mul(a, b):
    return EXP[(LOG[a] + LOG[b]) % 15] if a and b else 0


def inv(a):
    return EXP[-LOG[a] % 15]


def parity(data9):
    r = data9 + [0] * 6
    for i in range(9):
        c = r[i]
        for k, g in enumerate(GEN):
            r[i + k] ^= mul(g, c)
    return r[9:]


def ecc(data):
    """36 hex digits -> 24 hex digits."""
    n = [to_field(int(c, 16)) for c in data]
    out = [0] * 24
    for p in range(4):
        out[p::4] = [from_field(f) for f in parity(n[p::4])]
    return "".join("%x" % v for v in out)


def syndromes(cw):
    out = []
    for i in range(1, 7):
        s = 0
        for c in cw:                            # Horner, cw[0] = highest power
            s = mul(s, EXP[i]) ^ c
        out.append(s)
    return out


def solve(rows, rhs):
    n, m = len(rhs), [r + [b] for r, b in zip(rows, rhs)]
    for c in range(n):
        piv = next((r for r in range(c, n) if m[r][c]), None)
        if piv is None:
            return None
        m[c], m[piv] = m[piv], m[c]
        q = inv(m[c][c])
        m[c] = [mul(v, q) for v in m[c]]
        for r in range(n):
            if r != c:
                f = m[r][c]
                m[r] = [x ^ mul(f, y) for x, y in zip(m[r], m[c])]
    return [row[n] for row in m]


def fix(cw):
    """Correct up to 3 wrong nibbles in one 15-nibble codeword. None if not correctable."""
    s = syndromes(cw)
    if not any(s):
        return cw
    for t in (3, 2, 1):
        lam = solve([[s[j + t - k] for k in range(1, t + 1)] for j in range(t)], s[t:2 * t])
        if lam is None:
            continue
        pos = []
        for i in range(15):
            x, acc, pw = inv(EXP[14 - i]), 1, 1
            for c in lam:
                pw = mul(pw, x)
                acc ^= mul(c, pw)
            if acc == 0:
                pos.append(i)
        if len(pos) != t:
            return None
        val = solve([[EXP[(14 - i) * k % 15] for i in pos] for k in range(1, t + 1)], s[:t])
        if val is None:
            return None
        out = cw[:]
        for i, e in zip(pos, val):
            out[i] ^= e
        return out if not any(syndromes(out)) else None
    return None


def repair(payload):
    """60 hex digits (data + ECC, on-air) -> corrected 60 digits, or None. Always check the CRC afterwards."""
    n = [to_field(int(c, 16)) for c in payload]
    d, e = n[:36], n[36:]
    for p in range(4):
        cw = fix(d[p::4] + e[p::4])
        if cw is None:
            return None
        d[p::4], e[p::4] = cw[:9], cw[9:]
    return "".join("%x" % from_field(f) for f in d + e)


def crc_ok(payload):
    """CRC-16 check of the deinterleaved data, as described on priyom.org."""
    by = bytes.fromhex("".join(payload[RAW.index(c)] for c in ORDER))
    c = 0xFFFF
    for b in by[:16]:
        c ^= b
        for _ in range(8):
            c = (c >> 1) ^ 0x8408 if c & 1 else c >> 1
    return c ^ 0xFFFF == int.from_bytes(by[16:], "big")


# F06 block index: XOR of these 5-bit values for every set index bit. Bits 256, 512 and 1024 are unknown.
INDEX_BITS = {1: 0b10011, 2: 0b10101, 4: 0b11001, 8: 0b10110, 16: 0b11110, 32: 0b11000, 64: 0b10001, 128: 0b10010,
              256: 0b10100}


def index_check(index):
    if index > 511:
        raise ValueError("not known above 511")
    v = 0
    for bit, col in INDEX_BITS.items():
        if index & bit:
            v ^= col
    return v


if __name__ == "__main__":
    # Example block from https://priyom.org/number-stations/digital/f06/protocol
    data, check = "1f2ab981ebe994c78a5900eb32bb5ded40dd", "1d4f7fa2f0c603a56bbf64cd"
    field = 0x0033                              # 11-bit index and 5-bit check, as received
    assert ecc(data) == check and crc_ok(data + check) and index_check(field >> 5) == field & 31
    print("published example: ECC", ecc(data), "matches; CRC and index check match")
    rnd = random.Random(1)
    for errors in range(5):
        good = 0
        for _ in range(500):
            d = "".join(rnd.choice("0123456789abcdef") for _ in range(36))
            sent = d + ecc(d)
            bad = [int(c, 16) for c in sent]
            for p in range(4):
                for j in rnd.sample(range(15), errors):
                    bad[p + 4 * j] ^= rnd.randrange(1, 16)
            good += repair("".join("%x" % v for v in bad)) == sent
        print(errors, "wrong nibbles in every piece:", good, "/ 500 restored")
