//22soft1011 onur can dolu
//22soft1029 özcan gültekin

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class Server {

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

    private static void sendAck(DatagramSocket socket, DatagramPacket receivedPacket, int ackNum)
            throws Exception {
        byte[] ackBytes = createPacket(-1, ackNum, "");

        DatagramPacket ackPacket
                = new DatagramPacket(
                        ackBytes,
                        ackBytes.length,
                        receivedPacket.getAddress(),
                        receivedPacket.getPort()
                );

        socket.send(ackPacket);
    }

    private static void logEvent(String event, int seqNum, int windowStart, int windowEnd) {
        String time = LocalTime.now().format(LOG_TIME_FORMAT);
        System.out.println(time + " | " + event + " | " + seqNum + " | "
                + windowStart + " | " + windowEnd);
    }

    private static int getWindowEnd(int expectedSeqNum) {
        return Math.min(expectedSeqNum + WINDOW_SIZE - 1, TOTAL_PACKETS - 1);
    }

    private static int getWindowStart(int expectedSeqNum) {
        return Math.min(expectedSeqNum, TOTAL_PACKETS - 1);
    }

    public static void main(String[] args) {

        try {
            DatagramSocket socket = new DatagramSocket(9000);

            System.out.println("Server is listening on port 9000.");

            byte[] buffer = new byte[4096];

            int expectedSeqNum = 0;

            while (true) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);

                socket.receive(packet);

                byte[] packetData = new byte[packet.getLength()];

                for (int i = 0; i < packet.getLength(); i++) {
                    packetData[i] = packet.getData()[i];
                }

                if (packetData.length < HEADER_SIZE) {
                    logEvent("DROP", -1, getWindowStart(expectedSeqNum), getWindowEnd(expectedSeqNum));
                    continue;
                }

                ByteBuffer tempBuffer = ByteBuffer.wrap(packetData);
                int seqForLog = tempBuffer.getInt();

                boolean checksumValid = isChecksumValid(packetData);

                if (checksumValid == false) {
                    logEvent("DROP", seqForLog, getWindowStart(expectedSeqNum), getWindowEnd(expectedSeqNum));

                    if (expectedSeqNum > 0) {
                        sendAck(socket, packet, expectedSeqNum - 1);
                    }

                    continue;
                }

                ByteBuffer packetBuffer = ByteBuffer.wrap(packetData);

                int seqNum = packetBuffer.getInt();

                packetBuffer.getInt();
                packetBuffer.getInt();

                if (seqNum != expectedSeqNum) {
                    logEvent("DROP", seqNum, getWindowStart(expectedSeqNum), getWindowEnd(expectedSeqNum));

                    if (expectedSeqNum > 0) {
                        sendAck(socket, packet, expectedSeqNum - 1);
                    }

                    continue;
                }

                logEvent("RCV", seqNum, getWindowStart(expectedSeqNum), getWindowEnd(expectedSeqNum));

                sendAck(socket, packet, seqNum);

                expectedSeqNum = expectedSeqNum + 1;
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
