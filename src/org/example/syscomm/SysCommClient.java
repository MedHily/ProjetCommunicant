package org.example.syscomm;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.Base64;
import java.nio.file.Files;

/**
 * Simple TCP client for the SysCommTCP server.
 * Usage: create instance, call start(), then sendAll/sendTo, and finally close().
 */
public class SysCommClient {
    private final String host;
    private final int port;
    private final String name;

    private Socket socket;
    private BufferedWriter out;
    private BufferedReader in;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private volatile boolean running = false;
    // message handler callback (optional) for GUI or other listeners
    private Consumer<String> messageHandler;

    public SysCommClient(String host, int port, String name) {
        this.host = host;
        this.port = port;
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setMessageHandler(Consumer<String> handler) {
        this.messageHandler = handler;
    }

    public void start() throws IOException {
        socket = new Socket(host, port);
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
        running = true;

        // send name
        sendLine("NAME:" + name);

        // start reader thread
        reader.submit(() -> {
            try {
                String line;
                while (running && (line = in.readLine()) != null) {
                    if (messageHandler != null) {
                        messageHandler.accept(line);
                    } else {
                        System.out.println("[" + name + "] RECV => " + line);
                    }
                }
            } catch (IOException e) {
                // ignore
            } finally {
                running = false;
            }
        });

        System.out.println("[" + name + "] connected to " + host + ":" + port);
    }

    private synchronized void sendLine(String l) throws IOException {
        out.write(l);
        out.write('\n');
        out.flush();
    }

    public void sendAll(String message) throws IOException {
        sendLine("ALL:" + message);
    }

    public void sendTo(String target, String message) throws IOException {
        sendLine("TO:" + target + ":" + message);
    }

    // Envoyer un fichier (image ou autre)
    public void sendFile(String target, File file) throws IOException {
        byte[] fileContent = Files.readAllBytes(file.toPath());
        String encodedFile = Base64.getEncoder().encodeToString(fileContent);
        String fileName = file.getName();
        String fileType = getFileExtension(fileName);

        if (target == null || target.isEmpty()) {
            sendLine("FILE_ALL:" + fileName + ":" + fileType + ":" + encodedFile);
        } else {
            sendLine("FILE_TO:" + target + ":" + fileName + ":" + fileType + ":" + encodedFile);
        }
    }

    // Envoyer une image (affichage direct)
    public void sendImage(String target, File imageFile) throws IOException {
        byte[] imageBytes = Files.readAllBytes(imageFile.toPath());
        String encodedImage = Base64.getEncoder().encodeToString(imageBytes);
        String imageName = imageFile.getName();

        if (target == null || target.isEmpty()) {
            sendLine("IMAGE_ALL:" + imageName + ":" + encodedImage);
        } else {
            sendLine("IMAGE_TO:" + target + ":" + imageName + ":" + encodedImage);
        }
    }

    // Envoyer un message vocal
    public void sendAudio(String target, byte[] audioData, String audioName) throws IOException {
        String encodedAudio = Base64.getEncoder().encodeToString(audioData);

        if (target == null || target.isEmpty()) {
            sendLine("AUDIO_ALL:" + audioName + ":" + encodedAudio);
        } else {
            sendLine("AUDIO_TO:" + target + ":" + audioName + ":" + encodedAudio);
        }
    }

    private String getFileExtension(String fileName) {
        int lastIndex = fileName.lastIndexOf('.');
        return lastIndex > 0 ? fileName.substring(lastIndex + 1).toLowerCase() : "";
    }

    public void close() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
        reader.shutdownNow();
        System.out.println("[" + name + "] closed");
    }
}
