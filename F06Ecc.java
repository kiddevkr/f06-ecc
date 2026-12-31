// F06 (FSK 200/1000) payload error correction. Copyright (c) 2026 KidDev, MIT License.
// https://github.com/kiddevkr/f06-ecc
//
// 4 interleaved RS(15,9) codewords over GF(16), field x^4 + x + 1, generator roots a^1 .. a^6.
// Nibbles are in exponent notation: 0 -> 0, v -> a^(v-1). No dependencies.
//
//     java F06Ecc.java   # self-test

public class F06Ecc {

	private static final int[] EXP = new int[15];
	private static final int[] LOG = new int[16];
	static {
		int value = 1;
		for (int i = 0; i < 15; i++) {
			EXP[i] = value;
			LOG[value] = i;
			value <<= 1;
			if (value > 15) value ^= 0b10011;
		}
	}
	private static final int[] GENERATOR = {1, 7, 9, 3, 12, 10, 12};    // (z + a^1)(z + a^2)...(z + a^6)
	private static final int[] INDEX_BITS = {0b10011, 0b10101, 0b11001, 0b10110, 0b11110, 0b11000, 0b10001, 0b10010, 0b10100};
	private static final String RAW = "AJS1BKT2CLU3DMV4ENW5FOX6GPY7HQZ8IR09";    // interleaving as given on priyom.org

	/**
	 * Repairs a whole block in place, if it can.
	 * @param frame the 288-bit block as 36 bytes: sync (4), index and its check (2), data (18), ECC (12)
	 * @return true if the payload is now a valid codeword and its CRC matches; if false, frame is unchanged
	 */
	public static boolean repairFrame(int[] frame) {
		int[] payload = new int[60];
		for (int i = 0; i < 60; i++) payload[i] = (i % 2 == 0 ? frame[6 + i / 2] >> 4 : frame[6 + i / 2]) & 15;
		int[] fixed = repair(payload);
		if (fixed == null || !crcOk(fixed)) return false;
		for (int i = 0; i < 30; i++) frame[6 + i] = fixed[2 * i] << 4 | fixed[2 * i + 1];
		return true;
	}

	/** 60 nibbles (36 data + 24 ECC, on-air order) -> corrected copy, or null. Always check the CRC afterwards. */
	public static int[] repair(int[] payload) {
		int[] out = new int[60];
		for (int piece = 0; piece < 4; piece++) {
			int[] word = new int[15];
			for (int i = 0; i < 15; i++) word[i] = toField(payload[piece + 4 * i]);
			word = fix(word);
			if (word == null) return null;
			for (int i = 0; i < 15; i++) out[piece + 4 * i] = fromField(word[i]);
		}
		return out;
	}

	/** 36 data nibbles -> 24 ECC nibbles. */
	public static int[] ecc(int[] data) {
		int[] out = new int[24];
		for (int piece = 0; piece < 4; piece++) {
			int[] rest = new int[15];
			for (int i = 0; i < 9; i++) rest[i] = toField(data[piece + 4 * i]);
			for (int i = 0; i < 9; i++) {
				int lead = rest[i];
				for (int k = 0; k < 7; k++) rest[i + k] ^= mul(GENERATOR[k], lead);
			}
			for (int i = 0; i < 6; i++) out[piece + 4 * i] = fromField(rest[9 + i]);
		}
		return out;
	}

	/** CRC-16 check of the deinterleaved data, as described on priyom.org. */
	public static boolean crcOk(int[] payload) {
		int[] plain = new int[36];
		for (int i = 0; i < 36; i++) {
			char c = RAW.charAt(i);
			plain[c >= 'A' ? c - 'A' : 26 + c - '0'] = payload[i];
		}
		int crc = 0xFFFF;
		for (int i = 0; i < 32; i += 2) {
			crc ^= plain[i] << 4 | plain[i + 1];
			for (int bit = 0; bit < 8; bit++) crc = (crc & 1) != 0 ? crc >> 1 ^ 0x8408 : crc >> 1;
		}
		return (crc ^ 0xFFFF) == (plain[32] << 12 | plain[33] << 8 | plain[34] << 4 | plain[35]);
	}

	/** The 5 check bits of a block index from 0 to 511. Index bits 512 and 1024 are unknown. */
	public static int indexCheck(int index) {
		if (index < 0 || index > 511) throw new IllegalArgumentException("not known above 511");
		int check = 0;
		for (int bit = 0; bit < 9; bit++) if ((index >> bit & 1) != 0) check ^= INDEX_BITS[bit];
		return check;
	}

	private static int toField(int nibble) { return nibble == 0 ? 0 : EXP[nibble - 1]; }

	private static int fromField(int value) { return value == 0 ? 0 : LOG[value] + 1; }

