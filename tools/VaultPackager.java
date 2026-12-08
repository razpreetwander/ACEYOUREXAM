import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure JDK build-time packager and verifier for AceYourExam v1 Encrypted Local Vault.
 * Converts plaintext JSON trees in `content_raw/` into GZIP + AES-256-GCM `.bin` files
 * inside `app/src/main/assets/vault/`.
 *
 * Usage:
 *   javac tools/VaultPackager.java
 *   java -cp tools VaultPackager pack content_raw app/src/main/assets/vault
 *   java -cp tools VaultPackager verify app/src/main/assets/vault
 */
public final class VaultPackager {
    private static final byte[] MAGIC = new byte[]{0x41, 0x59, 0x45, 0x56}; // "AYEV"
    private static final byte FORMAT_VERSION = 0x01;
    private static final int GCM_IV_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    // Must remain bit-identical with LocalVaultCrypto.kt
    private static final byte[] SEED_A = new byte[]{0x3F, 0x71, 0x19, 0x5A, 0x4C, 0x62, 0x2E, 0x0D};
    private static final byte[] SEED_B = new byte[]{0x6C, 0x1E, 0x77, 0x33, 0x2B, 0x49, 0x55, 0x60};
    private static final byte[] SEED_C = new byte[]{0x52, 0x48, 0x3A, 0x6F, 0x17, 0x7E, 0x24, 0x11};
    private static final byte[] PEPPER = "com.xsuperme.aceyourexaam#v1_vault".getBytes(StandardCharsets.UTF_8);

    private VaultPackager() {}

    public static SecretKeySpec deriveKey() throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] mixed = new byte[24];
        for (int i = 0; i < 8; i++) {
            mixed[i] = (byte) ((SEED_A[i] & 0xFF) ^ (0x2A + i));
            mixed[8 + i] = (byte) ((SEED_B[i] & 0xFF) ^ (0x4D - i));
            mixed[16 + i] = (byte) ((SEED_C[i] & 0xFF) ^ (SEED_A[7 - i] & 0xFF));
        }
        md.update(mixed);
        md.update(PEPPER);
        return new SecretKeySpec(md.digest(), "AES");
    }

    public static byte[] encryptBytes(byte[] plainUtf8, SecretKeySpec key, SecureRandom rng) throws Exception {
        ByteArrayOutputStream gzipOut = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(gzipOut)) {
            gzip.write(plainUtf8);
        }
        byte[] gzipped = gzipOut.toByteArray();

        byte[] iv = new byte[GCM_IV_LEN];
        rng.nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] encrypted = cipher.doFinal(gzipped);

        ByteArrayOutputStream out = new ByteArrayOutputStream(6 + iv.length + encrypted.length);
        out.write(MAGIC);
        out.write(FORMAT_VERSION);
        out.write(iv.length);
        out.write(iv);
        out.write(encrypted);
        return out.toByteArray();
    }

    public static String decryptBytes(byte[] blob, SecretKeySpec key) throws Exception {
        if (blob.length <= 6 + GCM_IV_LEN + 16) {
            throw new IllegalArgumentException("Payload too short: " + blob.length);
        }
        for (int i = 0; i < 4; i++) {
            if (blob[i] != MAGIC[i]) {
                throw new IllegalArgumentException("Invalid magic header");
            }
        }
        if (blob[4] != FORMAT_VERSION) {
            throw new IllegalArgumentException("Invalid version: " + blob[4]);
        }
        int ivLen = blob[5] & 0xFF;
        if (ivLen != GCM_IV_LEN) {
            throw new IllegalArgumentException("Invalid IV length: " + ivLen);
        }
        byte[] iv = new byte[ivLen];
        System.arraycopy(blob, 6, iv, 0, ivLen);
        int cipherOffset = 6 + ivLen;

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] gzipped = cipher.doFinal(blob, cipherOffset, blob.length - cipherOffset);

        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(gzipped))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = gzip.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        f.delete();
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: VaultPackager pack <inputDir> <outputDir> | verify <vaultDir>");
            System.exit(1);
        }
        String cmd = args[0];
        SecretKeySpec key = deriveKey();

        if ("pack".equals(cmd)) {
            if (args.length < 3) {
                System.err.println("Missing outputDir");
                System.exit(1);
            }
            Path srcRoot = new File(args[1]).toPath().toAbsolutePath().normalize();
            Path dstRoot = new File(args[2]).toPath().toAbsolutePath().normalize();
            if (!Files.exists(srcRoot)) {
                System.out.println("Input directory does not exist, skipping: " + srcRoot);
                return;
            }
            if (Files.exists(dstRoot)) {
                deleteRecursive(dstRoot.toFile());
            }
            Files.createDirectories(dstRoot);

            SecureRandom rng = new SecureRandom();
            List<Path> jsonFiles = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(srcRoot)) {
                walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json"))
                    .forEach(jsonFiles::add);
            }

            long rawTotal = 0;
            long encTotal = 0;
            for (Path src : jsonFiles) {
                String rel = srcRoot.relativize(src).toString().replace('\\', '/');
                String outRel = rel.substring(0, rel.length() - 5) + ".bin";
                Path outPath = dstRoot.resolve(outRel);
                Files.createDirectories(outPath.getParent());

                byte[] raw = Files.readAllBytes(src);
                byte[] enc = encryptBytes(raw, key, rng);
                Files.write(outPath, enc);

                // Immediate round-trip sanity check
                String roundTrip = decryptBytes(enc, key);
                if (roundTrip.isEmpty()) {
                    throw new IOException("Empty decrypted content for " + rel);
                }
                rawTotal += raw.length;
                encTotal += enc.length;
            }
            System.out.println("Packed " + jsonFiles.size() + " JSON files -> .bin vault ("
                + rawTotal + " bytes raw -> " + encTotal + " bytes encrypted)");
        } else if ("verify".equals(cmd)) {
            Path vaultRoot = new File(args[1]).toPath().toAbsolutePath().normalize();
            List<Path> binFiles = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(vaultRoot)) {
                walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".bin"))
                    .forEach(binFiles::add);
            }
            if (binFiles.isEmpty()) {
                throw new IOException("No .bin files found under " + vaultRoot);
            }
            for (Path bin : binFiles) {
                byte[] enc = Files.readAllBytes(bin);
                String plain = decryptBytes(enc, key).trim();
                if (!(plain.startsWith("{") || plain.startsWith("["))) {
                    throw new IOException("Decrypted asset is not JSON object/array: " + bin);
                }
                // Verify ciphertext contains no obvious JSON keys in plaintext
                String asAscii = new String(enc, StandardCharsets.ISO_8859_1);
                if (asAscii.contains("\"questionText\"") || asAscii.contains("\"correctAnswerIndex\"")
                    || asAscii.contains("\"sections\"")) {
                    throw new IOException("Ciphertext appears unencrypted for " + bin);
                }
            }
            System.out.println("Verified " + binFiles.size() + " encrypted .bin vault files cleanly.");
        } else {
            System.err.println("Unknown command: " + cmd);
            System.exit(1);
        }
    }
}
