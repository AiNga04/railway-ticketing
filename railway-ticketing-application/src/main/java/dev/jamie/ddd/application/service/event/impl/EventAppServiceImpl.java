package dev.jamie.ddd.application.service.event.impl;

import dev.jamie.ddd.application.service.event.EventAppService;
import dev.jamie.ddd.domain.service.HiDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EventAppServiceImpl implements EventAppService {
    /**
     * Call Domain Service
     */

    private final HiDomainService hiDomainService;

    @Override
    public String sayHi(String name) {
        return hiDomainService.sayHi(name);
    }
}
