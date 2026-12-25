package com.simtoolkit;

import org.apache.ftpserver.ftplet.Authority;
import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.usermanager.impl.BaseUser;
import org.apache.ftpserver.usermanager.impl.WritePermission;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

final class FtpServerWrapper {
    static final int PORT = 2221;
    private FtpServer server;

    synchronized void start(File root) throws Exception {
        if (server != null && !server.isStopped()) return;
        FtpServerFactory factory = new FtpServerFactory();
        ListenerFactory listener = new ListenerFactory();
        listener.setPort(PORT);
        String wifiAddress = NetworkUtils.ipv4();
        if (wifiAddress == null) throw new IllegalStateException("Connect to Wi-Fi before starting the server.");
        listener.setServerAddress(wifiAddress);
        factory.addListener("default", listener.createListener());

        BaseUser user = new BaseUser();
        user.setName("stk3349");
        user.setPassword("stk3349");
        user.setHomeDirectory(root.getAbsolutePath());
        user.setEnabled(true);
        List<Authority> authorities = new ArrayList<>();
        authorities.add(new WritePermission());
        user.setAuthorities(authorities);
        factory.getUserManager().save(user);
        server = factory.createServer();
        server.start();
    }

    synchronized void stop() {
        if (server != null) {
            try { server.stop(); } catch (Exception ignored) { }
            server = null;
        }
    }
}
