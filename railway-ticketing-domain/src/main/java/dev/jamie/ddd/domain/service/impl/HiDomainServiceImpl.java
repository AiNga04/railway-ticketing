package dev.jamie.ddd.domain.service.impl;

import dev.jamie.ddd.domain.repository.HiDomainRepository;
import dev.jamie.ddd.domain.service.HiDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HiDomainServiceImpl implements HiDomainService {
    private final HiDomainRepository hiDomainRepository;

    @Override
    public String sayHi(String name) {
        return hiDomainRepository.sayHi(name);
    }
}
