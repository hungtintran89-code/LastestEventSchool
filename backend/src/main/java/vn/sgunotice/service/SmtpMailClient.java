package vn.sgunotice.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.UUID;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import vn.sgunotice.config.MailProperties;

/**
 * Pure-Java RFC 5321/3207 SMTP client (zero external dependencies) supporting STARTTLS (port 587),
 * implicit SSL/TLS (port 465), AUTH PLAIN/LOGIN, and plain UTF-8 Base64 emails.
 *
 * <p>Prevents CRLF header injection and never includes SMTP credentials in return values or logs.
 */
@Component
@Profile("!foundation")
public class SmtpMailClient {
  public enum Outcome {
    SENT,
    RETRYABLE,
    UNCERTAIN,
    PERMANENT
  }

  public record SendResult(Outcome outcome, String messageId, String errorCode) {
    public static SendResult sent(String messageId) {
      return new SendResult(Outcome.SENT, messageId, null);
    }

    public static SendResult retryable(String errorCode) {
      return new SendResult(Outcome.RETRYABLE, null, errorCode);
    }

    public static SendResult uncertain(String errorCode) {
      return new SendResult(Outcome.UNCERTAIN, null, errorCode);
    }

    public static SendResult permanent(String errorCode) {
      return new SendResult(Outcome.PERMANENT, null, errorCode);
    }
  }

  private final MailProperties fallbackProps;
  private final RuntimeSettingsService settings;

  public SmtpMailClient(MailProperties props) {
    this(props, null);
  }

  @org.springframework.beans.factory.annotation.Autowired
  public SmtpMailClient(MailProperties props, RuntimeSettingsService settings) {
    this.fallbackProps = props;
    this.settings = settings;
  }

  private MailProperties activeProps() {
    return settings != null ? settings.mail() : fallbackProps;
  }

  public SendResult sendPlainText(String toAddress, String subject, String body) {
    MailProperties props = activeProps();
    if (!props.isConfigured()) {
      return SendResult.permanent("MAIL_NOT_CONFIGURED");
    }
    String cleanTo = sanitizeAddress(toAddress);
    String cleanFrom = sanitizeAddress(props.fromAddress());
    if (cleanTo == null || cleanFrom == null) {
      return SendResult.permanent("MAIL_INVALID_ADDRESS");
    }
    String cleanSubject = stripCrLf(subject == null ? "Thông báo từ Bảng tin sự kiện" : subject);
    String cleanFromName = stripCrLf(props.fromName());
    String messageId = "<" + UUID.randomUUID() + "@sgunotice.local>";

    Socket rawSocket = null;
    try {
      rawSocket = openSocket(props);
      BufferedReader in =
          new BufferedReader(
              new InputStreamReader(rawSocket.getInputStream(), StandardCharsets.US_ASCII));
      BufferedWriter out =
          new BufferedWriter(
              new OutputStreamWriter(rawSocket.getOutputStream(), StandardCharsets.US_ASCII));

      SmtpReply greeting = readReply(in);
      if (greeting.code() != 220) {
        return classifyCode(greeting.code(), "MAIL_GREETING_FAILED");
      }

      sendLine(out, "EHLO sgunotice.local");
      SmtpReply ehlo = readReply(in);
      if (ehlo.code() != 250) {
        return classifyCode(ehlo.code(), "MAIL_EHLO_FAILED");
      }

      if (!props.ssl() && props.startTls()) {
        sendLine(out, "STARTTLS");
        SmtpReply tlsReply = readReply(in);
        if (tlsReply.code() != 220) {
          return classifyCode(tlsReply.code(), "MAIL_STARTTLS_FAILED");
        }
        rawSocket = upgradeToTls(rawSocket, props);
        in =
            new BufferedReader(
                new InputStreamReader(rawSocket.getInputStream(), StandardCharsets.US_ASCII));
        out =
            new BufferedWriter(
                new OutputStreamWriter(rawSocket.getOutputStream(), StandardCharsets.US_ASCII));
        sendLine(out, "EHLO sgunotice.local");
        ehlo = readReply(in);
        if (ehlo.code() != 250) {
          return classifyCode(ehlo.code(), "MAIL_TLS_EHLO_FAILED");
        }
      }

      if (props.username() != null && props.password() != null) {
        String plain = "\0" + props.username() + "\0" + props.password();
        String b64 = Base64.getEncoder().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
        sendLine(out, "AUTH PLAIN " + b64);
        SmtpReply authReply = readReply(in);
        if (authReply.code() != 235) {
          return classifyCode(authReply.code(), "MAIL_AUTH_FAILED");
        }
      }

      sendLine(out, "MAIL FROM:<" + cleanFrom + ">");
      SmtpReply mailFrom = readReply(in);
      if (mailFrom.code() != 250) {
        return classifyCode(mailFrom.code(), "MAIL_FROM_REJECTED");
      }

      sendLine(out, "RCPT TO:<" + cleanTo + ">");
      SmtpReply rcptTo = readReply(in);
      if (rcptTo.code() != 250 && rcptTo.code() != 251) {
        return classifyCode(rcptTo.code(), "MAIL_RCPT_REJECTED");
      }

      sendLine(out, "DATA");
      SmtpReply dataStart = readReply(in);
      if (dataStart.code() != 354) {
        return classifyCode(dataStart.code(), "MAIL_DATA_REJECTED");
      }

      String mime =
          buildMimePayload(cleanFromName, cleanFrom, cleanTo, cleanSubject, messageId, body);
      out.write(mime);
      out.write("\r\n.\r\n");
      out.flush();

      SmtpReply dataEnd = readReply(in);
      if (dataEnd.code() != 250) {
        return classifyCode(dataEnd.code(), "MAIL_SEND_REJECTED");
      }

      try {
        sendLine(out, "QUIT");
      } catch (IOException ignored) {
      }
      return SendResult.sent(messageId);
    } catch (SocketTimeoutException ex) {
      return SendResult.uncertain("MAIL_TIMEOUT_UNCERTAIN");
    } catch (ConnectException | UnknownHostException ex) {
      return SendResult.retryable("MAIL_CONNECT_FAILED");
    } catch (IOException ex) {
      return SendResult.uncertain("MAIL_IO_UNCERTAIN");
    } finally {
      if (rawSocket != null) {
        try {
          rawSocket.close();
        } catch (IOException ignored) {
        }
      }
    }
  }

