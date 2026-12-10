package dev.jamie.ddd.controller.http;

import dev.jamie.ddd.application.service.event.EventAppService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.security.SecureRandom;

@RestController
@RequestMapping("/hello")
@RequiredArgsConstructor
public class HiController {
    private final EventAppService eventAppService;

    private final RestTemplate restTemplate;

    @GetMapping("/hi/v1")
    @RateLimiter(name = "backendA", fallbackMethod = "fallbackHello")
    public String hiV1() {
        return eventAppService.sayHi("Nga");
    }

    public String fallbackHello(Throwable throwable) {
        return "Too many requests";
    }

    @GetMapping("/hi/v2")
    @RateLimiter(name = "backendB", fallbackMethod = "fallbackHello")
    public String hiV2() {
        return eventAppService.sayHi("Nga");
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    @GetMapping("/circuit/breaker")
    @CircuitBreaker(name = "checkRandom", fallbackMethod = "fallbackCircuitBreaker")
    public String circuitBreaker() {
        int id = RANDOM.nextInt(20) + 1;
        String url = "https://fakestoreapi.com/products/" + id;
        return restTemplate.getForObject(url, String.class);
    }

    public String fallbackCircuitBreaker(Throwable throwable) {
        return "Service fakestoreapi Error";
    }
}
