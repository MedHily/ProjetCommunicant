package udp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.*;

public class UdpClientService {

    private ClientUI ui;
    private DatagramSocket socket;
    private String clientName;
    private String serverIp = "localhost";
    private int serverPort = 9876;
    private boolean listening = false;
    private static final int BUFFER_SIZE = 65536;
    private static final int FILE_CHUNK_SIZE = 4096; // 4KB chunks - smaller for reliable UDP
    private Map<String, FileReceiver> fileReceivers = new HashMap<>();

    public UdpClientService(ClientUI ui) {
        this.ui = ui;
    }

    public void connect(String clientName, String serverIp) {
        this.clientName = clientName;
        this.serverIp = serverIp;

        new Thread(() -> {
            try {
                socket = new DatagramSocket();
                listening = true;

                Message joinMsg = new Message(Message.MessageType.JOIN, clientName,
                        "User " + clientName + " joined");
                sendMessage(joinMsg);

                ui.log("[SYSTEM] Connected as '" + clientName + "'");

                // Start listening for incoming messages
                listenForMessages();

            } catch (Exception e) {
                ui.log("[ERROR] Failed to connect: " + e.getMessage());
            }
        }).start();
    }

    public void disconnect() {
        if (socket != null && !socket.isClosed()) {
            try {
                Message leaveMsg = new Message(Message.MessageType.LEAVE, clientName, "Leaving chat");
                sendMessage(leaveMsg);
                listening = false;
                socket.close();
                ui.log("[SYSTEM] Disconnected");
            } catch (Exception e) {
                ui.log("[ERROR] Disconnect failed: " + e.getMessage());
            }
        }
    }

    public void sendTextMessage(String recipient, String text) {
        new Thread(() -> {
            try {
                Message msg = new Message(Message.MessageType.TEXT, clientName, recipient, text);
                sendMessage(msg);
                if (recipient == null) {
                    ui.log("[BROADCAST] " + clientName + ": " + text);
                } else {
                    ui.log("[TO " + recipient + "] " + clientName + ": " + text);
                }
            } catch (Exception e) {
                ui.log("[ERROR] Failed to send message: " + e.getMessage());
            }
        }).start();
    }

    public void sendFile(String recipient, String filePath) {
        new Thread(() -> {
            try {
                File file = new File(filePath);
                if (!file.exists()) {
                    ui.log("[ERROR] File not found: " + filePath);
                    return;
                }

                byte[] fileData = new byte[(int) file.length()];
                try (FileInputStream fis = new FileInputStream(file)) {
                    fis.read(fileData);
                }

                // Send file in chunks
                int totalChunks = (int) Math.ceil((double) fileData.length / FILE_CHUNK_SIZE);

                for (int i = 0; i < totalChunks; i++) {
                    int start = i * FILE_CHUNK_SIZE;
                    int end = Math.min(start + FILE_CHUNK_SIZE, fileData.length);
                    byte[] chunk = new byte[end - start];
                    System.arraycopy(fileData, start, chunk, 0, chunk.length);

                    Message msg = new Message(Message.MessageType.FILE_CHUNK, clientName, recipient, "");
                    msg.setFileName(file.getName());
                    msg.setFileData(chunk);
                    msg.setChunkNumber(i);
                    msg.setTotalChunks(totalChunks);
                    msg.setFileSize(file.length());

                    sendMessage(msg);

                    // Small delay to prevent UDP buffer overflow
                    Thread.sleep(10);
                }

                // Wait a bit before sending complete message
                Thread.sleep(50);

                Message completeMsg = new Message(Message.MessageType.FILE_COMPLETE, clientName, recipient, file.getName());
                completeMsg.setFileName(file.getName());
                sendMessage(completeMsg);

                ui.log("[FILE] Sent '" + file.getName() + "' to " + (recipient == null ? "all" : recipient));

            } catch (Exception e) {
                ui.log("[ERROR] Failed to send file: " + e.getMessage());
            }
        }).start();
    }

    public void sendVoiceMessage(String recipient, byte[] audioData) {
        new Thread(() -> {
            try {
                String voiceFileName = "voice_" + System.currentTimeMillis() + ".wav";
                int totalChunks = (int) Math.ceil((double) audioData.length / FILE_CHUNK_SIZE);

                for (int i = 0; i < totalChunks; i++) {
                    int start = i * FILE_CHUNK_SIZE;
                    int end = Math.min(start + FILE_CHUNK_SIZE, audioData.length);
                    byte[] chunk = new byte[end - start];
                    System.arraycopy(audioData, start, chunk, 0, chunk.length);

                    Message msg = new Message(Message.MessageType.VOICE, clientName, recipient, "chunk");
                    msg.setFileName(voiceFileName);
                    msg.setFileData(chunk);
                    msg.setChunkNumber(i);
                    msg.setTotalChunks(totalChunks);
                    msg.setFileSize(audioData.length);

                    sendMessage(msg);
                    Thread.sleep(10);
                }

                Thread.sleep(50);

                Message completeMsg = new Message(Message.MessageType.VOICE, clientName, recipient, "complete");
                completeMsg.setFileName(voiceFileName);
                sendMessage(completeMsg);

            } catch (Exception e) {
                ui.log("[ERROR] Failed to send voice message: " + e.getMessage());
            }
        }).start();
    }

    private void sendMessage(Message message) throws Exception {
        byte[] data = SerializationUtils.serialize(message);
        DatagramPacket packet = new DatagramPacket(data, data.length,
                InetAddress.getByName(serverIp), serverPort);
        socket.send(packet);
    }

