package udp;


import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

    
public class UdpServerService {
    private DatagramSocket socket;
    private boolean running;
    private ExecutorService executor;
    private ServerUI ui;
    private Map<String, ClientHandler.ClientInfo> clientRegistry;

    public UdpServerService(int port, ServerUI ui) {
        this.ui = ui;
        this.clientRegistry = Collections.synchronizedMap(new HashMap<>());
        try {
            socket = new DatagramSocket(port);
            executor = Executors.newFixedThreadPool(20);
            ui.log("Server initialized on port " + port);
        } catch (Exception e) {
            ui.log("Error initializing server: " + e.getMessage());
        }
    }

    public void start() {
        running = true;
        new Thread(() -> {
            try {
                byte[] buffer = new byte[65536]; // Increased buffer for file transfers
                ui.log("Server listening for connections...");
                while (running) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    executor.submit(new ClientHandler(socket, packet, ui, clientRegistry));
                }{
                    
                }
            } catch (IOException e) {
                if (running) ui.log("Server error: " + e.getMessage());
            }
        }).start();
    }

    public void stop() {
        running = false;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
        if (executor != null) {
            executor.shutdown();
        }
        ui.log("Server stopped.");
    }

    public boolean isRunning() {
        return running;
    }

    public Map<String, ClientHandler.ClientInfo> getClientRegistry() {
        return clientRegistry;
    }
}
