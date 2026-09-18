/*
 * Copyright 2026 habench Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.habench.lab;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

/** Match scripts/cgroup/lab-host-exec.sh — avoid SSH-to-self on lab orchestrator nodes. */
public final class LabHostUtil {
  private LabHostUtil() {}

  public static boolean isLocalLabHost(String target) {
    if (target == null || target.isEmpty()) {
      return false;
    }
    String t = target.trim();
    if ("127.0.0.1".equals(t) || "localhost".equalsIgnoreCase(t)) {
      return true;
    }
    try {
      InetAddress addr = InetAddress.getByName(t);
      if (addr.isLoopbackAddress()) {
        return true;
      }
      if (addr.isAnyLocalAddress() || addr.isLinkLocalAddress()) {
        return true;
      }
      Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
      while (nics != null && nics.hasMoreElements()) {
        NetworkInterface nic = nics.nextElement();
        Enumeration<InetAddress> addrs = nic.getInetAddresses();
        while (addrs.hasMoreElements()) {
          InetAddress local = addrs.nextElement();
          if (local.equals(addr)) {
            return true;
          }
        }
      }
      String hostName = InetAddress.getLocalHost().getHostName();
      if (t.equalsIgnoreCase(hostName)) {
        return true;
      }
      String fqdn = InetAddress.getLocalHost().getCanonicalHostName();
      if (t.equalsIgnoreCase(fqdn)) {
        return true;
      }
    } catch (Exception ignored) {
      // fall through
    }
    return false;
  }
}
