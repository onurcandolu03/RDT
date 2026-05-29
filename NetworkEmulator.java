/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package socket;


import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class NetworkEmulator {

  
    private static final int EMULATOR_PORT = 8000;
    private static final String SERVER_IP = "localhost";
    private static final int SERVER_PORT = 9000;

    
    private static final double DROP_RATE = 0.15;      // 15% packet loss
    private static final double CORRUPT_RATE = 0.05;   // 5% corruption
    private static final int MAX_DELAY_MS = 50;        // Up to 50ms delay

    private static InetAddress clientAddress = null;
    private static int clientPort = -1;

    public static void main(String[] args) {
        System.out.println("=== RDT Network Emulator Started ===");
        System.out.println("Listening on port: " + EMULATOR_PORT);
        System.out.println("Forwarding to Server: " + SERVER_IP + ":" + SERVER_PORT);
        System.out.println("Drop Rate: " + (DROP_RATE * 100) + "%");
        System.out.println("Corruption Rate: " + (CORRUPT_RATE * 100) + "%");
        System.out.println("Max Delay: " + MAX_DELAY_MS + "ms");
        System.out.println("====================================");

        try (DatagramSocket socket = new DatagramSocket(EMULATOR_PORT)) {
            InetAddress serverAddress = InetAddress.getByName(SERVER_IP);
            Random random = new Random();
            
           
            ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(20);

            byte[] buffer = new byte[4096];

            while (true) {
                DatagramPacket incomingPacket = new DatagramPacket(buffer, buffer.length);
                socket.receive(incomingPacket);

                
                boolean isFromServer = incomingPacket.getPort() == SERVER_PORT && 
                                       incomingPacket.getAddress().equals(serverAddress);

                InetAddress targetAddress;
                int targetPort;

                if (isFromServer) {
                    if (clientAddress == null) {
                        System.out.println("[!] Received packet from server, but no client known yet. Dropping.");
                        continue;
                    }
                    targetAddress = clientAddress;
                    targetPort = clientPort;
                } else {
                    
                    if (clientAddress == null) {
                        clientAddress = incomingPacket.getAddress();
                        clientPort = incomingPacket.getPort();
                        System.out.println("[INFO] Client detected at " + clientAddress + ":" + clientPort);
                    }
                    targetAddress = serverAddress;
                    targetPort = SERVER_PORT;
                }

                
                byte[] payloadData = new byte[incomingPacket.getLength()];
                System.arraycopy(incomingPacket.getData(), incomingPacket.getOffset(), payloadData, 0, incomingPacket.getLength());

                
                
                
                if (random.nextDouble() < DROP_RATE) {
                    System.out.println("[SABOTAGE] Dropped packet from " + incomingPacket.getPort());
                    continue; // Do not forward
                }

                
                if (random.nextDouble() < CORRUPT_RATE && payloadData.length > 0) {
                    int byteToCorrupt = random.nextInt(payloadData.length);
                    payloadData[byteToCorrupt] = (byte) ~payloadData[byteToCorrupt]; // Bitwise NOT
                    System.out.println("[SABOTAGE] Corrupted packet from " + incomingPacket.getPort());
                }

               
                int delayMs = random.nextInt(MAX_DELAY_MS + 1);
                System.out.println("[DELAY] "+delayMs+" ms delay on packet from " + incomingPacket.getPort());
                DatagramPacket outgoingPacket = new DatagramPacket(payloadData, payloadData.length, targetAddress, targetPort);

                
                scheduler.schedule(() -> {
                    try {
                        socket.send(outgoingPacket);
                    } catch (IOException e) {
                        System.err.println("Failed to forward packet: " + e.getMessage());
                    }
                }, delayMs, TimeUnit.MILLISECONDS);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
