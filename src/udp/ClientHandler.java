package udp;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.*;

public class ClientHandler implements Runnable {

    private DatagramSocket socket;
    private DatagramPacket packet;
    private ServerUI ui;
    private Map<String, ClientInfo> clientRegistry;

    public ClientHandler(DatagramSocket socket, DatagramPacket packet, ServerUI ui,
            Map<String, ClientInfo> clientRegistry) {
        this.socket = socket;
        this.packet = packet;
        this.ui = ui;
        this.clientRegistry = clientRegistry;
    }

    @Override
    public void run() {
        try {
            Message message = (Message) SerializationUtils.deserialize(packet.getData(), packet.getLength());
            InetAddress address = packet.getAddress();
            int port = packet.getPort();
            String clientKey = address + ":" + port;

            ui.log("[RECEIVED] " + message.toString());

            switch (message.getType()) {
                case JOIN:
                    handleJoin(message, clientKey, address, port);
                    break;
                case LEAVE:
                    handleLeave(message, clientKey);
                    break;
                case TEXT:
                    handleText(message, clientKey);
                    break;
                case FILE:
                case FILE_CHUNK:
                case FILE_COMPLETE:
                    handleFile(message, clientKey);
                    break;
                case VOICE:
                    handleVoice(message, clientKey);
                    break;
                case LIST_CLIENTS:
                    handleListClients(clientKey);
                    break;
                default:
                    ui.log("[ERROR] Unknown message type: " + message.getType());
            }

        } catch (Exception e) {
            ui.log("[ERROR] " + e.getMessage());
        }
    }

    private void handleJoin(Message message, String clientKey, InetAddress address, int port) {
        String clientName = message.getSender();
        ClientInfo clientInfo = new ClientInfo(clientName, address, port);
        clientRegistry.put(clientName, clientInfo);
        ui.log("[JOIN] " + clientName + " (" + clientKey + ")");
        ui.updateClientList(new ArrayList<>(clientRegistry.keySet()));

        broadcastMessage(new Message(Message.MessageType.TEXT, "SERVER",
                clientName + " has joined the chat"));

        // Send updated client list to all clients
        broadcastClientList();
    }

    private void handleLeave(Message message, String clientKey) {
        String clientName = message.getSender();
        clientRegistry.remove(clientName);
        ui.log("[LEAVE] " + clientName);
        ui.updateClientList(new ArrayList<>(clientRegistry.keySet()));

        broadcastMessage(new Message(Message.MessageType.TEXT, "SERVER",
                clientName + " has left the chat"));

        // Send updated client list to all clients
        broadcastClientList();
    }

    private void handleText(Message message, String clientKey) {
        if (message.getRecipient() == null) {
            // Broadcast message
            broadcastMessage(message);
        } else {
            // Private message
            sendToClient(message.getRecipient(), message);
        }
    }

    private void handleFile(Message message, String clientKey) {
        if (message.getRecipient() == null) {
            broadcastMessage(message);
        } else {
            sendToClient(message.getRecipient(), message);
        }
    }

    private void handleVoice(Message message, String clientKey) {
        if (message.getRecipient() == null) {
            broadcastMessage(message);
        } else {
            sendToClient(message.getRecipient(), message);
        }
    }

    private void handleListClients(String clientKey) {
        // This would send back the list of clients
        // Implementation optional
    }

    private void broadcastMessage(Message message) {
        try {
            byte[] data = SerializationUtils.serialize(message);
            for (ClientInfo client : clientRegistry.values()) {
                DatagramPacket sendPacket = new DatagramPacket(data, data.length,
                        client.getAddress(), client.getPort());
                socket.send(sendPacket);
            }
        } catch (Exception e) {
            ui.log("[ERROR] Failed to broadcast: " + e.getMessage());
        }
    }

    private void sendToClient(String clientName, Message message) {
        try {
            ClientInfo client = clientRegistry.get(clientName);
            if (client != null) {
                byte[] data = SerializationUtils.serialize(message);
                DatagramPacket sendPacket = new DatagramPacket(data, data.length,
                        client.getAddress(), client.getPort());
                socket.send(sendPacket);
                ui.log("[SENT] Message to " + clientName);
            } else {
                ui.log("[ERROR] Client not found: " + clientName);
            }
        } catch (Exception e) {
            ui.log("[ERROR] Failed to send to client: " + e.getMessage());
        }
    }

    private void broadcastClientList() {
        try {
            Message clientListMsg = new Message(Message.MessageType.CLIENT_LIST_UPDATE, "SERVER",
                    "Client list update");
            StringBuilder clientList = new StringBuilder();
            for (String clientName : clientRegistry.keySet()) {
                clientList.append(clientName).append(",");
            }
            clientListMsg.setContent(clientList.toString());

            byte[] data = SerializationUtils.serialize(clientListMsg);
            for (ClientInfo client : clientRegistry.values()) {
                DatagramPacket sendPacket = new DatagramPacket(data, data.length,
                        client.getAddress(), client.getPort());
                socket.send(sendPacket);
            }
        } catch (Exception e) {
            ui.log("[ERROR] Failed to broadcast client list: " + e.getMessage());
        }
    }

    static class ClientInfo {

        private String name;
        private InetAddress address;
        private int port;

        public ClientInfo(String name, InetAddress address, int port) {
            this.name = name;
            this.address = address;
            this.port = port;
        }

        public String getName() {
            return name;
        }

        public InetAddress getAddress() {
            return address;
        }

        public int getPort() {
            return port;
        }
    }
}
