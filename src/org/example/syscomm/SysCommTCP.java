package org.example.syscomm;

import java.io.*;
import java.net.*;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple TCP server that accepts multiple clients and routes messages between them.
 * Protocol (text lines):
 * - Client sends: NAME:<clientName>  (optional, server will assign if absent)
 * - Client sends: ALL:<message>      (broadcast to all clients)
 * - Client sends: TO:<target>:<message>  (send to specific client name)
 *
 * Server sends to clients lines of form: FROM:<sender>:<message>
 */
public class SysCommTCP {
    private final int port;
    private ServerSocket serverSocket;
    private final ExecutorService acceptor = Executors.newSingleThreadExecutor();
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final AtomicInteger idCounter = new AtomicInteger(1);
    private volatile boolean running = false;

    public SysCommTCP(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        acceptor.submit(() -> {
            while (running && !serverSocket.isClosed()) {
                try {
                    Socket socket = serverSocket.accept();
                    ClientHandler handler = new ClientHandler(socket);
                    clientPool.submit(handler);
                } catch (IOException e) {
                    if (running) {
                        e.printStackTrace();
                    }
                }
            }
        });
        System.out.println("SysCommTCP started on port " + port);
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException ignored) {
        }
        clientPool.shutdownNow();
        acceptor.shutdownNow();
        System.out.println("SysCommTCP stopped");
    }

    protected void registerClient(String name, ClientHandler handler) {
        clients.put(name, handler);
        System.out.println("Registered client: " + name);
        broadcastClientsList();
    }

    protected void unregisterClient(String name) {
        clients.remove(name);
        System.out.println("Unregistered client: " + name);
        broadcastClientsList();
    }

    private void broadcastClientsList() {
        StringBuilder sb = new StringBuilder();
        for (String clientName : clients.keySet()) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(clientName);
        }
        String clientsList = "CLIENTS_LIST:" + sb.toString();
        for (ClientHandler h : clients.values()) {
            h.send(clientsList);
        }
    }

    protected void broadcast(String from, String message) {
        String out = "FROM:" + from + ":" + message;
        for (ClientHandler h : clients.values()) {
            h.send(out);
        }
    }

    protected void sendTo(String from, String to, String message) {
        ClientHandler h = clients.get(to);
        if (h != null) {
            h.send("FROM:" + from + ":" + message);
        }
    }

    protected void broadcastFile(String from, String fileData) {
        String out = "FILE_FROM:" + from + ":" + fileData;
        for (ClientHandler h : clients.values()) {
            h.send(out);
        }
    }

    protected void sendFileTo(String from, String to, String fileData) {
        ClientHandler h = clients.get(to);
        if (h != null) {
            h.send("FILE_FROM:" + from + ":" + fileData);
        }
    }

    protected void broadcastImage(String from, String imageData) {
        String out = "IMAGE_FROM:" + from + ":" + imageData;
        for (ClientHandler h : clients.values()) {
            h.send(out);
        }
    }

    protected void sendImageTo(String from, String to, String imageData) {
        ClientHandler h = clients.get(to);
        if (h != null) {
            h.send("IMAGE_FROM:" + from + ":" + imageData);
        }
    }

    protected void broadcastAudio(String from, String audioData) {
        String out = "AUDIO_FROM:" + from + ":" + audioData;
        for (ClientHandler h : clients.values()) {
            h.send(out);
        }
    }

    protected void sendAudioTo(String from, String to, String audioData) {
        ClientHandler h = clients.get(to);
        if (h != null) {
            h.send("AUDIO_FROM:" + from + ":" + audioData);
        }
    }

    protected class ClientHandler implements Runnable {
        private final Socket socket;
        private String name;
        private BufferedReader in;
        private BufferedWriter out;
        private volatile boolean connected = true;

        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        public void send(String line) {
            try {
                out.write(line);
                out.write('\n');
                out.flush();
            } catch (IOException e) {
                // on error, disconnect
                disconnect();
            }
        }

        private void disconnect() {
            connected = false;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            if (name != null) {
                unregisterClient(name);
            }
        }

        @Override
        public void run() {
            try (Socket s = socket) {
                in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), "UTF-8"));

                // first, try to read a NAME line (non-blocking with timeout would be nicer but keep simple)
                s.setSoTimeout(5000); // wait max 5s for a name
                String line = null;
                try {
                    line = in.readLine();
                } catch (SocketTimeoutException ste) {
                    // ignore, we'll assign a name
                }
                s.setSoTimeout(0);

                if (line != null && line.startsWith("NAME:")) {
                    name = line.substring(5).trim();
                } else {
                    name = "Client-" + idCounter.getAndIncrement();
                    // if the first line wasn't a name, but a message, handle it below
                    if (line != null) {
                        handleLine(line);
                    }
                }

                registerClient(name, this);

                while (connected) {
                    String l = in.readLine();
                    if (l == null) break; // client closed
                    handleLine(l);
                }

            } catch (IOException e) {
                // e.printStackTrace();
            } finally {
                disconnect();
            }
        }

        private void handleLine(String l) {
            if (l == null) return;
            if (l.startsWith("ALL:")) {
                String msg = l.substring(4);
                broadcast(name, msg);
            } else if (l.startsWith("TO:")) {
                String rest = l.substring(3);
                int idx = rest.indexOf(':');
                if (idx > 0) {
                    String target = rest.substring(0, idx);
                    String msg = rest.substring(idx + 1);
                    sendTo(name, target, msg);
                }
            } else if (l.startsWith("FILE_ALL:")) {
                String msg = l.substring(9);
                broadcastFile(name, msg);
            } else if (l.startsWith("FILE_TO:")) {
                String rest = l.substring(8);
                int idx = rest.indexOf(':');
                if (idx > 0) {
                    String target = rest.substring(0, idx);
                    String msg = rest.substring(idx + 1);
                    sendFileTo(name, target, msg);
                }
            } else if (l.startsWith("IMAGE_ALL:")) {
                String msg = l.substring(10);
                broadcastImage(name, msg);
            } else if (l.startsWith("IMAGE_TO:")) {
                String rest = l.substring(9);
                int idx = rest.indexOf(':');
                if (idx > 0) {
                    String target = rest.substring(0, idx);
                    String msg = rest.substring(idx + 1);
                    sendImageTo(name, target, msg);
                }
            } else if (l.startsWith("AUDIO_ALL:")) {
                String msg = l.substring(10);
                broadcastAudio(name, msg);
            } else if (l.startsWith("AUDIO_TO:")) {
                String rest = l.substring(9);
                int idx = rest.indexOf(':');
                if (idx > 0) {
                    String target = rest.substring(0, idx);
                    String msg = rest.substring(idx + 1);
                    sendAudioTo(name, target, msg);
                }
            } else if (l.startsWith("NAME:")) {
                // ignore, already handled
            } else {
                // default: broadcast
                broadcast(name, l);
            }
        }
    }
}
