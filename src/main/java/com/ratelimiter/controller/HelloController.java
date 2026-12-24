package com.ratelimiter.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HelloController {

    // Token Bucket endpoint
    @GetMapping("/api/hello")
    public Map<String, String> sayHello() {

        return Map.of(
                "message",
                "Hello! Your request passed the Token Bucket rate limiter."
        );
    }

    // Sliding Window Log endpoint
    @GetMapping("/api/sliding-window/hello")
    public Map<String, String> sayHelloSlidingWindow() {

        return Map.of(
                "message",
                "Hello! Your request passed the Sliding Window rate limiter."
        );
    }
}