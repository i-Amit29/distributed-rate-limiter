package com.ratelimiter.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "rate-limiter")
public class TrustedProxyProperties {

    private List<String> trustedProxies = new ArrayList<>();

    public List<String> getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies == null
                ? new ArrayList<>()
                : new ArrayList<>(trustedProxies);
    }

    public boolean isTrustedProxy(String remoteAddress) {
        return trustedProxies.contains(remoteAddress);
    }
}