  private static Socket openSocket(MailProperties props) throws IOException {
    int connectMs = (int) Math.clamp(props.connectTimeout().toMillis(), 500, 30_000);
    int soMs = (int) Math.clamp(props.socketTimeout().toMillis(), 500, 60_000);
    if (props.ssl()) {
      SSLSocket sslSocket = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
      sslSocket.connect(new InetSocketAddress(props.host(), props.port()), connectMs);
      sslSocket.setSoTimeout(soMs);
      SSLParameters params = sslSocket.getSSLParameters();
      params.setEndpointIdentificationAlgorithm("HTTPS");
      sslSocket.setSSLParameters(params);
      sslSocket.startHandshake();
      return sslSocket;
    }
    Socket socket = new Socket();
    socket.connect(new InetSocketAddress(props.host(), props.port()), connectMs);
    socket.setSoTimeout(soMs);
    return socket;
  }

  private static Socket upgradeToTls(Socket plainSocket, MailProperties props) throws IOException {
    SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
    SSLSocket sslSocket =
        (SSLSocket) factory.createSocket(plainSocket, props.host(), props.port(), true);
    sslSocket.setSoTimeout((int) Math.clamp(props.socketTimeout().toMillis(), 500, 60_000));
    SSLParameters params = sslSocket.getSSLParameters();
    params.setEndpointIdentificationAlgorithm("HTTPS");
    sslSocket.setSSLParameters(params);
    sslSocket.startHandshake();
    return sslSocket;
  }

  private static String buildMimePayload(
      String fromName,
      String fromAddress,
      String toAddress,
      String subject,
      String messageId,
      String body) {
    String encodedName = encodeUtf8Header(fromName);
    String encodedSubject = encodeUtf8Header(subject);
    String dateHeader =
        DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC));
    String safeBody = body == null ? "" : body.replace("\r\n", "\n").replace("\r", "\n");
    String b64Body =
        Base64.getMimeEncoder(76, new byte[] {'\r', '\n'})
            .encodeToString(safeBody.getBytes(StandardCharsets.UTF_8));
    return "From: "
        + encodedName
        + " <"
        + fromAddress
        + ">\r\n"
        + "To: <"
        + toAddress
        + ">\r\n"
        + "Subject: "
        + encodedSubject
        + "\r\n"
        + "Date: "
        + dateHeader
        + "\r\n"
        + "Message-ID: "
        + messageId
        + "\r\n"
        + "MIME-Version: 1.0\r\n"
        + "Content-Type: text/plain; charset=UTF-8\r\n"
        + "Content-Transfer-Encoding: base64\r\n"
        + "\r\n"
        + b64Body;
  }

  private static String encodeUtf8Header(String text) {
    String clean = stripCrLf(text);
    return "=?UTF-8?B?"
        + Base64.getEncoder().encodeToString(clean.getBytes(StandardCharsets.UTF_8))
        + "?=";
  }

  private static void sendLine(BufferedWriter out, String line) throws IOException {
    out.write(line);
    out.write("\r\n");
    out.flush();
  }

  private record SmtpReply(int code) {}

  private static SmtpReply readReply(BufferedReader in) throws IOException {
    int code = -1;
    int lines = 0;
    while (lines++ < 50) {
      String line = in.readLine();
      if (line == null) {
        throw new IOException("Unexpected EOF from SMTP server");
      }
      if (line.length() < 3) {
        continue;
      }
      try {
        code = Integer.parseInt(line.substring(0, 3));
      } catch (NumberFormatException ex) {
        throw new IOException("Malformed SMTP reply");
      }
      if (line.length() == 3 || line.charAt(3) == ' ') {
        return new SmtpReply(code);
      }
    }
    throw new IOException("SMTP multiline reply exceeded limit");
  }

  private static SendResult classifyCode(int code, String fallbackCode) {
    if (code >= 400 && code < 500) {
      return SendResult.retryable("MAIL_TEMP_" + code);
    }
    if (code >= 500 && code < 600) {
      return SendResult.permanent("MAIL_PERM_" + code);
    }
    return SendResult.retryable(fallbackCode);
  }

  private static String sanitizeAddress(String address) {
    if (address == null) {
      return null;
    }
    String trimmed = address.trim();
    if (trimmed.length() < 5
        || trimmed.length() > 254
        || trimmed.indexOf('\r') >= 0
        || trimmed.indexOf('\n') >= 0
        || trimmed.indexOf('<') >= 0
        || trimmed.indexOf('>') >= 0
        || !trimmed.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")) {
      return null;
    }
    return trimmed;
  }

  private static String stripCrLf(String input) {
    return input.replace('\r', ' ').replace('\n', ' ').trim();
  }
}
