// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import jdk.net.ExtendedSocketOptions;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketOption;

/**
 * The sockets of a server database's connections, which the operating system probes while nothing arrives on them.
 * Where the network or the server's machine is gone, a read fails about 25 seconds after the last answer; it would wait
 * for its run's deadline and longer ({@code Sessions}). The probes ask the machine, never the database: a query that
 * takes long is left alone, and so is one whose database hangs on a machine that answers. Linux sends none while it
 * waits for an acknowledgement, so a query sent into a network already gone still waits as long, or as the kernel's
 * {@code tcp_retries2} says: Java has no option for it on one socket. A driver makes one by this class's name (its
 * {@code socketFactory}) and connects it.
 */
public final class KeptAlive extends javax.net.SocketFactory {

    /** The seconds without an answer before the first probe. The system's own is two hours. */
    static final int QUIET = 10;

    /** The seconds between probes. */
    static final int BETWEEN = 5;

    /** The probes unanswered before the connection fails. */
    static final int UNANSWERED = 3;

    @Override
    public Socket createSocket() throws IOException {
        Socket socket = new Socket();
        socket.setKeepAlive(true);
        set(socket, ExtendedSocketOptions.TCP_KEEPIDLE, QUIET);
        set(socket, ExtendedSocketOptions.TCP_KEEPINTERVAL, BETWEEN);
        set(socket, ExtendedSocketOptions.TCP_KEEPCOUNT, UNANSWERED);
        return socket;
    }

    /** {@code option} set, where this system lets a program set it; its own stays where it does not. */
    private static void set(Socket socket, SocketOption<Integer> option, int value) throws IOException {
        if (socket.supportedOptions().contains(option)) {
            socket.setOption(option, value);
        }
    }

    @Override
    public Socket createSocket(String host, int port) {
        throw connectsItself();
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress local, int localPort) {
        throw connectsItself();
    }

    @Override
    public Socket createSocket(InetAddress host, int port) {
        throw connectsItself();
    }

    @Override
    public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) {
        throw connectsItself();
    }

    private static UnsupportedOperationException connectsItself() {
        return new UnsupportedOperationException("a driver connects its socket itself, within its own bound");
    }
}