	private static int mul(int a, int b) { return a == 0 || b == 0 ? 0 : EXP[(LOG[a] + LOG[b]) % 15]; }

	private static int inverse(int a) { return EXP[(15 - LOG[a]) % 15]; }

	private static int[] syndromes(int[] word) {
		int[] out = new int[6];
		for (int i = 0; i < 6; i++)
			for (int value : word) out[i] = mul(out[i], EXP[i + 1]) ^ value;    // word[0] = highest power
		return out;
	}

	private static boolean allZero(int[] values) {
		for (int value : values) if (value != 0) return false;
		return true;
	}

	/** Corrects up to 3 wrong nibbles in one codeword of 15. Null if that is not possible. */
	private static int[] fix(int[] word) {
		int[] s = syndromes(word);
		if (allZero(s)) return word;
		for (int errors = 3; errors >= 1; errors--) {
			int[][] m = new int[errors][errors + 1];
			for (int j = 0; j < errors; j++) {
				for (int k = 1; k <= errors; k++) m[j][k - 1] = s[j + errors - k];
				m[j][errors] = s[errors + j];
			}
			int[] locator = solve(m);
			if (locator == null) continue;

			int[] position = new int[errors];
			int found = 0;
			for (int i = 0; i < 15; i++) {
				int x = inverse(EXP[14 - i]), sum = 1, power = 1;
				for (int c : locator) {
					power = mul(power, x);
					sum ^= mul(c, power);
				}
				if (sum == 0 && found < errors) position[found++] = i;
			}
			if (found != errors) return null;

			for (int k = 1; k <= errors; k++) {
				for (int j = 0; j < errors; j++) m[k - 1][j] = EXP[(14 - position[j]) * k % 15];
				m[k - 1][errors] = s[k - 1];
			}
			int[] value = solve(m);
			if (value == null) return null;
			int[] out = word.clone();
			for (int j = 0; j < errors; j++) out[position[j]] ^= value[j];
			return allZero(syndromes(out)) ? out : null;
		}
		return null;
	}

	/** Gaussian elimination over GF(16), last column = right side. Null if there is no single solution. */
	private static int[] solve(int[][] m) {
		int n = m.length;
		for (int col = 0; col < n; col++) {
			int pivot = col;
			while (pivot < n && m[pivot][col] == 0) pivot++;
			if (pivot == n) return null;
			int[] row = m[pivot];
			m[pivot] = m[col];
			m[col] = row;
			int scale = inverse(row[col]);
			for (int c = 0; c <= n; c++) row[c] = mul(row[c], scale);
			for (int r = 0; r < n; r++) {
				int factor = m[r][col];
				if (r != col) for (int c = 0; c <= n; c++) m[r][c] ^= mul(factor, row[c]);
			}
		}
		int[] out = new int[n];
		for (int r = 0; r < n; r++) out[r] = m[r][n];
		return out;
	}

	private static int[] nibbles(String hex) {
		int[] out = new int[hex.length()];
		for (int i = 0; i < out.length; i++) out[i] = Character.digit(hex.charAt(i), 16);
		return out;
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	public static void main(String[] args) {
		// Example block from https://priyom.org/number-stations/digital/f06/protocol
		int[] data = nibbles("1f2ab981ebe994c78a5900eb32bb5ded40dd");
		int[] ecc = nibbles("1d4f7fa2f0c603a56bbf64cd");
		check(java.util.Arrays.equals(ecc(data), ecc), "ECC");
		check(indexCheck(0x0033 >> 5) == (0x0033 & 31), "index check");

		int[] clean = new int[36];
		clean[5] = 0x33;
		for (int i = 0; i < 18; i++) clean[6 + i] = data[2 * i] << 4 | data[2 * i + 1];
		for (int i = 0; i < 12; i++) clean[24 + i] = ecc[2 * i] << 4 | ecc[2 * i + 1];
		java.util.Random random = new java.util.Random(1);
		for (int start = 6; start <= 30; start++) {    // 6 bytes in a row = 12 nibbles, anywhere in the payload
			int[] frame = clean.clone();
			for (int i = start; i < start + 6; i++) frame[i] ^= (1 + random.nextInt(15)) << 4 | 1 + random.nextInt(15);
			check(repairFrame(frame) && java.util.Arrays.equals(frame, clean), "burst at byte " + start);
		}
		int[] broken = clean.clone();
		for (int i = 6; i < 14; i++) broken[i] ^= 0x11;    // 16 nibbles in a row: too many
		int[] before = broken.clone();
		check(!repairFrame(broken) && java.util.Arrays.equals(broken, before), "too many errors");
		System.out.println("published example matches; 12 wrong nibbles in a row restored at every position");
	}
}
