package ru.dcaa.students;

import java.io.IOException;
import java.net.ServerSocket;

/** Адрес сервиса отчётов, который не принимает соединения: порт только что был свободен и закрыт. */
final class ClosedPort {

    private ClosedPort() {
    }

    static String url() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return "http://localhost:" + socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
