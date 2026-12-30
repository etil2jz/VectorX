package xyz.blanchot.vectorx.kernel;

// The permutation table of an ImprovedNoise, with the hashes of neighboring corners side by side.
public final class PerlinHashes {

    private static final int SIZE = 256;

    private final byte[] perms;
    // the hashes at i and i + 1, 8 bits apart
    private final short[] pairs = new short[SIZE];
    // the gradients at i and i + 1, 16 bits apart
    private final int[] gradientPairs = new int[SIZE];

    public PerlinHashes(byte[] perms) {
        this.perms = perms;
        for (int i = 0; i < SIZE; i++) {
            int hash = perms[i] & 0xFF;
            int nextHash = perms[i + 1 & 0xFF] & 0xFF;
            pairs[i] = (short) (hash | nextHash << 8);
            gradientPairs[i] = hash & 0xF | (nextHash & 0xF) << 16;
        }
    }

    public byte[] perms() {
        return perms;
    }

    public short[] pairs() {
        return pairs;
    }

    public int[] gradientPairs() {
        return gradientPairs;
    }
}
