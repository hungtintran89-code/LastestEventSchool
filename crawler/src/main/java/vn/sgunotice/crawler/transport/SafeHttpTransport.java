package vn.sgunotice.crawler.transport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import vn.sgunotice.crawler.spi.SourceAccessException;
import vn.sgunotice.crawler.spi.SourceAccessException.Code;

/**
 * Fixed-host, credential-free public reader. No script, cookies, proxies or automatic redirects.
 */
public final class SafeHttpTransport implements HttpTransport, AutoCloseable {
  public static final Set<String> HOSTS =
      Set.of(
          "www.facebook.com",
          "web.facebook.com",
          "facebook.com",
          "fit.sgu.edu.vn",
          "ctsv.sgu.edu.vn");
  public static final int MAX_BYTES = 5 * 1024 * 1024;
  private final HttpClient client;
  private final ExecutorService dns =
      Executors.newFixedThreadPool(
          2,
          r -> {
            Thread t = new Thread(r, "sgu-source-dns");
            t.setDaemon(true);
            return t;
          });
  private final int maxRequests;
  private final long deadlineNanos;
  private int requests;

  public SafeHttpTransport(int maxRequests) {
    this(maxRequests, Duration.ofMinutes(5));
  }

  public SafeHttpTransport(int maxRequests, Duration totalBudget) {
    if (maxRequests < 1 || maxRequests > 20)
      throw new IllegalArgumentException("Request budget must be 1..20");
    this.maxRequests = maxRequests;
    if (totalBudget == null
        || totalBudget.toMillis() < 1
        || totalBudget.compareTo(Duration.ofMinutes(15)) > 0)
      throw new IllegalArgumentException("Invalid time budget");
    deadlineNanos = System.nanoTime() + totalBudget.toNanos();
    client =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .proxy(
                new ProxySelector() {
                  public List<Proxy> select(URI uri) {
                    return List.of(Proxy.NO_PROXY);
                  }

                  public void connectFailed(URI uri, SocketAddress address, IOException error) {}
                })
            .build();
  }

  public static void validateUri(URI uri) throws SourceAccessException {
    String host = uri == null ? null : uri.getHost();
    if (uri == null
        || !"https".equalsIgnoreCase(uri.getScheme())
        || host == null
        || !HOSTS.contains(host.toLowerCase(Locale.ROOT))
        || uri.getRawUserInfo() != null
        || uri.getRawAuthority().contains("@")
        || (uri.getPort() != -1 && uri.getPort() != 443)
        || uri.getRawFragment() != null
        || uri.toString().length() > 2048) throw new SourceAccessException(Code.INVALID_RESPONSE);
    String path = uri.getPath().toLowerCase(Locale.ROOT);
    if (path.startsWith("/login") || path.startsWith("/checkpoint"))
      throw new SourceAccessException(Code.AUTH_REQUIRED);
  }

  public static boolean publicAddress(InetAddress address) {
    if (address.isAnyLocalAddress()
        || address.isLoopbackAddress()
        || address.isLinkLocalAddress()
        || address.isSiteLocalAddress()
        || address.isMulticastAddress()) return false;
    byte[] raw = address.getAddress();
    if (raw.length == 4) {
      int a = raw[0] & 255, b = raw[1] & 255, c = raw[2] & 255;
      return !(a == 0
          || a >= 224
          || a == 127
          || a == 10
          || (a == 100 && b >= 64 && b <= 127)
          || (a == 169 && b == 254)
          || (a == 172 && b >= 16 && b <= 31)
          || (a == 192 && (b == 168 || b == 0))
          || (a == 198 && (b == 18 || b == 19 || b == 51 && c == 100))
          || (a == 203 && b == 0 && c == 113));
    }
    return raw.length == 16
        && (raw[0] & 0xe0) == 0x20
        && !((raw[0] & 255) == 0x20
            && (raw[1] & 255) == 1
            && (raw[2] & 255) == 0x0d
            && (raw[3] & 255) == 0xb8);
  }

  private void validateDns(String host) throws SourceAccessException {
    Future<InetAddress[]> lookup = dns.submit(() -> InetAddress.getAllByName(host));
    try {
      InetAddress[] addresses =
          lookup.get(Math.min(TimeUnit.SECONDS.toNanos(8), remaining()), TimeUnit.NANOSECONDS);
      if (addresses.length == 0 || Arrays.stream(addresses).anyMatch(a -> !publicAddress(a)))
        throw new SourceAccessException(Code.INVALID_RESPONSE);
    } catch (TimeoutException e) {
      throw new SourceAccessException(Code.TIMEOUT);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SourceAccessException(Code.UNAVAILABLE);
    } catch (ExecutionException e) {
      throw new SourceAccessException(Code.UNAVAILABLE);
    } finally {
      lookup.cancel(true);
    }
  }

  public int requestCount() {
    return requests;
  }

  private long remaining() throws SourceAccessException {
    long left = deadlineNanos - System.nanoTime();
    if (left <= 0) throw new SourceAccessException(Code.BUDGET_EXHAUSTED);
    return left;
  }

