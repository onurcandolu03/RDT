//22soft1011 onur can dolu
//22soft1029 özcan gültekin

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class Client {

    private static final int HEADER_SIZE = 12;
    private static final int MAX_PACKET_SIZE = 4096;
    private static final int WINDOW_SIZE = 7;
    private static final int TOTAL_PACKETS = 15;
    private static final DateTimeFormatter LOG_TIME_FORMAT
            = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private static int calculateChecksum(byte[] data) {
        int even = 0;
        int odd = 0;

        for (int i = 0; i < data.length; i++) {
            int value = data[i];

            if (value < 0) {
                value = value + 256;
            }

            if (i % 2 == 0) {
                even = even + value;
            } else {
                odd = odd + value;
            }
        }

        return even - odd;
    }

    private static byte[] createPacket(int seqNum, int ackNum, String message) {
        byte[] payload = message.getBytes(StandardCharsets.UTF_8);

        if (HEADER_SIZE + payload.length > MAX_PACKET_SIZE) {
            throw new IllegalArgumentException("Packet size exceeds 4096 bytes");
        }

        ByteBuffer buffer = ByteBuffer.allocate(HEADER_SIZE + payload.length);

        buffer.putInt(seqNum);
        buffer.putInt(ackNum);
        buffer.putInt(0);
        buffer.put(payload);

        byte[] packet = buffer.array();

        int checksum = calculateChecksum(packet);

        ByteBuffer.wrap(packet).putInt(8, checksum);

        return packet;
    }

    private static boolean isChecksumValid(byte[] packetData) {
        int receivedChecksum = ByteBuffer.wrap(packetData).getInt(8);

        ByteBuffer.wrap(packetData).putInt(8, 0);

        int calculatedChecksum = calculateChecksum(packetData);

        ByteBuffer.wrap(packetData).putInt(8, receivedChecksum);

        if (receivedChecksum == calculatedChecksum) {
            return true;
        } else {
            return false;
        }
    }

    private static void logEvent(String event, int seqNum, int windowStart, int windowEnd) {
        String time = LocalTime.now().format(LOG_TIME_FORMAT);
        System.out.println(time + " | " + event + " | " + seqNum + " | "
                + windowStart + " | " + windowEnd);
    }

    private static int getWindowEnd(int base) {
        return Math.min(base + WINDOW_SIZE - 1, TOTAL_PACKETS - 1);
    }

    public static void main(String[] args) {
        try {
            DatagramSocket socket = new DatagramSocket();
            socket.setSoTimeout(2000);

            InetAddress address = InetAddress.getByName("localhost");

            String[] messages = new String[TOTAL_PACKETS];

            for (int i = 0; i < TOTAL_PACKETS; i++) {
                messages[i] = "Message " + i;
            }

            int base = 0;
            int nextSeqNum = 0;

            while (nextSeqNum < base + WINDOW_SIZE && nextSeqNum < TOTAL_PACKETS) {
                byte[] data = createPacket(
                        nextSeqNum,
                        -1,
                        messages[nextSeqNum]
                );

                DatagramPacket packet = new DatagramPacket(
                        data,
                        data.length,
                        address,
                        8000
                );

                socket.send(packet);

                logEvent("SEND", nextSeqNum, base, getWindowEnd(base));

                nextSeqNum = nextSeqNum + 1;
            }

            while (base < TOTAL_PACKETS) {
                byte[] ackBuffer = new byte[MAX_PACKET_SIZE];

                DatagramPacket ackPacket = new DatagramPacket(
                        ackBuffer,
                        ackBuffer.length
                );

                try {
                    socket.receive(ackPacket);
                } catch (SocketTimeoutException e) {
                    logEvent("TIMEOUT", base, base, getWindowEnd(base));

                    for (int seq = base; seq < nextSeqNum; seq++) {
                        byte[] data = createPacket(
                                seq,
                                -1,
                                messages[seq]
                        );

                        DatagramPacket packet = new DatagramPacket(
                                data,
                                data.length,
                                address,
                                8000
                        );

                        socket.send(packet);

                        logEvent("RTX", seq, base, getWindowEnd(base));
                    }

                    continue;
                }

                byte[] ackData = new byte[ackPacket.getLength()];

                for (int i = 0; i < ackPacket.getLength(); i++) {
                    ackData[i] = ackPacket.getData()[i];
                }

                if (ackData.length < HEADER_SIZE) {
                    logEvent("DROP", -1, base, getWindowEnd(base));
                    continue;
                }

                boolean checksumValid = isChecksumValid(ackData);

                if (checksumValid == false) {
                    logEvent("DROP", -1, base, getWindowEnd(base));
                    continue;
                }

                ByteBuffer ackByteBuffer = ByteBuffer.wrap(ackData);

                ackByteBuffer.getInt();
                int ackNum = ackByteBuffer.getInt();

                if (ackNum >= base) {
                    base = ackNum + 1;
                }

                while (nextSeqNum < base + WINDOW_SIZE && nextSeqNum < TOTAL_PACKETS) {
                    byte[] data = createPacket(
                            nextSeqNum,
                            -1,
                            messages[nextSeqNum]
                    );

                    DatagramPacket packet = new DatagramPacket(
                            data,
                            data.length,
                            address,
                            8000
                    );

                    socket.send(packet);

                    logEvent("SEND", nextSeqNum, base, getWindowEnd(base));

                    nextSeqNum = nextSeqNum + 1;
                }
            }

            socket.close();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
