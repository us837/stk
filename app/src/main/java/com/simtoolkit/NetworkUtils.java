package com.simtoolkit;

import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.Collections;

final class NetworkUtils {
    static String ipv4() {
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                String name = network.getName().toLowerCase(java.util.Locale.ROOT);
                if (!name.startsWith("wlan") && !name.contains("wifi")) continue;
                for (java.net.InetAddress address : Collections.list(network.getInetAddresses()))
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) return address.getHostAddress();
            }
        } catch (Exception ignored) { }
        return null;
    }
}
