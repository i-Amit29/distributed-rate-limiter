package com.ratelimiter.filter;

import com.ratelimiter.config.TrustedProxyProperties;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    private static final Logger log =
            LoggerFactory.getLogger(ClientIpResolver.class);

    private final TrustedProxyProperties trustedProxyProperties;

    public ClientIpResolver(
            TrustedProxyProperties trustedProxyProperties) {

        this.trustedProxyProperties = trustedProxyProperties;
    }

    public String resolve(HttpServletRequest request) {

        // 1. Identify the immediate connection peer.
        String remoteAddress = request.getRemoteAddr();

        log.info(
                "Immediate request peer address: {}",
                remoteAddress
        );
        // Vercel-specific trusted proxy handling.
        if (trustedProxyProperties.isTrustVercelProxyHeaders()) {

            String realClientIp = request.getHeader("X-Real-IP");

            if (!isValidIpAddress(realClientIp)) {

                log.warn(
                        "Missing or invalid X-Real-IP from Vercel. "
                                + "Using immediate peer address: {}",
                        remoteAddress
                );

                return remoteAddress;
            }

            String resolvedIp = realClientIp.trim();

            log.info(
                    "Resolved client IP from Vercel: {}",
                    resolvedIp
            );

            return resolvedIp;
        }

        // 2. Never trust forwarded headers from an untrusted sender.
        if (!trustedProxyProperties.isTrustedProxy(remoteAddress)) {

            log.info(
                    "Untrusted peer. Using remote address: {}",
                    remoteAddress
            );

            return remoteAddress;
        }

        // 3. The peer is trusted. Read the original client IP
        //    forwarded by Nginx.
        String realClientIp = request.getHeader("X-Real-IP");

        // 4. Validate the forwarded IP before using it.
        if (!isValidIpAddress(realClientIp)) {

            log.warn(
                    "Missing or invalid X-Real-IP from trusted proxy. "
                            + "Using immediate peer address: {}",
                    remoteAddress
            );

            return remoteAddress;
        }

        // 5. Return the validated original client IP.
        String resolvedIp = realClientIp.trim();

        log.info(
                "Resolved client IP from trusted proxy: {}",
                resolvedIp
        );

        return resolvedIp;
    }

    private boolean isValidIpAddress(String value) {

        if (value == null || value.isBlank()) {
            return false;
        }

        String ip = value.trim();

        // Accept numeric IPv4/IPv6 literals only, not hostnames.
        if (!ip.matches("[0-9a-fA-F:.]+")
                || (!ip.contains(".") && !ip.contains(":"))) {

            return false;
        }

        try {
            InetAddress.getByName(ip);
            return true;

        } catch (UnknownHostException exception) {
            return false;
        }
    }
}