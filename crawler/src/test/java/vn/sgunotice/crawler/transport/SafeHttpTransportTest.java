package vn.sgunotice.crawler.transport;

import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import vn.sgunotice.crawler.spi.SourceAccessException;

class SafeHttpTransportTest {
  @Test
  void allowlistRejectsUnsafeSchemesCredentialsPortsFragmentsAndLogin() {
    for (String value :
        List.of(
            "http://www.facebook.com/",
            "https://127.0.0.1/",
            "https://evil.example/",
            "https://www.facebook.com.evil.example/",
            "https://user@www.facebook.com/",
            "https://www.facebook.com:8443/",
            "https://www.facebook.com/#x",
            "https://www.facebook.com/login/",
            "https://www.facebook.com/checkpoint/")) {
      assertThrows(
          SourceAccessException.class,
          () -> SafeHttpTransport.validateUri(URI.create(value)),
          value);
    }
    assertDoesNotThrow(() -> SafeHttpTransport.validateUri(URI.create("https://ctsv.sgu.edu.vn/")));
  }

  @Test
  void privateReservedAndDocumentationAddressesAreRejectedWithoutDnsQueries() throws Exception {
    for (String address :
        List.of(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "192.168.1.1",
            "169.254.169.254",
            "100.64.0.1",
            "198.18.1.1",
            "192.0.2.1",
            "198.51.100.1",
            "203.0.113.1",
            "::1",
            "fd00::1",
            "fe80::1",
            "2001:db8::1"))
      assertFalse(SafeHttpTransport.publicAddress(InetAddress.getByName(address)), address);
    assertTrue(SafeHttpTransport.publicAddress(InetAddress.getByName("8.8.8.8")));
    assertTrue(SafeHttpTransport.publicAddress(InetAddress.getByName("2606:4700:4700::1111")));
  }

  static class Subscription implements Flow.Subscription {
    boolean cancelled;

    public void request(long n) {}

    public void cancel() {
      cancelled = true;
    }
  }

  @Test
  void bodyBudgetCancelsBeforeAcceptingOversizedChunk() {
    var body = new SafeHttpTransport.LimitedSubscriber();
    var subscription = new Subscription();
    body.onSubscribe(subscription);
    body.onNext(
        List.of(
            ByteBuffer.wrap(new byte[SafeHttpTransport.MAX_BYTES]), ByteBuffer.wrap(new byte[1])));
    assertTrue(subscription.cancelled);
    assertThrows(CompletionException.class, () -> body.getBody().toCompletableFuture().join());
  }

  @Test
  void exactBudgetBodyIsReturnedAndNetworkErrorIsPreserved() {
    var body = new SafeHttpTransport.LimitedSubscriber();
    body.onSubscribe(new Subscription());
    body.onNext(List.of(ByteBuffer.wrap(new byte[SafeHttpTransport.MAX_BYTES])));
    body.onComplete();
    assertEquals(SafeHttpTransport.MAX_BYTES, body.getBody().toCompletableFuture().join().length);
    var broken = new SafeHttpTransport.LimitedSubscriber();
    broken.onSubscribe(new Subscription());
    broken.onError(new java.io.IOException("test disconnect"));
    assertThrows(CompletionException.class, () -> broken.getBody().toCompletableFuture().join());
  }

  @Test
  void invalidRouteFailsBeforeAnyRequestAndTransportCloses() {
    try (var http = new SafeHttpTransport(1)) {
      assertThrows(
          SourceAccessException.class,
          () -> http.request("GET", URI.create("https://localhost/"), Map.of(), null));
      assertEquals(0, http.requestCount());
    }
    assertThrows(IllegalArgumentException.class, () -> new SafeHttpTransport(0));
  }
}
