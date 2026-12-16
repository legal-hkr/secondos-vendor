/*
 * Reads SecondOS's release keys from a PKCS#12 keystore for AOSP's signing tools (sign.sh).
 *
 *   java ExportKeys.java KEYSTORE CERTS                writes each key's certificate SHA-256 to CERTS
 *   java ExportKeys.java KEYSTORE CERTS DIR ALIAS...   also writes DIR/ALIAS.pk8 and DIR/ALIAS.x509.pem
 *
 * AOSP's tools take a key as an unencrypted PKCS#8 file next to its PEM certificate. sign.sh
 * gives a directory in memory (tmpfs) and removes it after signing, so the keys are never
 * written to disk unencrypted. The password is read from the terminal without echo; Java gives
 * no terminal while the output is redirected, so nothing is written to standard output (with no
 * terminal at all the password is read from standard input, after a prompt). CERTS gets one
 * "ALIAS SHA256" line per key, the format of signing/release-certs.txt.
 */

import java.io.BufferedReader;
import java.io.Console;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

public class ExportKeys {
    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length == 3) {
            System.err.println("usage: java ExportKeys.java KEYSTORE CERTS [DIR ALIAS...]");
            System.exit(2);
        }
        File keystore = new File(args[0]);
        char[] password = readPassword("Password of " + keystore.getName() + ": ");
        try {
            KeyStore store;
            try {
                store = KeyStore.getInstance(keystore, password);
            } catch (IOException e) {
                if (e.getCause() instanceof UnrecoverableKeyException) {
                    System.err.println("error: wrong password for " + keystore);
                    System.exit(1);
                }
                throw e;
            }
            List<String> aliases = args.length > 3
                    ? Arrays.asList(args).subList(3, args.length)
                    : sorted(Collections.list(store.aliases()));
            Path dir = args.length > 3 ? Path.of(args[2]) : null;
            StringBuilder certs = new StringBuilder();
            for (String alias : aliases) {
                Certificate certificate = store.getCertificate(alias);
                if (certificate == null) {
                    throw new IllegalArgumentException("no key " + alias + " in " + keystore);
                }
                if (dir != null) {
                    Key key = store.getKey(alias, password);
                    if (!(key instanceof PrivateKey)) {
                        throw new IllegalArgumentException(alias + " in " + keystore + " is not a private key");
                    }
                    Files.write(dir.resolve(alias + ".pk8"), key.getEncoded());
                    Files.writeString(dir.resolve(alias + ".x509.pem"), pem(certificate.getEncoded()));
                }
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
                certs.append(alias).append(' ').append(HexFormat.of().formatHex(digest)).append('\n');
            }
            Files.writeString(Path.of(args[1]), certs);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private static char[] readPassword(String prompt) throws Exception {
        Console console = System.console();
        if (console != null) {
            char[] password = console.readPassword(prompt);
            if (password == null) {
                throw new IllegalStateException("no password");
            }
            return password;
        }
        System.err.print(prompt);
        System.err.flush();
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line = in.readLine();
        if (line == null) {
            throw new IllegalStateException("no password");
        }
        return line.toCharArray();
    }

    private static List<String> sorted(List<String> aliases) {
        List<String> list = new ArrayList<>(aliases);
        Collections.sort(list);
        return list;
    }

    private static String pem(byte[] der) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        return "-----BEGIN CERTIFICATE-----\n" + body + "\n-----END CERTIFICATE-----\n";
    }
}
