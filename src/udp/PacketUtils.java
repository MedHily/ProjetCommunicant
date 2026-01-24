package udp;

import java.net.DatagramPacket;

public class PacketUtils {
    
    public static String packetToString(DatagramPacket packet) {
        return new String(packet.getData(), 0, packet.getLength());
    }

    public static DatagramPacket createDatagramPacket(String data, java.net.InetAddress address, int port) {
        byte[] buf = data.getBytes();
        return new DatagramPacket(buf, buf.length, address, port);
    }

    public static int parseInt(String data, int defaultValue) {
        try {
            return Integer.parseInt(data.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
