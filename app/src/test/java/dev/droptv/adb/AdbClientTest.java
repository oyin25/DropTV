package dev.droptv.adb;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

/** A scripted local daemon exercises the actual wire protocol, without a phone, TV, or adb executable. */
public class AdbClientTest {
    private static KeyPair key;

    @BeforeClass public static void makeKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        key = generator.generateKeyPair();
    }

    @Test public void firstUsePromptsThenReadsMultiPacketShellOutput() throws Exception {
        exchange(tv -> {
            byte[] token = new byte[20];
            new Random(5).nextBytes(token);
            tv.send("AUTH", 1, 0, token);
            byte[] signed = tv.expect("AUTH", 2, 0);
            Signature verifier = Signature.getInstance("NONEwithRSA");
            verifier.initVerify(key.getPublic());
            verifier.update(Base64.getDecoder().decode("MCEwCQYFKw4DAhoFAAQU"));
            verifier.update(token);
            assertTrue(verifier.verify(signed));

            tv.send("AUTH", 1, 0, new byte[20]);
            String announcement = string(tv.expect("AUTH", 3, 0));
            assertTrue(announcement.endsWith("\0"));
            byte[] raw = Base64.getDecoder().decode(announcement.split(" ")[0]);
            assertEquals(524, raw.length);
            ByteBuffer wire = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(64, wire.getInt());
            RSAPublicKey pub = (RSAPublicKey) key.getPublic();
            assertEquals(-1, wire.getInt() * pub.getModulus().intValue());
            assertEquals(pub.getModulus(), readInteger(wire));
            assertEquals(BigInteger.valueOf(2).modPow(BigInteger.valueOf(4096), pub.getModulus()), readInteger(wire));
            assertEquals(65537, wire.getInt());

            tv.connected(0x01000001, 262144);
            tv.open(1, "shell:getprop ro.product.model");
            byte[] reply = bytes("TV ✓\r\n");
            tv.write(1, Arrays.copyOf(reply, 4));
            tv.write(1, Arrays.copyOfRange(reply, 4, reply.length));
            tv.send("CLSE", 9, 1, new byte[0]);
            tv.expect("CLSE", 1, 9);
        }, (adb, port) -> {
            AtomicBoolean prompted = new AtomicBoolean();
            adb.connect("127.0.0.1", port, () -> assertFalse(prompted.getAndSet(true)));
            assertTrue(prompted.get());
            assertEquals("TV ✓\r\n", adb.shell("getprop ro.product.model"));
        });
    }

    @Test public void pushesSeveralLegacyPacketsAndReusesConnection() throws Exception {
        byte[] content = new byte[83465];
        new Random(6).nextBytes(content);
        exchange(tv -> {
            tv.connected(0x01000000, 4096);
            tv.open(1, "sync:");
            assertArrayEquals(record("SEND", bytes("/data/local/tmp/test.apk,33188")), tv.readWrite(1));
            ByteArrayOutputStream received = new ByteArrayOutputStream();
            while (received.size() < content.length) {
                byte[] data = tv.readWrite(1);
                assertTrue(data.length <= 4096);
                byte[] block = Arrays.copyOfRange(data, 8, data.length);
                assertArrayEquals(record("DATA", block), data);
                received.write(block);
            }
            assertArrayEquals(content, received.toByteArray());
            assertEquals("DONE", string(Arrays.copyOf(tv.readWrite(1), 4)));
            tv.write(1, bytes("OKAY"));
            tv.write(1, new byte[4]);
            tv.expect("CLSE", 1, 9);
            tv.send("CLSE", 9, 1, new byte[0]); // late reply from the closed stream
            tv.open(2, "shell:pm install -r /data/local/tmp/test.apk");
            tv.write(2, bytes("Success\n"));
            tv.send("CLSE", 9, 2, new byte[0]);
            tv.expect("CLSE", 2, 9);
        }, (adb, port) -> {
            adb.connect("127.0.0.1", port, () -> fail("unexpected prompt"));
            AtomicLong count = new AtomicLong();
            adb.push(new ByteArrayInputStream(content), "/data/local/tmp/test.apk",
                    sent -> assertTrue(sent > count.getAndSet(sent)));
            assertEquals(content.length, count.get());
            assertEquals("Success\n", adb.shell("pm install -r /data/local/tmp/test.apk"));
        });
    }

    @Test public void reportsEarlySyncFailureEvenBeforeWriteAcknowledgement() throws Exception {
        exchange(tv -> {
            tv.connected(0x01000001, 262144);
            tv.open(1, "sync:");
            tv.expect("WRTE", 1, 9);
            byte[] failure = record("FAIL", bytes("No space left on device"));
            tv.write(1, Arrays.copyOf(failure, 9));
            tv.send("OKAY", 9, 1, new byte[0]);
            tv.write(1, Arrays.copyOfRange(failure, 9, failure.length));
            tv.expect("CLSE", 1, 9);
        }, (adb, port) -> {
            adb.connect("127.0.0.1", port, () -> fail("unexpected prompt"));
            IOException error = assertThrows(IOException.class, () ->
                    adb.push(new ByteArrayInputStream(new byte[200]), "/sdcard/full", n -> fail("progress")));
            assertTrue(error.getMessage().contains("No space left"));
            assertFalse(adb.isClosed());
        });
    }

    @Test public void lostConnectionCannotReportSuccessfulInstall() throws Exception {
        exchange(tv -> {
            tv.connected(0x01000001, 262144);
            tv.open(1, "shell:pm install-commit 120");
            tv.write(1, bytes("Success\n"));
            // Network failure before the stream has been closed normally.
        }, (adb, port) -> {
            adb.connect("127.0.0.1", port, () -> fail("unexpected prompt"));
            assertThrows(IOException.class, () -> adb.shell("pm install-commit 120"));
            assertTrue(adb.isClosed());
        });
    }

    @Test public void closingUnblocksThePendingOperation() throws Exception {
        CountDownLatch waiting = new CountDownLatch(1);
        exchange(tv -> {
            tv.connected(0x01000001, 262144);
            tv.open(1, "shell:getprop ro.product.model");
            waiting.countDown();
            assertEquals(-1, tv.in.read());
        }, (adb, port) -> {
            adb.connect("127.0.0.1", port, () -> fail("unexpected prompt"));
            FutureTask<IOException> pending = new FutureTask<>(() ->
                    assertThrows(IOException.class, () -> adb.shell("getprop ro.product.model")));
            new Thread(pending, "test-command").start();
            assertTrue(waiting.await(3, TimeUnit.SECONDS));
            adb.close();
            assertNotNull(pending.get(2, TimeUnit.SECONDS));
            assertTrue(adb.isClosed());
        });
    }

    @Test public void reportsPairingOnlyEndpoint() throws Exception {
        exchange(tv -> tv.send("STLS", 0x01000000, 0, new byte[0]), (adb, port) -> {
            IOException error = assertThrows(IOException.class, () ->
                    adb.connect("127.0.0.1", port, () -> fail("unexpected prompt")));
            assertTrue(error.getMessage().contains("pairing"));
        });
    }

    @Test public void rejectsOversizedPacketsBeforeAllocation() throws Exception {
        exchange(tv -> {
            tv.out.write(little(24).put(bytes("CNXN")).putInt(0x01000000).putInt(4096)
                    .putInt(Integer.MAX_VALUE).putInt(0).putInt(~tag("CNXN")).array());
        }, (adb, port) -> {
            IOException error = assertThrows(IOException.class, () ->
                    adb.connect("127.0.0.1", port, () -> fail("unexpected prompt")));
            assertTrue(error.getMessage().contains("packet"));
        });
    }

    private static BigInteger readInteger(ByteBuffer wire) {
        byte[] number = new byte[256];
        for (int i = number.length - 1; i >= 0; i--) number[i] = wire.get();
        return new BigInteger(1, number);
    }

    private static byte[] bytes(String text) { return text.getBytes(UTF_8); }
    private static String string(byte[] bytes) { return new String(bytes, UTF_8); }
    private static ByteBuffer little(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
    private static int tag(String name) { return little(4).put(bytes(name)).getInt(0); }
    private static byte[] record(String type, byte[] data) {
        return little(8 + data.length).put(bytes(type)).putInt(data.length).put(data).array();
    }

    private interface Script { void run(Peer tv) throws Exception; }
    private interface Operation { void run(AdbClient client, int port) throws Exception; }

    private static void exchange(Script script, Operation operation) throws Exception {
        try (ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            listener.setSoTimeout(5000);
            FutureTask<Void> server = new FutureTask<>(() -> {
                try (Socket socket = listener.accept()) {
                    socket.setSoTimeout(5000);
                    socket.setTcpNoDelay(true);
                    Peer tv = new Peer(socket);
                    assertEquals("host::\0", string(tv.expect("CNXN", 0x01000001, 262144)));
                    script.run(tv);
                }
                return null;
            });
            new Thread(server, "test-adbd").start();
            try (AdbClient client = new AdbClient(key)) {
                operation.run(client, listener.getLocalPort());
            } finally {
                server.get(6, TimeUnit.SECONDS);
            }
        }
    }

    private static class Peer {
        final DataInputStream in;
        final OutputStream out;
        boolean checksums = true;

        Peer(Socket socket) throws IOException {
            in = new DataInputStream(socket.getInputStream());
            out = socket.getOutputStream();
        }

        void connected(int version, int limit) throws IOException {
            checksums = version == 0x01000000;
            send("CNXN", version, limit, bytes("device::\0"));
        }

        void open(int stream, String name) throws IOException {
            assertEquals(name + '\0', string(expect("OPEN", stream, 0)));
            send("OKAY", 9, stream, new byte[0]);
        }

        byte[] readWrite(int stream) throws IOException {
            byte[] payload = expect("WRTE", stream, 9);
            send("OKAY", 9, stream, new byte[0]);
            return payload;
        }

        void write(int stream, byte[] data) throws IOException {
            send("WRTE", 9, stream, data);
            expect("OKAY", stream, 9);
        }

        byte[] expect(String name, int first, int second) throws IOException {
            ByteBuffer header = little(24);
            in.readFully(header.array());
            assertEquals(tag(name), header.getInt());
            assertEquals(first, header.getInt());
            assertEquals(second, header.getInt());
            int count = header.getInt();
            assertTrue(count >= 0 && count <= 262144);
            byte[] data = new byte[count];
            in.readFully(data);
            assertEquals(checksum(data), header.getInt());
            assertEquals(~tag(name), header.getInt());
            return data;
        }

        void send(String name, int first, int second, byte[] payload) throws IOException {
            out.write(little(24 + payload.length).put(bytes(name)).putInt(first).putInt(second)
                    .putInt(payload.length).putInt(checksum(payload)).putInt(~tag(name)).put(payload).array());
        }

        int checksum(byte[] payload) {
            int sum = 0;
            if (checksums) for (byte b : payload) sum += Byte.toUnsignedInt(b);
            return sum;
        }
    }
}