  public Response request(String method, URI initial, Map<String, String> headers, byte[] body)
      throws SourceAccessException {
    if (!Set.of("GET", "POST").contains(method))
      throw new SourceAccessException(Code.INVALID_RESPONSE);
    URI uri = initial;
    for (int redirect = 0; redirect <= 2; redirect++) {
      remaining();
      validateUri(uri);
      if (requests >= maxRequests) throw new SourceAccessException(Code.BUDGET_EXHAUSTED);
      requests++;
      validateDns(uri.getHost());
      HttpRequest.Builder builder =
          HttpRequest.newBuilder(uri)
              .timeout(Duration.ofNanos(Math.min(TimeUnit.SECONDS.toNanos(20), remaining())))
              .header("User-Agent", "LatestEventSchool/0.1 public notification reader")
              .header("Accept-Encoding", "identity")
              .header("Accept", "text/html,application/json,application/x-javascript");
      for (var header : headers.entrySet()) {
        if (!Set.of("content-type", "origin", "referer", "x-fb-friendly-name")
            .contains(header.getKey().toLowerCase(Locale.ROOT)))
          throw new SourceAccessException(Code.INVALID_RESPONSE);
        builder.header(header.getKey(), header.getValue());
      }
      builder.method(
          method,
          body == null
              ? HttpRequest.BodyPublishers.noBody()
              : HttpRequest.BodyPublishers.ofByteArray(body));
      CompletableFuture<HttpResponse<byte[]>> future =
          client.sendAsync(
              builder.build(),
              info -> {
                String type =
                    info.headers()
                        .firstValue("Content-Type")
                        .orElse("")
                        .split(";")[0]
                        .trim()
                        .toLowerCase(Locale.ROOT);
                if (info.statusCode() == 200
                    && !Set.of(
                            "text/html",
                            "application/json",
                            "application/x-javascript",
                            "text/javascript")
                        .contains(type)) throw new RejectedBody();
                if (!info.headers()
                    .firstValue("Content-Encoding")
                    .orElse("identity")
                    .equalsIgnoreCase("identity")) throw new RejectedBody();
                return new LimitedSubscriber();
              });
      HttpResponse<byte[]> response;
      try {
        response =
            future.get(Math.min(TimeUnit.SECONDS.toNanos(22), remaining()), TimeUnit.NANOSECONDS);
      } catch (SourceAccessException e) {
        future.cancel(true);
        throw e;
      } catch (TimeoutException e) {
        future.cancel(true);
        throw new SourceAccessException(Code.TIMEOUT);
      } catch (InterruptedException e) {
        future.cancel(true);
        Thread.currentThread().interrupt();
        throw new SourceAccessException(Code.UNAVAILABLE);
      } catch (ExecutionException e) {
        Throwable cause = e.getCause();
        if (cause instanceof HttpTimeoutException) throw new SourceAccessException(Code.TIMEOUT);
        if (cause instanceof IOException) throw new SourceAccessException(Code.UNAVAILABLE);
        throw new SourceAccessException(Code.INVALID_RESPONSE);
      }
      int status = response.statusCode();
      if (status == 401) throw new SourceAccessException(Code.AUTH_REQUIRED);
      if (status == 403) throw new SourceAccessException(Code.BLOCKED);
      if (status == 429) throw new SourceAccessException(Code.RATE_LIMITED);
      if (status >= 300 && status < 400) {
        if (!method.equals("GET")) throw new SourceAccessException(Code.INVALID_RESPONSE);
        String next = response.headers().firstValue("Location").orElse(null);
        if (next == null) throw new SourceAccessException(Code.INVALID_RESPONSE);
        try {
          uri = uri.resolve(next);
        } catch (IllegalArgumentException e) {
          throw new SourceAccessException(Code.INVALID_RESPONSE);
        }
        continue;
      }
      if (status != 200) throw new SourceAccessException(Code.UNAVAILABLE);
      Response value =
          new Response(
              response.uri(),
              status,
              response.headers().firstValue("Content-Type").orElse(""),
              response.body());
      String lower = value.text().toLowerCase(Locale.ROOT);
      if (lower.contains("cf-chl-")
          || lower.contains("/cdn-cgi/challenge-platform")
          || lower.contains("please wait while your request is being verified")
          || lower.contains("<title>just a moment")) throw new SourceAccessException(Code.BLOCKED);
      return value;
    }
    throw new SourceAccessException(Code.INVALID_RESPONSE);
  }

  public void close() {
    client.shutdownNow();
    dns.shutdownNow();
  }

  private static final class RejectedBody extends RuntimeException {}

  static final class LimitedSubscriber implements HttpResponse.BodySubscriber<byte[]> {
    private final CompletableFuture<byte[]> result = new CompletableFuture<>();
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private Flow.Subscription subscription;

    public CompletionStage<byte[]> getBody() {
      return result;
    }

    public void onSubscribe(Flow.Subscription value) {
      subscription = value;
      value.request(1);
    }

    public void onNext(List<ByteBuffer> buffers) {
      for (ByteBuffer buffer : buffers) {
        if (output.size() + buffer.remaining() > MAX_BYTES) {
          subscription.cancel();
          result.completeExceptionally(new RejectedBody());
          return;
        }
        byte[] data = new byte[buffer.remaining()];
        buffer.get(data);
        output.writeBytes(data);
      }
      subscription.request(1);
    }

    public void onError(Throwable error) {
      result.completeExceptionally(error);
    }

    public void onComplete() {
      result.complete(output.toByteArray());
    }
  }
}
