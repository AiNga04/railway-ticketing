package dev.jamie.ddd.controller.resource;

import dev.jamie.ddd.application.service.event.EventAppService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hello")
@RequiredArgsConstructor
public class HiController {
    private final EventAppService eventAppService;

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

    @GetMapping("/circuit/breaker")
    public String circuitBreaker() {
        return eventAppService.sayHi("Nga");
    }


}
