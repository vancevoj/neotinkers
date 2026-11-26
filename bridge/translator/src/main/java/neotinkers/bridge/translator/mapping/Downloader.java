package neotinkers.bridge.translator.mapping;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Fetches a URL into memory. Injectable so tests and the P2 loader can supply their own transport. */
@FunctionalInterface
public interface Downloader {
    byte[] fetch(URI uri) throws IOException;

    /** Plain HTTPS client with redirects and timeouts. */
    static Downloader http() {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        return uri -> {
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMinutes(2))
                    .header("User-Agent", "NeoTinkers-AddonBridge/0.1")
                    .GET()
                    .build();
            try {
                HttpResponse<byte[]> resp = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() != 200) {
                    throw new IOException("HTTP " + resp.statusCode() + " for " + uri);
                }
                return resp.body();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted while fetching " + uri, e);
            }
        };
    }

    /** A downloader that always fails, for offline use with a pre-seeded cache. */
    static Downloader offline() {
        return uri -> {
            throw new IOException("offline: refusing to download " + uri);
        };
    }
}
