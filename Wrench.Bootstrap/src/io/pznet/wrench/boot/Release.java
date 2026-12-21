package io.pznet.wrench.boot;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** A single signed envelope avoids mixing metadata and signatures across two releases. */
record Release(String version, int size, String digest, byte[] envelope) {
    static final String BASE = "https://github.com/ProjectZomboid-Wrench/Wrench/releases/";
    static final int LIMIT = 64 * 1024 * 1024;

    static String version(String value) {
        if (!value.matches("(0|[1-9][0-9]{0,8})([.](0|[1-9][0-9]{0,8})){2}"))
            throw new IllegalArgumentException("Invalid stable version");
        return value;
    }

    boolean newerThan(String installed) {
        return Arrays.compare(parts(version), parts(version(installed))) > 0;
    }

    boolean updates(String installed) {
        return newerThan(installed) && version.substring(0, version.lastIndexOf('.') + 1)
                .equals(installed.substring(0, installed.lastIndexOf('.') + 1));
    }

    private static int[] parts(String value) {
        return Arrays.stream(value.split("[.]")).mapToInt(Integer::parseInt).toArray();
    }

    static Release verify(byte[] bytes, PublicKey key) throws Exception {
        if (bytes.length > 1024) throw new IOException("Oversized release manifest");
        var lines = new String(bytes, StandardCharsets.US_ASCII).split("\n", -1);
        if (lines.length != 6 || !lines[0].equals("wrench-v1") || !lines[5].isEmpty())
            throw new IOException("Unsupported release format or bootstrap version");
        var verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(key);
        verifier.update(bytes, 0, bytes.length - lines[4].length() - 1);
        if (!verifier.verify(Base64.getDecoder().decode(lines[4])))
            throw new SignatureException("Invalid Wrench release signature");
        int size = Integer.parseInt(lines[2]);
        if (size < 1 || size > LIMIT || !lines[3].matches("[a-f0-9]{64}"))
            throw new IOException("Invalid archive metadata");
        return new Release(version(lines[1]), size, lines[3], bytes);
    }

    static PublicKey key() throws Exception {
        try (var stream = Release.class.getResourceAsStream("/release.der")) {
            if (stream == null) throw new IOException("Missing pinned release key");
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(stream.readAllBytes()));
        }
    }

    String filename() { return "Wrench-" + version + ".zip"; }

    byte[] download() throws Exception {
        return fetch("download/v" + version + "/" + filename(), size, 120);
    }

    static Release latest() throws Exception {
        return verify(fetch("latest/download/wrench.release", 1024, 10), key());
    }

    private static byte[] fetch(String path, int limit, int seconds) throws Exception {
        var timeout = Duration.ofSeconds(seconds);
        var request = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(timeout).build();
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = response.body()) {
                if (response.statusCode() != 200) throw new IOException("GitHub HTTP " + response.statusCode());
                // An input stream response can stall after the headers arrive.
                var reader = new java.util.concurrent.FutureTask<>(() -> stream.readNBytes(limit + 1));
                Thread.startVirtualThread(reader);
                var bytes = reader.get(seconds, TimeUnit.SECONDS);
                if (bytes.length > limit) throw new IOException("Oversized release asset");
                return bytes;
            }
        }
    }
}
