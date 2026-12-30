package vn.sgunotice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import vn.sgunotice.config.MailProperties;
import vn.sgunotice.service.SmtpMailClient;

class SmtpMailClientTest {
  private static final String FAKE_SMTP_PASS = "SuperSecretSmtpAppPass_9999";

  @Test
  void sendsUtf8EmailOverMockSmtpAndRedactsPassword() throws Exception {
    AtomicReference<String> capturedAuth = new AtomicReference<>();
    AtomicReference<String> capturedBody = new AtomicReference<>();
    AtomicInteger mode = new AtomicInteger(250);

    try (ServerSocket server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))) {
      ExecutorService pool = Executors.newFixedThreadPool(2);
      pool.submit(() -> {
        while (!server.isClosed()) {
          try (Socket sock = server.accept()) {
            BufferedReader in =
                new BufferedReader(
                    new InputStreamReader(sock.getInputStream(), StandardCharsets.US_ASCII));
            BufferedWriter out =
                new BufferedWriter(
                    new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.US_ASCII));
            out.write("220 mock-smtp ready\r\n");
            out.flush();
            String line;
            while ((line = in.readLine()) != null) {
              if (line.startsWith("EHLO")) {
                out.write("250-mock-smtp\r\n250 AUTH PLAIN\r\n");
                out.flush();
              } else if (line.startsWith("AUTH PLAIN ")) {
                capturedAuth.set(line);
                out.write("235 OK\r\n");
                out.flush();
              } else if (line.startsWith("MAIL FROM:")) {
                out.write("250 OK\r\n");
                out.flush();
              } else if (line.startsWith("RCPT TO:")) {
                int m = mode.get();
                if (m == 450) {
                  out.write("450 Try again later\r\n");
                } else if (m == 550) {
                  out.write("550 Mailbox unavailable\r\n");
                } else {
                  out.write("250 OK\r\n");
                }
                out.flush();
              } else if (line.equals("DATA")) {
                out.write("354 End data with <CR><LF>.<CR><LF>\r\n");
                out.flush();
                StringBuilder sb = new StringBuilder();
                String dataLine;
                while ((dataLine = in.readLine()) != null && !dataLine.equals(".")) {
                  sb.append(dataLine).append("\n");
                }
                capturedBody.set(sb.toString());
                out.write("250 Queued\r\n");
                out.flush();
              } else if (line.equals("QUIT")) {
                out.write("221 Bye\r\n");
                out.flush();
                break;
              }
            }
          } catch (Exception ignored) {
          }
        }
      });

      try {
        MailProperties props =
            new MailProperties(
                true,
                "127.0.0.1",
                server.getLocalPort(),
                "sender@sgu.example",
                FAKE_SMTP_PASS,
                "sender@sgu.example",
                "Bảng tin sự kiện",
                false,
                false,
                "http://127.0.0.1:5173",
                Duration.ofSeconds(2),
                Duration.ofSeconds(2));
        assertThat(props.toString()).doesNotContain(FAKE_SMTP_PASS);

        SmtpMailClient client = new SmtpMailClient(props);
        var sent =
            client.sendPlainText(
                "student@sgu.example",
                "[+ĐRL] Hội thảo sinh viên CNTT",
                "Thông báo có cộng điểm rèn luyện.");
        assertThat(sent.outcome()).isEqualTo(SmtpMailClient.Outcome.SENT);
        assertThat(sent.messageId()).isNotBlank();
        assertThat(capturedAuth.get()).startsWith("AUTH PLAIN ");
        assertThat(capturedBody.get()).contains("Content-Type: text/plain; charset=UTF-8");
        // Verify base64 body decodes cleanly back to Vietnamese UTF-8 text.
        String[] parts = capturedBody.get().split("\n\n", 2);
        String decoded =
            new String(Base64.getMimeDecoder().decode(parts[1].trim()), StandardCharsets.UTF_8);
        assertThat(decoded).contains("Thông báo có cộng điểm rèn luyện.");

        mode.set(450);
        var tempErr = client.sendPlainText("student@sgu.example", "Test", "Body");
        assertThat(tempErr.outcome()).isEqualTo(SmtpMailClient.Outcome.RETRYABLE);
        assertThat(tempErr.errorCode()).isEqualTo("MAIL_TEMP_450");

        mode.set(550);
        var permErr = client.sendPlainText("student@sgu.example", "Test", "Body");
        assertThat(permErr.outcome()).isEqualTo(SmtpMailClient.Outcome.PERMANENT);
        assertThat(permErr.errorCode()).isEqualTo("MAIL_PERM_550");
        assertThat(permErr.toString()).doesNotContain(FAKE_SMTP_PASS);
      } finally {
        pool.shutdownNow();
      }
    }
  }

  @Test
  void rejectsInvalidOrHeaderInjectionEmailAddresses() {
    MailProperties props =
        new MailProperties(
            true,
            "127.0.0.1",
            2525,
            null,
            null,
            "sender@sgu.example",
            "Bảng tin sự kiện",
            false,
            false,
            "http://127.0.0.1:5173",
            Duration.ofSeconds(1),
            Duration.ofSeconds(1));
    SmtpMailClient client = new SmtpMailClient(props);
    var injected =
        client.sendPlainText("victim@sgu.example\r\nBcc: evil@attacker.example", "Hi", "Body");
    assertThat(injected.outcome()).isEqualTo(SmtpMailClient.Outcome.PERMANENT);
    assertThat(injected.errorCode()).isEqualTo("MAIL_INVALID_ADDRESS");
  }
}
