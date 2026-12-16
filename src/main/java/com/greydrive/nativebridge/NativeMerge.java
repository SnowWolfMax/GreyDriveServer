package com.greydrive.nativebridge;

import java.nio.file.Path;

/**
 * Optional native chunk merger. Concatenates {@code dir/0.part ... dir/(count-1).part}
 * into {@code target} with one fixed 1 MB buffer and returns the SHA-256 of the result.
 * Returns {@code null} when native acceleration is unavailable or the merge fails.
 */
public final class NativeMerge {

    private NativeMerge() {
    }

    public static String merge(Path dir, int count, Path target) {
        if (!NativeLibrary.isAvailable()) {
            return null;
        }
        try {
            return mergeChunks(dir.toString(), count, target.toString());
        } catch (Throwable error) {
            NativeLibrary.disable(error);
            return null;
        }
    }

    private static native String mergeChunks(String dir, int count, String target);
}