    private void listenForMessages() {
        while (listening) {
            try {
                byte[] buffer = new byte[BUFFER_SIZE];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);

                Message message = (Message) SerializationUtils.deserialize(buffer, packet.getLength());

                switch (message.getType()) {
                    case TEXT:
                        handleTextMessage(message);
                        break;
                    case FILE_CHUNK:
                        handleFileChunk(message);
                        break;
                    case FILE_COMPLETE:
                        handleFileComplete(message);
                        break;
                    case VOICE:
                        handleVoiceMessage(message);
                        break;
                    case CLIENT_LIST_UPDATE:
                        handleClientListUpdate(message);
                        break;
                    default:
                        break;
                }
            } catch (Exception e) {
                if (listening) {
                    ui.log("[ERROR] Error receiving message: " + e.getMessage());
                }
            }
        }
    }

    private void handleTextMessage(Message message) {
        // Check if this is a private message
        if (message.getRecipient() != null && !message.getRecipient().isEmpty()) {
            // This is a private message
            ui.addPrivateMessage(message.getSender(), message.getContent());
        } else {
            // Broadcast message
            String display = "[" + message.getSender() + "] " + message.getContent();
            ui.addMessageToChat(display);
        }
    }

    private void handleFileChunk(Message message) {
        String fileKey = message.getSender() + "_" + message.getFileName();
        FileReceiver receiver = fileReceivers.get(fileKey);

        if (receiver == null) {
            receiver = new FileReceiver(message.getFileName(), message.getTotalChunks(),
                    message.getFileSize());
            fileReceivers.put(fileKey, receiver);
        }

        receiver.addChunk(message.getChunkNumber(), message.getFileData());
    }

    private void handleFileComplete(Message message) {
        String fileKey = message.getSender() + "_" + message.getFileName();
        FileReceiver receiver = fileReceivers.get(fileKey);

        if (receiver != null) {
            try {
                String fileName = message.getFileName();
                String downloadDir = System.getProperty("user.home") + File.separator + "Downloads"
                        + File.separator + "UDPChat";
                new File(downloadDir).mkdirs();

                String filePath = downloadDir + File.separator
                        + "udp_" + System.currentTimeMillis() + "_" + fileName;

                byte[] fileData = receiver.getCompleteFile();
                try (FileOutputStream fos = new FileOutputStream(filePath)) {
                    fos.write(fileData);
                }

                boolean isPrivate = message.getRecipient() != null && !message.getRecipient().isEmpty();

                if (isImageFile(fileName)) {
                    if (isPrivate) {
                        ui.addPrivateImage(message.getSender(), filePath);
                    } else {
                        ui.addImageToChat(filePath, message.getSender());
                    }
                } else {
                    if (isPrivate) {
                        ui.addPrivateFile(message.getSender(), filePath, fileName);
                    } else {
                        ui.addFileToChat(filePath, fileName, message.getSender());
                    }
                }

                fileReceivers.remove(fileKey);
            } catch (Exception e) {
                ui.log("[ERROR] Failed to save file: " + e.getMessage());
            }
        }
    }

    private void handleClientListUpdate(Message message) {
        String clientListStr = message.getContent();
        List<String> clients = new ArrayList<>();
        if (clientListStr != null && !clientListStr.isEmpty()) {
            for (String client : clientListStr.split(",")) {
                client = client.trim();
                if (!client.isEmpty() && !client.equals(clientName)) {
                    clients.add(client);
                }
            }
        }
        ui.updateClientList(clients);
    }

    private void handleVoiceMessage(Message message) {
        String content = message.getContent();
        String fileKey = message.getSender() + "_" + message.getFileName();

        if ("chunk".equals(content)) {
            FileReceiver receiver = fileReceivers.get(fileKey);
            if (receiver == null) {
                receiver = new FileReceiver(message.getFileName(), message.getTotalChunks(),
                        message.getFileSize());
                fileReceivers.put(fileKey, receiver);
            }
            receiver.addChunk(message.getChunkNumber(), message.getFileData());
        } else if ("complete".equals(content)) {
            FileReceiver receiver = fileReceivers.get(fileKey);
            if (receiver != null) {
                byte[] audioData = receiver.getCompleteFile();
                boolean isPrivate = message.getRecipient() != null && !message.getRecipient().isEmpty();
                ui.addVoiceMessage(message.getSender(), audioData, isPrivate);
                fileReceivers.remove(fileKey);
            }
        }
    }

    private boolean isImageFile(String fileName) {
        String lower = fileName.toLowerCase();
        return lower.endsWith(".png") || lower.endsWith(".jpg")
                || lower.endsWith(".jpeg") || lower.endsWith(".gif") || lower.endsWith(".bmp");
    }

    public boolean isConnected() {
        return socket != null && !socket.isClosed() && listening;
    }

    // Helper class for receiving file chunks
    private static class FileReceiver {

        private String fileName;
        private byte[][] chunks;
        private int totalChunks;
        private long fileSize;
        private int receivedChunks = 0;

        public FileReceiver(String fileName, int totalChunks, long fileSize) {
            this.fileName = fileName;
            this.totalChunks = totalChunks;
            this.fileSize = fileSize;
            this.chunks = new byte[totalChunks][];
        }

        public void addChunk(int chunkNumber, byte[] data) {
            chunks[chunkNumber] = data;
            receivedChunks++;
        }

        public byte[] getCompleteFile() {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try {
                for (byte[] chunk : chunks) {
                    if (chunk != null) {
                        baos.write(chunk);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return baos.toByteArray();
        }
    }
}

// Helper for byte array output stream
class ByteArrayOutputStream extends java.io.ByteArrayOutputStream {
}
