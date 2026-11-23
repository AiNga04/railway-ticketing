package dev.jamie.ddd.application.service.event.impl;

import dev.jamie.ddd.application.service.event.EventAppService;
import org.springframework.stereotype.Service;

@Service
public class EventAppServiceImpl implements EventAppService {
    @Override
    public String sayHi(String name) {
        return "Hello " + name;
    }
}
