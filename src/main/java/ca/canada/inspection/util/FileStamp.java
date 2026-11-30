package ca.canada.inspection.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

/**
 * A file as a run's manifest names it: where it is, how large, when it was last changed, and, when it was read
 * for that, the SHA-256 of what it holds.
 *
 * @param path     the file
 * @param size     its size in bytes, or {@code null} for a file that is gone
 * @param modified when it was last changed, UTC to the second ({@code 2026-11-30T19:15:02Z}), or {@code null}
 * @param sha256   the SHA-256 of its bytes, in hexadecimal, or {@code null} when it was not read
 */
public record FileStamp(Path path, Long size, String modified, String sha256) {

    /** {@code file} by its size and time of last change, which cost nothing to read; without them if it is gone. */
    public static FileStamp of(Path file) {
        try {
            return new FileStamp(file, Files.size(file), Files.getLastModifiedTime(file).toInstant()
                    .truncatedTo(ChronoUnit.SECONDS).toString(), null);
        } catch (IOException e) {
            return new FileStamp(file, null, null, null);
        }
    }

    /** As {@link #of}, with the SHA-256 of what the file holds; without it if the file cannot be read. */
    public static FileStamp withChecksum(Path file) {
        FileStamp stamp = of(file);
        try {
            return new FileStamp(file, stamp.size(), stamp.modified(), sha256(file));
        } catch (IOException e) {
            return stamp;
        }
    }

    /** The SHA-256 of {@code file}, in hexadecimal. */
    public static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[1 << 16];
            for (int read; (read = in.read(buffer)) != -1; ) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
